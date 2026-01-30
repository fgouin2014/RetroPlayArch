package com.retroplayarch.browser.retroplay

/**
 * Enum representing the broad category of a core for UX organization
 */
enum class CoreType {
    CONSOLE, HANDHELD, ARCADE, ENGINE, UTILITY, RECOMMENDED
}

/**
 * Data class representing a LibRetro core with its metadata
 */
data class CoreInfo(
    val id: String,                      // Core file name (e.g., "gambatte_libretro_android")
    val displayName: String,             // Human-readable name (e.g., "Gambatte")
    val description: String,             // Core description
    val systems: List<String>,           // Supported console systems
    val fileName: String,                // Full file name (e.g., "gambatte_libretro_android.so.zip")
    val downloadUrl: String,             // Full download URL
    var installed: Boolean = false,      // Whether core is installed locally
    var localVersion: Long = 0L,         // Local file timestamp (ms)
    var remoteVersion: Long = 0L,        // Remote file timestamp (ms)
    var fileSize: Long = 0L,             // File size in bytes
    var isDetected: Boolean = false,     // Whether core matches user's systems
    val systemName: String = "",         // Main system name for grouping (e.g. "Super Nintendo")
    val manufacturer: String = "",       // Manufacturer for grouping (e.g. "Nintendo")
    val category: String = "Emulator",   // Category (e.g. "Emulator", "Game")
    val isLegacy: Boolean = false,       // True if core has a year suffix (e.g. 2010)
    val coreName: String = "",            // Strict core name from .info (e.g. "Snes9x")
    val type: CoreType = CoreType.CONSOLE // Broad classification
) {
    val isGameEngine: Boolean
        get() = category.contains("Game engine", ignoreCase = true) || category.contains("Game", ignoreCase = true)

    val isUtility: Boolean
        get() = category.contains("Utility", ignoreCase = true) || category.contains("Test", ignoreCase = true)

    /**
     * Check if an update is available
     */
    fun hasUpdate(): Boolean {
        return installed && remoteVersion > localVersion
    }
    
    /**
     * Get formatted file size
     */
    fun getFormattedSize(): String {
        return when {
            fileSize < 1024 -> "$fileSize B"
            fileSize < 1024 * 1024 -> "${fileSize / 1024} KB"
            else -> String.format("%.2f MB", fileSize / (1024.0 * 1024.0))
        }
    }
    
    /**
     * Get status text
     */
    fun getStatusText(): String {
        return when {
            !installed -> "Not Installed"
            hasUpdate() -> "Update Available"
            else -> "Installed"
        }
    }
}
