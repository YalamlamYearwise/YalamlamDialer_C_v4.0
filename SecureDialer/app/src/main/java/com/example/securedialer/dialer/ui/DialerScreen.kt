package com.example.securedialer.dialer.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.securedialer.contacts.rememberContactPicker
import com.example.securedialer.dialer.DialerViewModel
import com.example.securedialer.ui.theme.glass
import com.example.securedialer.ui.theme.glassSurface

private const val MAX_FONT_SP = 34
private const val MIN_FONT_SP = 16

/**
 * Dialpad panel (display + keypad + SIM/IP buttons). Call handling, sheets and snackbars live in
 * [DialerHost]; this only renders state and forwards taps.
 */
@Composable
fun DialerScreen(
    viewModel: DialerViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pickContact = rememberContactPicker(viewModel::onContactPicked)
    val glass = MaterialTheme.glass

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Close dialpad")
            }
        }

        Spacer(Modifier.weight(1f))

        NumberDisplay(
            number = state.number,
            onPickContact = pickContact,
            onBackspace = viewModel::onBackspace,
            onClear = viewModel::onClear,
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp),
        )

        Spacer(Modifier.height(16.dp))

        Dialpad(onKey = viewModel::onDigit, modifier = Modifier.fillMaxWidth())

        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = viewModel::onSimCallClicked,
                enabled = state.number.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = glass.call,
                    contentColor = glass.onCall,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
            ) {
                Icon(Icons.Default.Call, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("SIM Call")
            }
            FilledTonalButton(
                onClick = viewModel::onIpCallClicked,
                enabled = state.number.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
            ) {
                Text("IP Call")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NumberDisplay(
    number: String,
    onPickContact: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.glassSurface(RoundedCornerShape(28.dp), elevation = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPickContact) {
            Icon(Icons.Default.Person, contentDescription = "Pick contact")
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (number.isEmpty()) {
                Text(
                    "Enter number",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Light,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            } else {
                SingleLineNumber(number)
            }
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .combinedClickable(
                    enabled = number.isNotEmpty(),
                    onClickLabel = "Delete last digit",
                    onClick = onBackspace,
                    onLongClickLabel = "Clear number",
                    onLongClick = onClear,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (number.isNotEmpty()) Text("⌫", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

private fun numberStyle(size: TextUnit) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Light,
    fontSize = size,
    letterSpacing = 1.sp,
)

/**
 * Always one line. Picks the largest font between [MAX_FONT_SP] and [MIN_FONT_SP] whose measured
 * width fits the available width, so up to 20 characters stay readable without wrapping.
 */
@Composable
private fun SingleLineNumber(number: String) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val maxWidthPx = with(density) { maxWidth.roundToPx() }
        val fontSize = remember(number, maxWidthPx) { fitFontSize(measurer, number, maxWidthPx) }
        Text(
            text = number,
            style = numberStyle(fontSize),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            textAlign = TextAlign.Center,
        )
    }
}

private fun fitFontSize(measurer: TextMeasurer, text: String, maxWidthPx: Int): TextUnit {
    val available = maxWidthPx * 0.98f // small safety margin
    var size = MAX_FONT_SP
    while (size > MIN_FONT_SP) {
        val width = measurer.measure(
            text = text,
            style = numberStyle(size.sp),
            softWrap = false,
            maxLines = 1,
        ).size.width
        if (width <= available) break
        size--
    }
    return size.sp
}
