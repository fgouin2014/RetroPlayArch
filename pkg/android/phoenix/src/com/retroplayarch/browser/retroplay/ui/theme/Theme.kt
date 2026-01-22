package com.retroplayarch.browser.retroplay.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val KITTColorScheme = darkColorScheme(
    primary = KittRed,
    onPrimary = Black,
    primaryContainer = KittRedDark,
    onPrimaryContainer = KittRedLight,
    secondary = KittRedMuted,
    onSecondary = Black,
    secondaryContainer = SurfaceVariant,
    onSecondaryContainer = KittRedLight,
    tertiary = White,
    onTertiary = Black,
    background = Background,
    onBackground = White,
    surface = Surface,
    onSurface = White,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = Gray300,
    outline = KittRed,
    error = Error,
    onError = Black
)

@Composable
fun RetroPlayTheme(
    darkTheme: Boolean = true, // Force dark theme for KITT aesthetics
    content: @Composable () -> Unit
) {
    val colorScheme = KITTColorScheme
    
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
