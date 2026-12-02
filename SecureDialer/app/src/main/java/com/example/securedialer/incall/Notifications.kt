package com.example.securedialer.incall

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.getSystemService

object Notifications {
    const val CHANNEL_CALLS = "calls"
    const val CHANNEL_RECORDING = "recording"
    const val ID_CALL = 1001
    const val ID_RECORDING = 1002

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService<NotificationManager>() ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_CALLS, "Calls", NotificationManager.IMPORTANCE_HIGH),
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RECORDING, "Call recording", NotificationManager.IMPORTANCE_LOW),
        )
    }
}
