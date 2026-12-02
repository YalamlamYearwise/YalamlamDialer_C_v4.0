package com.example.securedialer.calllog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.securedialer.ip.IpApp
import com.example.securedialer.permissions.DialerPermissionState
import com.example.securedialer.sim.SimInfo
import com.example.securedialer.ui.common.EmptyState
import com.example.securedialer.ui.common.PermissionPrompt
import com.example.securedialer.ui.theme.glass
import com.example.securedialer.ui.theme.glassSurface

@Composable
fun RecentsScreen(
    viewModel: RecentsViewModel,
    permissions: DialerPermissionState,
    onSimCall: (String, SimInfo) -> Unit,
    onIpCall: (String, IpApp) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var callBackTarget by remember { mutableStateOf<CallGroup?>(null) }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Recents",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Light,
                modifier = Modifier.weight(1f),
            )
            FilterPill(selected = state.filter, onSelect = viewModel::setFilter)
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, contentDescription = "Settings")
            }
        }

        // One glass panel for the whole list: far cheaper than a blurred/shadowed card per row.
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .glassSurface(RoundedCornerShape(28.dp), elevation = 10.dp),
        ) {
            when {
                state.permissionMissing -> PermissionPrompt(
                    icon = Icons.Default.Call,
                    title = "Call history is off",
                    message = "Allow call log access to see your recent and missed calls.",
                    permissions = permissions,
                    modifier = Modifier.align(Alignment.Center),
                )
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.groups.isEmpty() -> EmptyState(
                    icon = Icons.Default.Call,
                    title = if (state.filter == CallFilter.MISSED) "No missed calls" else "No recent calls",
                    subtitle = "Calls you make and receive will show up here.",
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp)) {
                    items(state.groups, key = { it.latest.id }) { group ->
                        CallRow(
                            group = group,
                            onCall = { callBackTarget = group },
                            onInfo = { viewModel.showDetails(group) },
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 72.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    state.detail?.let { detail ->
        CallDetailsSheet(
            detail = detail,
            onDismiss = viewModel::dismissDetails,
            onCall = { callBackTarget = detail.group },
            blocked = callKey(detail.group.number) in state.blockedKeys,
            onToggleBlock = { viewModel.toggleBlock(detail.group.number) },
        )
    }

    callBackTarget?.let { group ->
        CallBackSheet(
            title = group.title,
            number = group.number,
            onSim = { sim -> callBackTarget = null; onSimCall(group.number, sim) },
            onIp = { app -> callBackTarget = null; onIpCall(group.number, app) },
            onDismiss = { callBackTarget = null },
        )
    }
}

@Composable
private fun FilterPill(selected: CallFilter, onSelect: (CallFilter) -> Unit) {
    val shape = RoundedCornerShape(50)
    val cs = MaterialTheme.colorScheme
    Row(Modifier.glassSurface(shape, elevation = 6.dp).padding(4.dp)) {
        CallFilter.entries.forEach { filter ->
            val isSelected = filter == selected
            Box(
                Modifier
                    .clip(shape)
                    .background(if (isSelected) cs.primaryContainer else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(filter) })
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    filter.label,
                    color = if (isSelected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun CallRow(group: CallGroup, onCall: () -> Unit, onInfo: () -> Unit) {
    val context = LocalContext.current
    val g = MaterialTheme.glass
    val cs = MaterialTheme.colorScheme
    val latest = group.latest
    val missed = latest.kind == CallKind.MISSED
    val canCall = group.number.isNotEmpty()

    val title = if (group.entries.size > 1) "${group.title} (${group.entries.size})" else group.title
    val subtitle = listOfNotNull(
        group.number.takeIf { group.name != null },
        formatCallTime(context, latest.timestamp),
        latest.source.tag,
    ).joinToString(" · ")

    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = canCall, onClickLabel = "Call back options", onClick = onCall)
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CallTypeBadge(kind = latest.kind, size = 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = if (missed) g.missed else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    subtitle,
                    fontSize = 13.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onInfo) {
            Icon(Icons.Default.Info, contentDescription = "Call details for ${group.title}")
        }
    }
}
