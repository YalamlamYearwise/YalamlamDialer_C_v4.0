package com.example.securedialer.incall

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import com.example.securedialer.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Handles SIM calls while this app is the default phone app. Self-managed calls from other apps
 * (Alaap, Brilliant, OrbiTalk, WhatsApp, Imo) are never delivered here: those apps show their own call UI.
 */
class SecureInCallService : InCallService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        CallManager.attach(this)
        Notifications.ensureChannels(this)
        val settings = SettingsRepository(applicationContext)
        scope.launch { settings.settings.collect { CallRecordingController.autoRecord = it.autoRecord } }
        scope.launch { CallManager.state.collect { render(it) } }
    }

    override fun onDestroy() {
        scope.cancel()
        CallRecordingController.sync(this, InCallSnapshot())
        CallManager.detach(this)
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        CallManager.onCallAdded(call)
        // Outgoing calls open the call screen right away; incoming ones use the full-screen notification.
        if (call.state != Call.STATE_RINGING) {
            runCatching { startActivity(callScreenIntent(answer = false)) }
        }
    }

    override fun onCallRemoved(call: Call) {
        CallManager.onCallRemoved(call)
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        CallManager.onAudioState(audioState.isMuted, audioState.route)
    }

    @SuppressLint("MissingPermission") // POST_NOTIFICATIONS may be denied: we check and fall back to the call screen
    private fun render(snapshot: InCallSnapshot) {
        val nm = NotificationManagerCompat.from(this)
        val call = snapshot.primary
        CallRecordingController.sync(this, snapshot)
        if (call == null) {
            nm.cancel(Notifications.ID_CALL)
            return
        }
        if (!nm.areNotificationsEnabled()) {
            if (call.ringing) runCatching { startActivity(callScreenIntent(answer = false)) }
            return
        }

        val person = Person.Builder().setName(call.title).build()
        val open = PendingIntent.getActivity(this, 0, callScreenIntent(false), FLAGS)
        val style = if (call.ringing) {
            NotificationCompat.CallStyle.forIncomingCall(
                person,
                action(CallActionReceiver.ACTION_END, 1),
                PendingIntent.getActivity(this, 2, callScreenIntent(answer = true), FLAGS),
            )
        } else {
            NotificationCompat.CallStyle.forOngoingCall(person, action(CallActionReceiver.ACTION_END, 3))
        }
        val notification = NotificationCompat.Builder(this, Notifications.CHANNEL_CALLS)
            .setSmallIcon(android.R.drawable.stat_sys_phone_call)
            .setContentTitle(call.title)
            .setContentText(if (call.ringing) "Incoming call" else "Ongoing call")
            .setContentIntent(open)
            .setFullScreenIntent(open, call.ringing)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setStyle(style)
            .build()
        runCatching { nm.notify(Notifications.ID_CALL, notification) }
    }

    private fun action(action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            this, code,
            Intent(this, CallActionReceiver::class.java).setAction(action).setPackage(packageName),
            FLAGS,
        )

    private fun callScreenIntent(answer: Boolean): Intent =
        Intent(this, InCallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(InCallActivity.EXTRA_ANSWER, answer)

    private companion object {
        const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
