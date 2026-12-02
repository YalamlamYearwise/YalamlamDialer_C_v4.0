package com.example.securedialer.incall

import android.os.Build
import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.telecom.Call as TelecomCall
import com.example.securedialer.ui.common.RefreshOnResume
import com.example.securedialer.ui.theme.GlassBackground
import com.example.securedialer.ui.theme.SecureDialerTheme
import com.example.securedialer.ui.theme.glass
import kotlinx.coroutines.delay

class InCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        enableEdgeToEdge()
        handle(intent)
        setContent {
            SecureDialerTheme {
                val snapshot by CallManager.state.collectAsStateWithLifecycle()
                // Closes itself once the last call is gone.
                LaunchedEffect(snapshot.calls.isEmpty()) { if (snapshot.calls.isEmpty()) finish() }
                // Visible now, so a microphone service start is allowed: retry if the first try failed.
                RefreshOnResume { CallRecordingController.sync(applicationContext, CallManager.state.value, force = true) }
                GlassBackground(Modifier.fillMaxSize()) {
                    snapshot.primary?.let { call ->
                        InCallScreen(
                            call = call,
                            muted = snapshot.muted,
                            speaker = snapshot.speaker,
                            otherCalls = snapshot.calls.size - 1,
                            modifier = Modifier.systemBarsPadding(),
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_ANSWER, false) == true) {
            CallManager.answer()
            intent.removeExtra(EXTRA_ANSWER)
        }
    }

    companion object {
        const val EXTRA_ANSWER = "answer"
    }
}

@Composable
private fun InCallScreen(
    call: CallInfo,
    muted: Boolean,
    speaker: Boolean,
    otherCalls: Int,
    modifier: Modifier = Modifier,
) {
    val g = MaterialTheme.glass
    val cs = MaterialTheme.colorScheme
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(call.id, call.state, call.connectTimeMs) {
        while (call.active && call.connectTimeMs > 0) {
            elapsed = (System.currentTimeMillis() - call.connectTimeMs) / 1000
            delay(1000)
        }
    }
    val status = when {
        call.ringing -> "Incoming call"
        call.active -> "%02d:%02d".format(elapsed / 60, elapsed % 60)
        call.state == TelecomCall.STATE_HOLDING -> "On hold"
        call.state == TelecomCall.STATE_DISCONNECTING || call.state == TelecomCall.STATE_DISCONNECTED -> "Ending…"
        else -> "Calling…"
    }

    Column(
        modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(64.dp))
        Text(call.title, fontSize = 32.sp, fontWeight = FontWeight.Light, maxLines = 1)
        if (call.name != null) Text(call.number, color = cs.onSurfaceVariant, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Text(status, color = cs.onSurfaceVariant, fontSize = 18.sp)
        if (otherCalls > 0) Text("+$otherCalls more call(s)", color = cs.onSurfaceVariant, fontSize = 13.sp)

        Spacer(Modifier.weight(1f))

        if (call.ringing) {
            Row(Modifier.padding(bottom = 48.dp), horizontalArrangement = Arrangement.spacedBy(72.dp)) {
                RoundAction("Decline", g.missed, Color.White, rotate = 135f) { CallManager.endPrimary() }
                RoundAction("Answer", g.call, g.onCall) { CallManager.answer() }
            }
        } else {
            Row(Modifier.padding(bottom = 32.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                ToggleAction("Mute", muted) { CallManager.toggleMute() }
                ToggleAction("Speaker", speaker) { CallManager.toggleSpeaker() }
            }
            Box(Modifier.padding(bottom = 48.dp)) {
                RoundAction("End call", g.missed, Color.White, rotate = 135f) { CallManager.endPrimary() }
            }
        }
    }
}

@Composable
private fun RoundAction(label: String, container: Color, content: Color, rotate: Float = 0f, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(container).clickable(onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Call, contentDescription = label, tint = content, modifier = Modifier.rotate(rotate))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, fontSize = 13.sp)
    }
}

@Composable
private fun ToggleAction(label: String, on: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(width = 120.dp, height = 56.dp)
            .clip(CircleShape)
            .background(if (on) cs.primaryContainer else cs.surfaceVariant.copy(alpha = 0.6f))
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (on) cs.onPrimaryContainer else cs.onSurfaceVariant, fontWeight = FontWeight.Medium)
    }
}
