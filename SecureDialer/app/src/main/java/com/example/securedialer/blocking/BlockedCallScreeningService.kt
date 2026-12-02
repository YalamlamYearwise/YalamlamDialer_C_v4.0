package com.example.securedialer.blocking

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** Silently rejects incoming calls from blocked numbers. Bound by the system (Android 10+). */
@RequiresApi(Build.VERSION_CODES.Q)
class BlockedCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        // Only ever touch incoming calls.
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }
        val number = callDetails.handle?.schemeSpecificPart
        // The system waits for our answer, so keep the lookup short; on any failure, let the call through.
        val blocked = runCatching {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(1500) { BlockedNumbersRepository(applicationContext).isBlocked(number) }
            }
        }.getOrNull() == true

        val response = if (blocked) {
            CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipNotification(true)
                .build() // stays in the call log so you can see what was blocked
        } else {
            CallResponse.Builder().build()
        }
        respondToCall(callDetails, response)
    }
}
