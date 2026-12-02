package com.example.securedialer.recording

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.securedialer.ui.common.EmptyState
import com.example.securedialer.ui.common.RefreshOnResume
import com.example.securedialer.ui.theme.glassSurface
import kotlinx.coroutines.delay

@Composable
fun RecordingsScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val vm: RecordingsViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val player = remember { AudioPlayer(context) }
    val cs = MaterialTheme.colorScheme

    DisposableEffect(player) { onDispose { player.release() } }
    BackHandler(onBack = onBack)
    RefreshOnResume { vm.refresh() }

    LaunchedEffect(player.playing) {
        while (player.playing) {
            player.poll()
            delay(250)
        }
    }
    LaunchedEffect(player.error) { player.error?.let { onMessage(it); player.error = null } }

    // Save-to / Drive export: the system picker lets the user pick Drive (or any provider); we hold no network permission.
    var exporting by remember { mutableStateOf<RecordingItem?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(RecordingStorage.MIME)) { uri ->
        val item = exporting
        exporting = null
        if (uri != null && item != null) {
            vm.export(item, uri) { ok -> onMessage(if (ok) "Saved" else "Couldn't save the recording") }
        }
    }

    Column(modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Call recordings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Light)
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .glassSurface(RoundedCornerShape(28.dp), elevation = 10.dp),
        ) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.items.isEmpty() -> EmptyState(
                    icon = Icons.Default.PlayArrow,
                    title = "No recordings yet",
                    subtitle = "Turn on Auto call recording in Settings.",
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> LazyColumn(contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(state.items, key = { it.uri.toString() }) { item ->
                        val isCurrent = player.current?.uri == item.uri
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(onClickLabel = "Play") { player.play(item) }
                                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.name.removeSuffix(".m4a"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (isCurrent) cs.primary else cs.onSurface,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    listOf(
                                        DateUtils.formatDateTime(
                                            context, item.dateMs,
                                            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
                                        ),
                                        Formatter.formatShortFileSize(context, item.sizeBytes),
                                        originLabel(item.origin),
                                    ).joinToString(" · "),
                                    color = cs.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            IconButton(onClick = {
                                exporting = item
                                exportLauncher.launch(item.name)
                            }) { Icon(Icons.Default.Share, contentDescription = "Save to Drive or another place") }
                            IconButton(onClick = {
                                if (isCurrent) player.release()
                                vm.delete(item) { ok -> if (!ok) onMessage("Couldn't delete the recording") }
                            }) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
                        }
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }

        player.current?.let { item ->
            PlayerBar(player, item)
        }
    }
}

@Composable
private fun PlayerBar(player: AudioPlayer, item: RecordingItem) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .glassSurface(RoundedCornerShape(24.dp), elevation = 12.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(item.name.removeSuffix(".m4a"), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
        Slider(
            value = player.positionMs.toFloat(),
            onValueChange = { player.seekTo(it.toInt()) },
            valueRange = 0f..player.durationMs.coerceAtLeast(1).toFloat(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${clock(player.positionMs)} / ${clock(player.durationMs)}", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { player.toggle() }) { Text(if (player.playing) "Pause" else "Play") }
            Spacer(Modifier.width(4.dp))
            TextButton(onClick = { player.release() }) { Text("Close") }
        }
    }
}

private fun clock(ms: Int): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

private fun originLabel(origin: RecordingOrigin) = when (origin) {
    RecordingOrigin.MEDIA_STORE -> "Internal"
    RecordingOrigin.SD_TREE -> "SD card"
    RecordingOrigin.APP_PRIVATE -> "On phone, not yet in Drive"
}
