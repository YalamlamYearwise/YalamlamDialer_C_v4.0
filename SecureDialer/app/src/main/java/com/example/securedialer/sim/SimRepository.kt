package com.example.securedialer.sim

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.getSystemService
import com.example.securedialer.permissions.PermissionHandler

class SimRepository(context: Context) {

    private val appContext = context.applicationContext

    /** Active, call-capable SIMs sorted by slot. Never throws; empty if unavailable or permission missing. */
    fun getActiveSims(): List<SimInfo> =
        runCatching { loadSims() }.getOrDefault(emptyList())

    @SuppressLint("MissingPermission") // guarded by the explicit check below
    private fun loadSims(): List<SimInfo> {
        if (!PermissionHandler.isGranted(appContext, Manifest.permission.READ_PHONE_STATE)) return emptyList()
        if (!appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return emptyList()

        val telecom = appContext.getSystemService<TelecomManager>() ?: return emptyList()
        val subs: List<SubscriptionInfo> =
            appContext.getSystemService<SubscriptionManager>()?.activeSubscriptionInfoList.orEmpty()

        val entries = telecom.callCapablePhoneAccounts.mapNotNull { handle ->
            val account = runCatching { telecom.getPhoneAccount(handle) }.getOrNull()
            val label = account?.label?.toString()
            val sub = subs.matchFor(handle, label)
            val isSim = account?.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) == true
            if (!isSim && sub == null) null else Triple(handle, sub, label)
        }

        return entries.mapIndexed { index, (handle, sub, label) ->
            SimInfo(
                handle = handle,
                slotIndex = sub?.simSlotIndex?.takeIf { it >= 0 } ?: index,
                carrierName = sub?.carrierName?.toString()?.takeIf { it.isNotBlank() }
                    ?: sub?.displayName?.toString()?.takeIf { it.isNotBlank() }
                    ?: label?.takeIf { it.isNotBlank() }
                    ?: "Unknown",
            )
        }.sortedBy { it.slotIndex }
    }

    // PhoneAccountHandle.id is the subId or ICCID depending on OEM/OS version; fall back to label.
    private fun List<SubscriptionInfo>.matchFor(handle: PhoneAccountHandle, label: String?): SubscriptionInfo? =
        firstOrNull { s ->
            s.subscriptionId.toString() == handle.id || (!s.iccId.isNullOrEmpty() && s.iccId == handle.id)
        } ?: label?.let { l ->
            singleOrNull { s ->
                l.equals(s.displayName?.toString(), ignoreCase = true) ||
                    l.equals(s.carrierName?.toString(), ignoreCase = true)
            }
        }
}
