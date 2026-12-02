package com.example.securedialer.incall

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Decline / hang-up buttons of the call notification. Not exported: only our own PendingIntents reach it. */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_END) CallManager.endPrimary()
    }

    companion object {
        const val ACTION_END = "com.example.securedialer.action.END_CALL"
    }
}
