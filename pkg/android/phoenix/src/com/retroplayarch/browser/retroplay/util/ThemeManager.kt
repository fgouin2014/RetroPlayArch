package com.retroplayarch.browser.retroplay.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * ThemeManager - Material You Dynamic Theming System
 * 
 * Extracts color palettes from game artworks and generates dynamic color schemes
 * that adapt the UI to match the game's visual identity.
 * 
 * Features:
 * - Automatic palette extraction using Palette API
 * - Color manipulation utilities (darken, lighten, desaturate)
 * - Caching for performance optimization
 * - Fallback to KITT red theme when extraction fails
 * 
 * @author RetroPlayArch Team
 * @since 2026-01-22 (Material You Implementation)
 */
object ThemeManager {
    
    /**
     * Dynamic color scheme extracted from artwork
     */
    data class DynamicColorScheme(
        val primary: Int,              // Vibrant color - main accent
        val primaryDark: Int,          // Dark vibrant - headers
        val primaryLight: Int,         // Light vibrant - highlights
        val secondary: Int,            // Muted color - secondary elements
        val background: Int,           // Dark muted - backgrounds
        val surface: Int,              // Dark muted with alpha - cards
        val onPrimary: Int,            // Text on primary (auto contrast)
        val onBackground: Int,         // Text on background
        val accent: Int                // Extra vibrant for special highlights
    )
    
    // PHOENIX V8.2: Size-limited cache to prevent memory pressure from thousands of game cards
    private val paletteCache = android.util.LruCache<String, DynamicColorScheme>(200)
    
    /**
     * Extract color palette from game artwork
     * 
     * @param imagePath Absolute path to the artwork file
     * @param fallbackColor Default color if extraction fails (KITT red)
     * @param useCache Whether to use cached palette if available
     * @return DynamicColorScheme with extracted colors
     */
    suspend fun extractPaletteFromArtwork(
        imagePath: String,
        fallbackColor: Int = Color.parseColor("#ff3333"),
        useCache: Boolean = true
    ): DynamicColorScheme = withContext(Dispatchers.IO) {
        // Check cache first
        if (useCache && paletteCache.get(imagePath) != null) {
            return@withContext paletteCache.get(imagePath)!!
        }
        
        try {
            val file = File(imagePath)
            if (!file.exists() || !file.canRead()) {
                return@withContext getDefaultScheme(fallbackColor)
            }
            
            // Load bitmap with size constraints for performance
            val options = BitmapFactory.Options().apply {
                inSampleSize = 4  // Reduce size to 1/4 for speed
                inPreferredConfig = Bitmap.Config.RGB_565  // Less memory
            }
            
            val bitmap = BitmapFactory.decodeFile(imagePath, options)
                ?: return@withContext getDefaultScheme(fallbackColor)
            
            val scheme = extractPaletteFromBitmap(bitmap, fallbackColor)
            bitmap.recycle() // Free memory immediately
            
            // Cache the result
            if (useCache) paletteCache.put(imagePath, scheme)
            
            scheme
        } catch (e: Exception) {
            e.printStackTrace()
            getDefaultScheme(fallbackColor)
        }
    }

    /**
     * Extract color palette directly from a Bitmap
     */
    suspend fun extractPaletteFromBitmap(
        bitmap: Bitmap,
        fallbackColor: Int = Color.parseColor("#ff3333")
    ): DynamicColorScheme = withContext(Dispatchers.Default) {
        try {
            // Generate palette with all swatch types
            val palette = Palette.from(bitmap)
                .maximumColorCount(16)
                .generate()
            
            // Extract swatches
            val vibrant = palette.vibrantSwatch
            val darkVibrant = palette.darkVibrantSwatch
            val lightVibrant = palette.lightVibrantSwatch
            val muted = palette.mutedSwatch
            val darkMuted = palette.darkMutedSwatch
            val lightMuted = palette.lightMutedSwatch
            
            // Build color scheme with fallbacks
            val primaryColor = normalizeAccentColor(vibrant?.rgb ?: fallbackColor)
            
            DynamicColorScheme(
                primary = primaryColor,
                primaryDark = normalizeBackgroundColor(darkVibrant?.rgb ?: darken(primaryColor, 0.4f)),
                primaryLight = normalizeAccentColor(lightVibrant?.rgb ?: lighten(primaryColor, 1.4f)),
                secondary = normalizeAccentColor(muted?.rgb ?: desaturate(primaryColor, 0.6f)),
                background = normalizeBackgroundColor(darkMuted?.rgb ?: darken(primaryColor, 0.1f)),
                surface = normalizeBackgroundColor(darkMuted?.rgb ?: darken(primaryColor, 0.15f)),
                onPrimary = vibrant?.bodyTextColor ?: getContrastColor(primaryColor),
                onBackground = Color.parseColor("#EEEEEE"),
                accent = normalizeAccentColor(lightVibrant?.rgb ?: lighten(primaryColor, 1.2f))
            )
        } catch (e: Exception) {
            getDefaultScheme(fallbackColor)
        }
    }
    
