package com.example.securedialer.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.securedialer.permissions.PermissionHandler
import com.example.securedialer.security.PhoneNumberSanitizer
import com.example.securedialer.ui.common.RefreshOnResume
import com.example.securedialer.ui.common.tryStartActivity
import com.example.securedialer.ui.theme.glass
import com.example.securedialer.ui.theme.glassSurface

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenRecordings: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val vm: SettingsViewModel = viewModel()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val blocked by vm.blocked.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme

    BackHandler(onBack = onBack)

    // Role state can change outside the app (system dialogs), so re-read on resume.
    var roleTick by remember { mutableIntStateOf(0) }
    RefreshOnResume { roleTick++ }
    val isDialer = remember(roleTick) { RoleHelper.isDefaultDialer(context) }
    val isScreening = remember(roleTick) { RoleHelper.isScreeningApp(context) }

    var showConsent by remember { mutableStateOf(false) }
    var newBlock by remember { mutableStateOf("") }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { roleTick++ }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true || PermissionHandler.isGranted(context, Manifest.permission.RECORD_AUDIO)) {
            vm.setAutoRecord(true)
        } else {
            onMessage("Microphone permission is required to record calls")
        }
    }

    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                vm.setSdTree(uri.toString())
            } catch (e: SecurityException) {
                onMessage("That folder can't be used for recordings")
            }
        }
    }

    Column(modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Light)
        }

        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ---- Phone app / screening ----
            item {
                Section("Phone app") {
                    Text(
                        if (isDialer) "SecureDialer is your default phone app: it handles incoming SIM calls and blocks numbers on your list."
                        else "Make SecureDialer your default phone app so it can answer incoming SIM calls and block numbers.",
                        color = cs.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    if (!isDialer) {
                        Button(onClick = {
                            val i = RoleHelper.dialerRequestIntent(context)
                            if (i == null) {
                                onMessage("Can't change the default phone app here")
                            } else {
                                roleLauncher.launch(i)
                            }
                        }) { Text("Set as default phone app") }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !isDialer && !isScreening) {
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton(onClick = {
                            val i = RoleHelper.screeningRequestIntent(context)
                            if (i == null) {
                                onMessage("Call screening isn't available")
                            } else {
                                roleLauncher.launch(i)
                            }
                        }) { Text("Only use for call blocking") }
                    }
                }
            }

            // ---- Recording ----
            item {
                Section("Call recording") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Auto call recording", fontWeight = FontWeight.Medium)
                            Text(
                                "Records the microphone during SIM calls. Most phones don't let apps capture the other person's voice, so you may only hear yourself unless speakerphone is on.",
                                color = cs.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = settings.autoRecord, onCheckedChange = { on ->
                            if (!on) {
                                vm.setAutoRecord(false)
                            } else {
                                showConsent = true
                            }
                        })
                    }
                }
            }

            // ---- Storage ----
            item {
                Section("Storage location") {
                    StorageOption(
                        selected = settings.mode == StorageMode.INTERNAL,
                        title = "Internal storage",
                        subtitle = "Music/SecureDialerRecordings",
                        onSelect = { vm.setMode(StorageMode.INTERNAL) },
                    )
                    StorageOption(
                        selected = settings.mode == StorageMode.SD_CARD,
                        title = "External SD card",
                        subtitle = settings.sdTreeUri?.let { folderName(it) } ?: "Pick a folder on the SD card",
                        onSelect = {
                            if (settings.sdTreeUri != null) {
                                vm.setMode(StorageMode.SD_CARD)
                            } else {
                                treeLauncher.launch(null)
                            }
                        },
                    )
                    if (settings.mode == StorageMode.SD_CARD || settings.sdTreeUri != null) {
                        TextButton(onClick = { treeLauncher.launch(null) }) { Text("Choose a different folder") }
                    }
                    StorageOption(
                        selected = settings.mode == StorageMode.GOOGLE_DRIVE,
                        title = "Google Drive",
                        subtitle = "Kept on this phone first; send each one to Drive from Call Recordings",
                        onSelect = { vm.setMode(StorageMode.GOOGLE_DRIVE) },
                    )
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(onClick = onOpenRecordings) { Text("Call recordings") }
                }
            }

            // ---- Blocking ----
            item {
                Section("Blocked numbers") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newBlock,
                            onValueChange = { newBlock = PhoneNumberSanitizer.filterTyping(it) },
                            label = { Text("Number to block") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            vm.block(newBlock) { ok ->
                                if (ok) {
                                    newBlock = ""
                                } else {
                                    onMessage("Enter a valid phone number")
                                }
                            }
                        }, enabled = newBlock.isNotEmpty()) { Text("Block") }
                    }
                }
            }
            if (blocked.isEmpty()) {
                item { Text("No blocked numbers", color = cs.onSurfaceVariant) }
            } else {
                items(blocked, key = { it }) { number ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(number, Modifier.weight(1f))
                        TextButton(onClick = { vm.unblock(number) }) { Text("Unblock") }
                    }
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text("Record calls?") },
            text = {
                Text(
                    "Recording phone calls without the other person's consent is illegal in many places. " +
                        "You are responsible for telling people and following your local law. " +
                        "Recordings stay on this device (or the folder you pick)."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showConsent = false
                    if (PermissionHandler.isGranted(context, Manifest.permission.RECORD_AUDIO)) {
                        vm.setAutoRecord(true)
                    } else {
                        val perms = buildList {
                            add(Manifest.permission.RECORD_AUDIO)
                            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        micLauncher.launch(perms.toTypedArray())
                    }
                }) { Text("I understand") }
            },
            dismissButton = { TextButton(onClick = { showConsent = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .glassSurface(RoundedCornerShape(24.dp), elevation = 8.dp)
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun StorageOption(selected: Boolean, title: String, subtitle: String, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onSelect).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Human-readable last part of a tree URI, e.g. "primary:Recordings". */
private fun folderName(uriString: String): String = runCatching {
    DocumentsContract.getTreeDocumentId(Uri.parse(uriString))
}.getOrDefault(uriString)
