package com.retroplayarch.browser.retroplay.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import coil.ImageLoader
import coil.compose.LocalImageLoader
import coil.decode.SvgDecoder
import com.retroplayarch.browser.retroplay.util.ThemeManager

private val KITTColorScheme = darkColorScheme(
    primary = KittRed,
    onPrimary = Black,
    primaryContainer = KittRedDark,
    onPrimaryContainer = KittRedLight,
    secondary = KittRedMuted,
    onSecondary = Black,
    background = Background,
    surface = Surface,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = Gray300,
    outline = KittRed
)

private val KARRScheme = darkColorScheme(
    primary = KarrAmber,
    onPrimary = Black,
    primaryContainer = KarrAmberDark,
    onPrimaryContainer = KarrAmberLight,
    secondary = KarrAmberMuted,
    onSecondary = Black,
    background = Background,
    surface = Surface,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = Gray300,
    outline = KarrAmber
)

private val MatrixScheme = darkColorScheme(
    primary = MatrixGreen,
    onPrimary = Black,
    primaryContainer = MatrixGreenDark,
    onPrimaryContainer = MatrixGreenLight,
    secondary = MatrixGreenMuted,
    onSecondary = Black,
    background = Background,
    surface = Surface,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = Gray300,
    outline = MatrixGreen
)

private val GladosScheme = darkColorScheme(
    primary = GladosGray,
    onPrimary = Black,
    primaryContainer = GladosGrayDark,
    onPrimaryContainer = GladosGrayLight,
    secondary = GladosGrayMuted,
    onSecondary = Black,
    background = Background,
    surface = Surface,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = Gray300,
    outline = GladosGray
)

@Composable
fun RetroPlayTheme(
    themePreset: String = "red",
    dynamicColorScheme: ThemeManager.DynamicColorScheme? = null,
    content: @Composable () -> Unit
) {
    val baseScheme = when (themePreset) {
        "amber" -> KARRScheme
        "green" -> MatrixScheme
        "gray" -> GladosScheme
        else -> KITTColorScheme
    }

    val finalColorScheme = if (dynamicColorScheme != null) {
        baseScheme.copy(
            primary = Color(dynamicColorScheme.primary),
            primaryContainer = Color(dynamicColorScheme.primaryDark),
            onPrimary = Color(dynamicColorScheme.onPrimary),
            secondary = Color(dynamicColorScheme.secondary),
            secondaryContainer = Color(dynamicColorScheme.secondary).copy(alpha = 0.2f),
            tertiary = Color(dynamicColorScheme.accent),
            tertiaryContainer = Color(dynamicColorScheme.primaryLight).copy(alpha = 0.15f),
            background = Color(dynamicColorScheme.background),
            surface = Color(dynamicColorScheme.surface),
            surfaceVariant = Color(dynamicColorScheme.surface).copy(alpha = 0.8f),
            onSurfaceVariant = Color(dynamicColorScheme.onBackground).copy(alpha = 0.7f),
            onBackground = Color(dynamicColorScheme.onBackground),
            onSurface = Color(dynamicColorScheme.onBackground),
            outline = Color(dynamicColorScheme.primary)
        )
    } else {
        baseScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = finalColorScheme.background.toArgb()
            window.navigationBarColor = finalColorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }

    val context = LocalContext.current
    val imageLoader = ImageLoader.Builder(context)
        .components {
            add(SvgDecoder.Factory())
        }
        .build()

    CompositionLocalProvider(LocalImageLoader provides imageLoader) {
        MaterialTheme(
            colorScheme = finalColorScheme,
            typography = Typography,
            content = content
        )
    }
}
