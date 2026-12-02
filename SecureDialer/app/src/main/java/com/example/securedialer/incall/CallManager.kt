package com.example.securedialer.incall

import android.content.Context
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CallInfo(
    val id: Int,
    val state: Int,
    val number: String,
    val name: String?,
    /** Wall-clock millis when the call connected, 0 if not yet. */
    val connectTimeMs: Long,
) {
    val ringing: Boolean get() = state == Call.STATE_RINGING
    val active: Boolean get() = state == Call.STATE_ACTIVE
    val title: String get() = name ?: number.ifEmpty { "Unknown" }
}

data class InCallSnapshot(
    val calls: List<CallInfo> = emptyList(),
    val muted: Boolean = false,
    val speaker: Boolean = false,
) {
    /** A ringing call wins, otherwise the oldest live call. */
    val primary: CallInfo? get() = calls.firstOrNull { it.ringing } ?: calls.firstOrNull()
}

/** Holds the live [Call]s handed to [SecureInCallService]. All mutation happens on the main thread. */
object CallManager {

    private val live = ArrayList<Call>()
    private val callbacks = HashMap<Call, Call.Callback>()
    private val nameCache = HashMap<String, String?>()
    private var service: InCallService? = null
    private var appContext: Context? = null

    private val _state = MutableStateFlow(InCallSnapshot())
    val state: StateFlow<InCallSnapshot> = _state.asStateFlow()

    fun attach(service: InCallService) {
        this.service = service
        appContext = service.applicationContext
    }

    fun detach(service: InCallService) {
        if (this.service === service) this.service = null
    }

    fun onCallAdded(call: Call) {
        if (call in live) return
        live += call
        val cb = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) = publish()
            override fun onDetailsChanged(call: Call, details: Call.Details) = publish()
        }
        callbacks[call] = cb
        call.registerCallback(cb)
        publish()
    }

    fun onCallRemoved(call: Call) {
        callbacks.remove(call)?.let { runCatching { call.unregisterCallback(it) } }
        live.remove(call)
        publish()
    }

    fun onAudioState(muted: Boolean, route: Int) {
        _state.value = _state.value.copy(muted = muted, speaker = route == CallAudioState.ROUTE_SPEAKERPHONE)
    }

    // ---- actions (no-ops when there is no call) ----
    fun answer() {
        primaryCall()?.takeIf { it.state == Call.STATE_RINGING }?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    /** Declines a ringing call, hangs up otherwise. */
    fun endPrimary() {
        val call = primaryCall() ?: return
        if (call.state == Call.STATE_RINGING) call.reject(false, null) else call.disconnect()
    }

    fun toggleMute() {
        service?.setMuted(!_state.value.muted)
    }

    @Suppress("DEPRECATION")
    fun toggleSpeaker() {
        val route = if (_state.value.speaker) CallAudioState.ROUTE_EARPIECE else CallAudioState.ROUTE_SPEAKERPHONE
        service?.setAudioRoute(route)
    }

    private fun primaryCall(): Call? = live.firstOrNull { it.state == Call.STATE_RINGING } ?: live.firstOrNull()

    private fun publish() {
        val infos = live.map { call ->
            val number = call.details?.handle?.schemeSpecificPart.orEmpty()
            CallInfo(
                id = System.identityHashCode(call),
                state = call.state,
                number = number,
                name = call.details?.callerDisplayName?.takeIf { it.isNotBlank() } ?: lookupName(number),
                connectTimeMs = call.details?.connectTimeMillis ?: 0L,
            )
        }
        _state.value = _state.value.copy(calls = infos)
    }

    private fun lookupName(number: String): String? {
        if (number.isEmpty()) return null
        return nameCache.getOrPut(number) {
            val ctx = appContext ?: return@getOrPut null
            try {
                val uri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI.buildUpon().appendPath(number).build()
                ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            } catch (e: Exception) {
                null // no READ_CONTACTS or malformed number: show the number instead
            }
        }
    }
}
