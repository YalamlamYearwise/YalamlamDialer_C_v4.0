package com.example.securedialer.contacts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.securedialer.permissions.DialerPermissionState
import com.example.securedialer.ui.common.Avatar
import com.example.securedialer.ui.common.EmptyState
import com.example.securedialer.ui.common.PermissionPrompt
import com.example.securedialer.ui.theme.glass
import com.example.securedialer.ui.theme.glassSurface

/** Starred contacts. Tap = call the primary number, long-press = open the contact. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavouritesScreen(
    viewModel: ContactsViewModel,
    permissions: DialerPermissionState,
    onCall: (String) -> Unit,
    onOpenContact: (Contact) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val favourites = remember(state.all) { state.all.filter { it.starred } }
    val g = MaterialTheme.glass
    val cs = MaterialTheme.colorScheme

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(
            "Favourites",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Light,
            modifier = Modifier.padding(vertical = 12.dp),
        )

        when {
            state.permissionMissing -> Box(
                Modifier.weight(1f).fillMaxWidth().glassSurface(RoundedCornerShape(28.dp), 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                PermissionPrompt(
                    icon = Icons.Default.Star,
                    title = "Contacts are off",
                    message = "Allow contacts access to see your favourites.",
                    permissions = permissions,
                )
            }
            state.loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            favourites.isEmpty() -> Box(
                Modifier.weight(1f).fillMaxWidth().glassSurface(RoundedCornerShape(28.dp), 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.Default.Star,
                    title = "No favourites yet",
                    subtitle = "Open a contact and tap the star to call them in one tap.",
                )
            }
            else -> LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(favourites, key = { it.id }) { contact ->
                    val number = contact.primary?.dialable
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .glassSurface(RoundedCornerShape(24.dp), elevation = 0.dp)
                            .combinedClickable(
                                onClickLabel = if (number != null) "Call ${contact.name}" else "Open ${contact.name}",
                                onClick = { if (number != null) onCall(number) else onOpenContact(contact) },
                                onLongClickLabel = "Open contact",
                                onLongClick = { onOpenContact(contact) },
                            )
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(contact.name, contact.photoUri, 52.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                contact.name,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            contact.primary?.let {
                                Text(
                                    "${it.label} · ${it.raw}",
                                    fontSize = 13.sp,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (number != null) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(g.call),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null, tint = g.onCall)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.padding(bottom = 8.dp))
    }
}
