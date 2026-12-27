package com.safalguard.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = AccentEmerald,
    secondary = AccentEmerald,
    tertiary = AccentEmerald,
    background = ObsidianBg,
    surface = GlassCardBg,
    surfaceVariant = GlassCardElevated,
    outline = GlassBorder,
    onPrimary = Color(0xFF04120D),
    onSecondary = TextPrimary,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextMuted,
    error = DangerRed
)

@Composable
fun SafalGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = SafalGuardTypography,
        content = content
    )
}
