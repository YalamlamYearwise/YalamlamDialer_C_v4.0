package com.example.securedialer.calllog

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.os.Bundle
import android.provider.CallLog
import com.example.securedialer.ip.IpApp
import com.example.securedialer.permissions.PermissionHandler
import com.example.securedialer.sim.SimRepository

class CallLogRepository(
    context: Context,
    private val simRepository: SimRepository,
) {
    private val appContext = context.applicationContext

    /**
     * Newest-first call log. Blocking: call on a background dispatcher.
     * Returns null when READ_CALL_LOG is missing or was revoked.
     */
    fun load(limit: Int = 500): List<CallLogEntry>? {
        if (!PermissionHandler.isGranted(appContext, Manifest.permission.READ_CALL_LOG)) return null

        // PhoneAccountHandle.id (subscription id / ICCID) -> SIM slot
        val simSlots: Map<String, Int> = simRepository.getActiveSims().associate { it.handle.id to it.slotIndex }

        val args = Bundle().apply {
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(CallLog.Calls.DATE))
            putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
        }

        return try {
            appContext.contentResolver.query(CallLog.Calls.CONTENT_URI, PROJECTION, args, null)?.use { c ->
                val idI = c.getColumnIndexOrThrow(CallLog.Calls._ID)
                val numberI = c.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val nameI = c.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val typeI = c.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateI = c.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durI = c.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                val accI = c.getColumnIndexOrThrow(CallLog.Calls.PHONE_ACCOUNT_ID)
                val compI = c.getColumnIndexOrThrow(CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME)

                val out = ArrayList<CallLogEntry>(c.count)
                while (c.moveToNext()) {
                    val accountId = c.getString(accI)
                    // Everything that is neither SIM nor Alaap/Brilliant/OrbiTalk (WhatsApp, Imo, ...) is dropped.
                    val source = classify(c.getString(compI), accountId, simSlots) ?: continue
                    out.add(
                        CallLogEntry(
                            id = c.getLong(idI),
                            number = cleanNumber(c.getString(numberI)),
                            name = c.getString(nameI)?.takeIf { it.isNotBlank() },
                            kind = callKindOf(c.getInt(typeI)),
                            timestamp = c.getLong(dateI),
                            durationSec = c.getLong(durI),
                            source = source,
                        )
                    )
                }
                out
            } ?: emptyList()
        } catch (e: SecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            emptyList()
        }
    }

    /**
     * Component name looks like "com.alaap.app/com.alaap.app.telecom.Service" (flattened ComponentName).
     * Returns null for calls that must not be listed.
     */
    private fun classify(component: String?, accountId: String?, simSlots: Map<String, Int>): CallSource? {
        val pkg = component?.substringBefore('/')?.trim().orEmpty()
        IP_SOURCES[pkg]?.let { return CallSource.Ip(it) }
        if (pkg in EXCLUDED_PACKAGES) return null
        val slot = accountId?.let { simSlots[it] }
        val isTelephony = pkg.isEmpty() || slot != null || pkg in TELEPHONY_PACKAGES
        return if (isTelephony) CallSource.Sim(slot) else null
    }

    // Private / unknown callers show up as "", "-1", "-2", ...
    private fun cleanNumber(raw: String?): String {
        val s = raw.orEmpty()
        return if (s.startsWith("-") || s.none { it in '0'..'9' }) "" else s
    }

    private companion object {
        /** The only third-party apps whose call-log entries are shown. */
        val IP_SOURCES: Map<String, IpApp> =
            listOf(IpApp.ALAAP, IpApp.BRILLIANT, IpApp.ORBITALK).associateBy { it.packageName }

        /** Never shown, even if they ever write to the system call log. */
        val EXCLUDED_PACKAGES: Set<String> = setOf(IpApp.WHATSAPP.packageName, IpApp.IMO.packageName)

        /** Packages that host SIM (telephony) phone accounts on AOSP and common OEM builds. */
        val TELEPHONY_PACKAGES = setOf("com.android.phone", "com.android.server.telecom", "com.samsung.android.incallui")

        val PROJECTION = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.PHONE_ACCOUNT_ID,
            CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME,
        )
    }
}
