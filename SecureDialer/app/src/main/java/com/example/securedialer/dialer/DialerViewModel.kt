package com.example.securedialer.dialer

import android.Manifest
import android.app.Application
import android.content.Intent
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import com.example.securedialer.contacts.ContactNumber
import com.example.securedialer.ip.ClipboardHelper
import com.example.securedialer.ip.IpApp
import com.example.securedialer.ip.IpCallPlacer
import com.example.securedialer.ip.IpNumberFormatter
import com.example.securedialer.permissions.PermissionHandler
import com.example.securedialer.security.PhoneNumberSanitizer
import com.example.securedialer.sim.SimCallLauncher
import com.example.securedialer.sim.SimInfo
import com.example.securedialer.sim.SimRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

data class DialerUiState(
    val number: String = "",
    val sims: List<SimInfo> = emptyList(),
    val showSimSheet: Boolean = false,
    val ipApps: List<IpApp> = emptyList(),
    val showIpSheet: Boolean = false,
)

sealed interface DialerEvent {
    data class ShowMessage(val text: String) : DialerEvent
    data class StartCall(val intent: Intent) : DialerEvent
    data class LaunchIp(val appLabel: String, val intents: List<Intent>) : DialerEvent
    data object RequestPermissions : DialerEvent
}

class DialerViewModel(app: Application) : AndroidViewModel(app) {

    private val simRepository = SimRepository(app)
    private val ipCallPlacer = IpCallPlacer(app)

    private val _state = MutableStateFlow(DialerUiState())
    val state: StateFlow<DialerUiState> = _state.asStateFlow()

    private val _events = Channel<DialerEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var pendingSimCall = false

    /** Validated number the SIM chooser / pending permission request refers to (dialpad or list tap). */
    private var simCallTarget: String? = null

    // ---- Input (capped at PhoneNumberSanitizer.MAX_LENGTH = 20) ----
    fun onDigit(key: Char) =
        _state.update { it.copy(number = PhoneNumberSanitizer.filterTyping(it.number + key)) }

    fun onBackspace() = _state.update { it.copy(number = it.number.dropLast(1)) }

    fun onClear() = _state.update { it.copy(number = "") }

    fun onContactPicked(number: String?) {
        if (number == null) {
            // Never truncate a number: dialing a shortened number would reach someone else.
            showMessage("Couldn't use that contact's number (max ${PhoneNumberSanitizer.MAX_LENGTH} characters)")
        } else {
            _state.update { it.copy(number = number) }
        }
    }

    // ---- SIM call ----
    fun onSimCallClicked() = callNumber(_state.value.number)

    /** Entry point for the dialpad and for list taps (recents, contacts, favourites). */
    fun callNumber(raw: String) {
        if (raw.isEmpty()) {
            showMessage("Enter a number first")
            return
        }
        val number = ContactNumber.dialable(raw)
        if (number == null) {
            showMessage("Invalid phone number")
            return
        }
        simCallTarget = number

        if (!hasSimCallPermissions()) {
            pendingSimCall = true
            send(DialerEvent.RequestPermissions)
            return
        }
        pendingSimCall = false

        val sims = simRepository.getActiveSims()
        when (sims.size) {
            0 -> showMessage("No active SIM card detected")
            1 -> startCall(number, sims.first())
            else -> _state.update { it.copy(sims = sims, showSimSheet = true) }
        }
    }

    fun onSimSelected(sim: SimInfo) {
        dismissSimSheet()
        val number = simCallTarget ?: return
        startCall(number, sim)
    }

    fun dismissSimSheet() = _state.update { it.copy(showSimSheet = false) }

    fun onPermissionsResult() {
        if (!pendingSimCall) return
        val target = simCallTarget
        if (target != null && hasSimCallPermissions()) {
            callNumber(target)
        } else {
            pendingSimCall = false
            showMessage("Phone permission is required to place SIM calls")
        }
    }

    // ---- IP call ----
    fun onIpCallClicked() {
        when (val result = IpNumberFormatter.format(_state.value.number)) {
            is IpNumberFormatter.Result.Invalid -> showMessage(result.message)
            // Always list all five apps; the sheet marks the ones that aren't installed.
            is IpNumberFormatter.Result.Valid ->
                _state.update { it.copy(ipApps = IpApp.entries.toList(), showIpSheet = true) }
        }
    }

    fun onIpAppSelected(ipApp: IpApp) {
        dismissIpSheet()
        launchIp(_state.value.number, ipApp)
    }

    /** IP call for an explicit number (call-log call-back sheet). */
    fun placeIpCall(raw: String, ipApp: IpApp) = launchIp(ContactNumber.dialable(raw) ?: raw, ipApp)

    /** SIM call for an explicit number and SIM (call-log call-back sheet). */
    fun callWithSim(raw: String, sim: SimInfo) {
        val number = ContactNumber.dialable(raw)
        if (number == null) {
            showMessage("Invalid phone number")
            return
        }
        if (!hasSimCallPermissions()) {
            simCallTarget = number
            pendingSimCall = true
            send(DialerEvent.RequestPermissions)
            return
        }
        startCall(number, sim)
    }

    private fun launchIp(raw: String, ipApp: IpApp) {
        val number = (IpNumberFormatter.format(raw) as? IpNumberFormatter.Result.Valid)?.number
        if (number == null) {
            showMessage("Invalid phone number")
            return
        }

        val plan = ipCallPlacer.plan(ipApp, number)
        if (plan.intents.isEmpty()) {
            showMessage("Invalid phone number")
            return
        }

        // Clipboard fallback for apps that can't pre-fill the number themselves.
        if (plan.copyNumber) {
            ClipboardHelper.copySensitive(getApplication<Application>(), "Phone number", number.value)
        }
        plan.toast?.let { Toast.makeText(getApplication<Application>(), it, Toast.LENGTH_LONG).show() }

        send(DialerEvent.LaunchIp(ipApp.label, plan.intents))
    }

    fun dismissIpSheet() = _state.update { it.copy(showIpSheet = false) }

    // ---- Helpers ----
    private fun startCall(number: String, sim: SimInfo) {
        val intent = SimCallLauncher.buildIntent(number, sim)
        if (intent != null) send(DialerEvent.StartCall(intent)) else showMessage("Invalid phone number")
    }

    private fun hasSimCallPermissions(): Boolean {
        val ctx = getApplication<Application>()
        return PermissionHandler.isGranted(ctx, Manifest.permission.CALL_PHONE) &&
            PermissionHandler.isGranted(ctx, Manifest.permission.READ_PHONE_STATE)
    }

    private fun showMessage(text: String) = send(DialerEvent.ShowMessage(text))

    private fun send(event: DialerEvent) {
        _events.trySend(event)
    }
}
