package com.example.securedialer.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Translucent "frosted" surface: vertical gradient fill, hairline gradient border, soft shadow.
 * Compose can't blur what is behind a surface on all API levels, so the frosted feel comes from
 * translucency over [GlassBackground]'s glows rather than a real backdrop blur.
 */
fun Modifier.glassSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    elevation: Dp = 8.dp,
): Modifier = composed {
    val g = MaterialTheme.glass
    var m: Modifier = this
    if (elevation > 0.dp) {
        m = m.shadow(elevation, shape, clip = false, ambientColor = g.shadow, spotColor = g.shadow)
    }
    m.clip(shape)
        .background(Brush.verticalGradient(listOf(g.fillTop, g.fillBottom)))
        .border(1.dp, Brush.verticalGradient(listOf(g.borderTop, g.borderBottom)), shape)
}

/** Gradient backdrop with two soft glows; gives glass surfaces something to "frost". */
@Composable
fun GlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val g = MaterialTheme.glass
    Box(
        modifier = modifier
            .background(Brush.verticalGradient(listOf(g.backdropTop, g.backdropBottom)))
            .drawBehind {
                val radius = size.maxDimension * 0.55f
                val a = Offset(size.width * 0.9f, size.height * 0.08f)
                val b = Offset(size.width * 0.05f, size.height * 0.75f)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(g.glowPrimary, g.glowPrimary.copy(alpha = 0f)), center = a, radius = radius,
                    ),
                    radius = radius, center = a,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(g.glowSecondary, g.glowSecondary.copy(alpha = 0f)), center = b, radius = radius,
                    ),
                    radius = radius, center = b,
                )
            },
        content = content,
    )
}
