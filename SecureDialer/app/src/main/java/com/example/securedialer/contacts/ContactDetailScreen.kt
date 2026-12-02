package com.example.securedialer.contacts

import android.content.Intent
import android.provider.ContactsContract
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.securedialer.ui.common.Avatar
import com.example.securedialer.ui.common.tryStartActivity
import com.example.securedialer.ui.theme.GlassBackground
import com.example.securedialer.ui.theme.glass
import com.example.securedialer.ui.theme.glassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.gestures.detectTapGestures

@Composable
fun ContactDetailScreen(
    contact: Contact,
    onBack: () -> Unit,
    onCall: (String) -> Unit,
    onToggleStar: () -> Unit,
    onDelete: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val g = MaterialTheme.glass
    val cs = MaterialTheme.colorScheme
    var showDelete by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }

    GlassBackground(
        modifier
            .fillMaxSize()
            // Overlay must swallow touches so nothing underneath reacts.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onToggleStar) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = if (contact.starred) "Remove from favourites" else "Add to favourites",
                        tint = if (contact.starred) g.star else cs.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
            }

            Avatar(contact.name, contact.photoUri, 112.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                contact.name,
                fontSize = 28.sp,
                fontWeight = FontWeight.Light,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(24.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ActionButton(Icons.Default.Call, "Call", tint = g.call, enabled = contact.primary != null) {
                    contact.primary?.dialable?.let(onCall)
                }
                ActionButton(Icons.Default.Edit, "Edit") {
                    val edit = Intent(Intent.ACTION_EDIT).apply {
                        setDataAndType(contact.lookupUri, ContactsContract.Contacts.CONTENT_ITEM_TYPE)
                        putExtra("finishActivityOnSaveCompleted", true)
                    }
                    if (!context.tryStartActivity(edit)) onMessage("No app available to edit contacts")
                }
                ActionButton(Icons.Default.Share, "QR share", enabled = contact.primary != null) { showQr = true }
                ActionButton(Icons.Default.Delete, "Delete", tint = g.missed) { showDelete = true }
            }

            Spacer(Modifier.height(24.dp))

            if (contact.phones.isNotEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .glassSurface(RoundedCornerShape(24.dp), elevation = 8.dp),
                ) {
                    contact.phones.forEachIndexed { i, phone ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = phone.dialable != null) { phone.dialable?.let(onCall) }
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(phone.label, fontSize = 12.sp, color = cs.onSurfaceVariant)
                                Text(phone.raw, fontSize = 18.sp)
                            }
                            if (phone.dialable != null) {
                                Box(
                                    Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .glassSurface(CircleShape, elevation = 0.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Default.Call,
                                        contentDescription = "Call ${phone.raw}",
                                        tint = g.call,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        if (i < contact.phones.lastIndex) {
                            HorizontalDivider(
                                Modifier.padding(horizontal = 20.dp),
                                color = cs.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Delete contact?") },
            text = { Text("${contact.name} will be permanently removed from this phone.") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    onDelete()
                }) { Text("Delete", color = g.missed) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Cancel") } },
        )
    }

    if (showQr) QrDialog(contact = contact, onDismiss = { showQr = false })
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    label: String,
    tint: Color = Color.Unspecified,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val iconTint = (if (tint == Color.Unspecified) cs.onSurface else tint).copy(alpha = if (enabled) 1f else 0.38f)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(56.dp)
                .glassSurface(CircleShape, elevation = 6.dp)
                .clickable(enabled = enabled, onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = iconTint)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 12.sp, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun QrDialog(contact: Contact, onDismiss: () -> Unit) {
    // first = finished, second = bitmap (null if the contact is too large to encode)
    val result by produceState<Pair<Boolean, ImageBitmap?>>(false to null, contact) {
        value = true to withContext(Dispatchers.Default) {
            QrCode.render(QrCode.vCard(contact))?.asImageBitmap()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share ${contact.name}") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val bitmap = result.second
                when {
                    !result.first -> CircularProgressIndicator()
                    bitmap != null -> {
                        Image(
                            bitmap = bitmap,
                            contentDescription = "QR code for ${contact.name}",
                            modifier = Modifier
                                .size(240.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Scan with another phone's camera to save this contact.",
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> Text("This contact has too much data to fit in a QR code.")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
