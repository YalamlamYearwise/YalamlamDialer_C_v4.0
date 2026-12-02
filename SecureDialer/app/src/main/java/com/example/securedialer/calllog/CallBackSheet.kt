package com.example.securedialer.calllog

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.securedialer.ip.IpApp
import com.example.securedialer.ip.IpAppRepository
import com.example.securedialer.sim.SimInfo
import com.example.securedialer.sim.SimRepository
import com.example.securedialer.ui.theme.glass

/** Quick-action sheet for any call-log entry: call back by SIM 1 / SIM 2 or by any of the five IP apps. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallBackSheet(
    title: String,
    number: String,
    onSim: (SimInfo) -> Unit,
    onIp: (IpApp) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val g = MaterialTheme.glass
    val cs = MaterialTheme.colorScheme
    val sims = remember { SimRepository(context).getActiveSims() }
    val installed = remember {
        val repo = IpAppRepository(context)
        IpApp.entries.filter { repo.isInstalled(it) }.toSet()
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (title != number) Text(number, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Text("SIM call", style = MaterialTheme.typography.titleSmall, color = cs.primary)
        }
        if (sims.isEmpty()) {
            Text(
                "No active SIM detected",
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
        sims.forEach { sim ->
            ListItem(
                headlineContent = { Text(sim.label) },
                leadingContent = { Icon(Icons.Default.Call, contentDescription = null, tint = g.call) },
                modifier = Modifier.clickable { onSim(sim) },
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "IP call",
            style = MaterialTheme.typography.titleSmall,
            color = cs.primary,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        IpApp.entries.forEach { app ->
            ListItem(
                headlineContent = { Text(app.label) },
                leadingContent = { SheetAppIcon(app.packageName) },
                trailingContent = if (app in installed) null else {
                    {
                        Text(
                            "Install",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onPrimaryContainer,
                            modifier = Modifier
                                .padding(4.dp),
                        )
                    }
                },
                modifier = Modifier.clickable { onIp(app) },
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SheetAppIcon(packageName: String) {
    val context = LocalContext.current
    val bitmap = remember(packageName) {
        runCatching {
            context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }
    if (bitmap != null) Image(bitmap, contentDescription = null, modifier = Modifier.size(40.dp))
    else Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(40.dp))
}