    /**
     * Get default scheme based on a base color
     */
    private fun getDefaultScheme(baseColor: Int): DynamicColorScheme {
        val normalizedBase = normalizeAccentColor(baseColor)
        return DynamicColorScheme(
            primary = normalizedBase,
            primaryDark = normalizeBackgroundColor(darken(normalizedBase, 0.4f)),
            primaryLight = normalizeAccentColor(lighten(normalizedBase, 1.4f)),
            secondary = normalizeAccentColor(desaturate(normalizedBase, 0.6f)),
            background = normalizeBackgroundColor(darken(normalizedBase, 0.1f)),
            surface = normalizeBackgroundColor(darken(normalizedBase, 0.15f)),
            onPrimary = getContrastColor(normalizedBase),
            onBackground = Color.parseColor("#EEEEEE"),
            accent = normalizeAccentColor(lighten(normalizedBase, 1.2f))
        )
    }
    
    /**
     * Apply dynamic theme to Activity window
     */
    fun applyDynamicTheme(
        activity: android.app.Activity,
        colorScheme: DynamicColorScheme
    ) {
        activity.window?.apply {
            statusBarColor = colorScheme.primaryDark
            navigationBarColor = colorScheme.background
        }
    }
    
    /**
     * Clear palette cache (call when memory is low)
     */
    fun clearCache() {
        paletteCache.evictAll()
    }
    
    /**
     * Get cache size
     */
    fun getCacheSize(): Int = paletteCache.size()
    
    // ========== Color Manipulation Utilities ==========
    
    /**
     * Darken a color by reducing its value (brightness)
     * @param color Original color
     * @param factor Darkness factor (0.0 = black, 1.0 = original)
     */
    private fun darken(color: Int, factor: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[2] *= factor.coerceIn(0f, 1f)  // Reduce value
        return Color.HSVToColor(hsv)
    }
    
    /**
     * Lighten a color by increasing its value (brightness)
     * @param color Original color
     * @param factor Lightness factor (1.0 = original, >1.0 = lighter)
     */
    private fun lighten(color: Int, factor: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[2] = (hsv[2] * factor).coerceAtMost(1.0f)  // Increase value
        return Color.HSVToColor(hsv)
    }
    
    /**
     * Desaturate a color by reducing its saturation
     * @param color Original color
     * @param factor Saturation factor (0.0 = grayscale, 1.0 = original)
     */
    private fun desaturate(color: Int, factor: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[1] *= factor.coerceIn(0f, 1f)  // Reduce saturation
        return Color.HSVToColor(hsv)
    }
    
    /**
     * Get contrasting color (white or black) based on luminance
     * @param color Background color
     * @return White or black for maximum readability
     */
    private fun getContrastColor(color: Int): Int {
        val luminance = (0.299 * Color.red(color) + 
                        0.587 * Color.green(color) + 
                        0.114 * Color.blue(color)) / 255
        
        return if (luminance > 0.5) Color.BLACK else Color.WHITE
    }
    
    /**
     * Convert color to hex string for debugging
     */
    fun colorToHex(color: Int): String {
        return String.format("#%06X", 0xFFFFFF and color)
    }
    
    /**
     * Boost saturation and cap brightness for accent colors
     */
    private fun normalizeAccentColor(color: Int): Int {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color, hsv)
        
        // Boost saturation for "washed out" colors
        if (hsv[1] < 0.25f) hsv[1] = 0.45f
        
        // Cap brightness to avoid pure white (which disappears in dark theme with alpha)
        if (hsv[2] > 0.85f) hsv[2] = 0.8f
        
        return android.graphics.Color.HSVToColor(hsv)
    }

    /**
     * Ensure background/surface colors are always dark
     */
    private fun normalizeBackgroundColor(color: Int): Int {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color, hsv)
        
        // Force darkness: value (brightness) must be low
        if (hsv[2] > 0.12f) hsv[2] = 0.10f
        
        // Keep some subtle saturation for "tinting" effect
        if (hsv[1] > 0.15f) hsv[1] = 0.12f
        
        return android.graphics.Color.HSVToColor(hsv)
    }

    /**
     * Get readable color name for debugging
     */
    fun getColorName(color: Int): String {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color, hsv)
        
        val hue = hsv[0]
        val saturation = hsv[1]
        val value = hsv[2]
        
        // Determine color family
        val colorFamily = when {
            saturation < 0.1 -> when {
                value < 0.2 -> "Black"
                value > 0.8 -> "White"
                else -> "Gray"
            }
            hue < 30 || hue >= 330 -> "Red"
            hue < 60 -> "Orange"
            hue < 90 -> "Yellow"
            hue < 150 -> "Green"
            hue < 210 -> "Cyan"
            hue < 270 -> "Blue"
            hue < 330 -> "Purple"
            else -> "Unknown"
        }
        
        val brightness = when {
            value < 0.3 -> "Dark"
            value > 0.7 -> "Light"
            else -> ""
        }
        
        return "$brightness $colorFamily".trim()
    }
}
