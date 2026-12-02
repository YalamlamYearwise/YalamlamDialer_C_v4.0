package com.example.securedialer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Extra tokens for the frosted-glass look that Material's ColorScheme has no slot for. */
@Immutable
data class GlassColors(
    val backdropTop: Color,
    val backdropBottom: Color,
    val glowPrimary: Color,
    val glowSecondary: Color,
    val fillTop: Color,
    val fillBottom: Color,
    val borderTop: Color,
    val borderBottom: Color,
    val shadow: Color,
    val call: Color,
    val onCall: Color,
    val missed: Color,
    val star: Color,
)

private val DarkGlass = GlassColors(
    backdropTop = Color(0xFF0B1020),
    backdropBottom = Color(0xFF05070D),
    glowPrimary = Color(0x55D9B77A),   // champagne
    glowSecondary = Color(0x442E6FD8), // sapphire
    fillTop = Color(0x26FFFFFF),
    fillBottom = Color(0x0DFFFFFF),
    borderTop = Color(0x4DFFFFFF),
    borderBottom = Color(0x14FFFFFF),
    shadow = Color(0x66000000),
    call = Color(0xFF2FD38A),
    onCall = Color(0xFF04281A),
    missed = Color(0xFFFF6B6B),
    star = Color(0xFFE8C77D),
)

private val LightGlass = GlassColors(
    backdropTop = Color(0xFFF8F5EF),
    backdropBottom = Color(0xFFE9E4DA),
    glowPrimary = Color(0x66E3C58A),
    glowSecondary = Color(0x4D9DB8E8),
    fillTop = Color(0xCCFFFFFF),
    fillBottom = Color(0x80FFFFFF),
    borderTop = Color(0xFFFFFFFF),
    borderBottom = Color(0x22000000),
    shadow = Color(0x33000000),
    call = Color(0xFF14A76C),
    onCall = Color(0xFFFFFFFF),
    missed = Color(0xFFC62F2F),
    star = Color(0xFFB8860B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE0BD7F),
    onPrimary = Color(0xFF2B1E05),
    primaryContainer = Color(0xFF3A2C10),
    onPrimaryContainer = Color(0xFFF6DFB1),
    secondary = Color(0xFF8FB4F2),
    onSecondary = Color(0xFF0A1F44),
    secondaryContainer = Color(0xFF1B2A49),
    onSecondaryContainer = Color(0xFFD6E3FF),
    tertiary = Color(0xFF2FD38A),
    onTertiary = Color(0xFF04281A),
    background = Color(0xFF070A12),
    onBackground = Color(0xFFEDEAE3),
    surface = Color(0xFF0E1423),
    onSurface = Color(0xFFEDEAE3),
    surfaceVariant = Color(0xFF1B2236),
    onSurfaceVariant = Color(0xFFB0B5C3),
    outline = Color(0xFF6E7488),
    outlineVariant = Color(0xFF2B3248),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3B0A0A),
    surfaceContainerLowest = Color(0xFF080C16),
    surfaceContainerLow = Color(0xFF0E1423),
    surfaceContainer = Color(0xFF131A2C),
    surfaceContainerHigh = Color(0xFF1A2236),
    surfaceContainerHighest = Color(0xFF222B42),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF8A5F14),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF6E3B9),
    onPrimaryContainer = Color(0xFF2B1E05),
    secondary = Color(0xFF3F5E96),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE6FA),
    onSecondaryContainer = Color(0xFF0A1F44),
    tertiary = Color(0xFF0F8F5C),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F3ED),
    onBackground = Color(0xFF1B1F2A),
    surface = Color(0xFFFBF9F5),
    onSurface = Color(0xFF1B1F2A),
    surfaceVariant = Color(0xFFECE7DD),
    onSurfaceVariant = Color(0xFF575C6B),
    outline = Color(0xFF8B8F9C),
    outlineVariant = Color(0xFFD9D3C6),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F5EF),
    surfaceContainer = Color(0xFFF3EFE7),
    surfaceContainerHigh = Color(0xFFEDE8DE),
    surfaceContainerHighest = Color(0xFFE7E1D5),
)

private val LocalGlassColors = staticCompositionLocalOf { DarkGlass }

val MaterialTheme.glass: GlassColors
    @Composable
    @ReadOnlyComposable
    get() = LocalGlassColors.current

/** Luxury light/dark theme. Follows the system setting; no dynamic color so the brand palette stays intact. */
@Composable
fun SecureDialerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalGlassColors provides if (darkTheme) DarkGlass else LightGlass) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content,
        )
    }
}
