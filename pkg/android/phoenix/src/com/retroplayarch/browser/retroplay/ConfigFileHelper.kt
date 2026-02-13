package com.retroplayarch.browser.retroplay

import android.content.Context
import com.retroplayarch.browser.preferences.util.UserPreferences
import java.io.File

object ConfigFileHelper {

    /**
     * Cache for config values to avoid redundant disk I/O on rapid lookups.
     */
    private val configCache = mutableMapOf<String, String>()
    private var lastCacheTime = 0L
    private const val CACHE_DURATION_MS = 2000L

    /**
     * Decodes a string from RetroArch config format (handles \xHH escaping).
     */
    fun decodeConfigValue(value: String?): String? {
        if (value == null) return null
        if (!value.contains("\\x")) return value
        
        val sb = StringBuilder()
        var i = 0
        while (i < value.length) {
            if (i <= value.length - 4 && value[i] == '\\' && value[i+1] == 'x') {
                try {
                    val hex = value.substring(i + 2, i + 4)
                    sb.append(hex.toInt(16).toChar())
                    i += 4
                } catch (e: Exception) {
                    sb.append(value[i])
                    i++
                }
            } else {
                sb.append(value[i])
                i++
            }
        }
        return sb.toString()
    }

    /**
     * Returns the path to the authoritative retroarch.cfg.
     * Aligned with UserPreferences.getDefaultConfigPath()
     */
    fun getPublicConfigPath(context: Context): String {
        return UserPreferences.getDefaultConfigPath(context)
    }

    /**
     * Reads a specific value from retroarch.cfg
     */
    fun readConfigValue(context: Context, key: String): String? {
        val now = System.currentTimeMillis()
        if (now - lastCacheTime < CACHE_DURATION_MS && configCache.containsKey(key)) {
            return configCache[key]
        }

        val configPath = UserPreferences.getDefaultConfigPath(context)
        val file = File(configPath)
        
        if (!file.exists()) return null
        
        try {
            val lines = file.readLines()
            
            // Re-populate cache on read
            configCache.clear()
            lastCacheTime = now

            var foundValue: String? = null
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.startsWith("#") || !trimmed.contains("=")) continue
                
                val parts = trimmed.split("=", limit = 2)
                if (parts.size == 2) {
                    val k = parts[0].trim()
                    var v = parts[1].trim()
                    // Remove outer quotes if present
                    if (v.startsWith("\"") && v.endsWith("\"")) {
                        v = v.substring(1, v.length - 1)
                    }
                    val decodedValue = decodeConfigValue(v) ?: ""
                    configCache[k] = decodedValue
                    if (k == key) foundValue = decodedValue
                }
            }
            return foundValue
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    /**
     * Resolves a stable ID for the core based on its filename or display name.
     * This ID corresponds to the folder name used by RetroArch for overrides.
     * Example: "snes9x_libretro_android.so" -> "Snes9x" (via .info file if available)
     */
    fun getCoreId(context: Context?, coreName: String?): String {
        if (coreName == null || coreName.isEmpty() || coreName == "DETECT") return "Unknown"
        
        // 1. Try to get it from the .info file (Most Accurate for RetroArch)
        if (context != null) {
            val fromInfo = com.retroplayarch.browser.retroplay.save.CoreInfoHelper.getCoreDisplayName(context, coreName)
            if (fromInfo != null) return fromInfo
        }

        // 2. Try Strict Mapping (User Preference / Fallback for consistent naming)
        // This ensures 'mame_libretro' -> 'MAME' instead of 'Mame'
        val rawKey = coreName.removeSuffix("_android").removeSuffix("_libretro").substringAfterLast("/")
        val strictName = com.retroplayarch.browser.retroplay.save.StrictCoreMapping.MAP["${rawKey}_libretro"] 
                         ?: com.retroplayarch.browser.retroplay.save.StrictCoreMapping.MAP[rawKey]
        if (strictName != null) return strictName

        // 3. Fallback to filename-based derivation
        var id = coreName.substringAfterLast("/")
        id = id.substringBefore(".zip")
        id = id.substringBefore(".so")
        
        if (id.endsWith("_libretro_android")) {
            id = id.removeSuffix("_libretro_android")
        } else if (id.endsWith("_libretro")) {
            id = id.removeSuffix("_libretro")
        }
        
        if (id.contains(" ")) {
            id = id.substringBefore(" ")
        }
        
        // Capitalize for standard RA folders if derived from filename
        return id.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() }
    }

    /**
     * Generates a temporary fused configuration file for a game launch.
     * This combines the main retroarch.cfg with the Kiosk restrictions.
     */
    /**
     * Surgically applies or removes Kiosk mode settings in the main retroarch.cfg.
     * This ensures the settings are respected by the RetroArch core and Java wrapper.
     */
    fun setKioskMode(context: Context, enabled: Boolean) {
        try {
            val mainConfigPath = UserPreferences.getDefaultConfigPath(context)
            val updates = mutableMapOf<String, String>()

            if (enabled) {
                // Read from the kiosk asset file
                ensureKioskSource(context)
                val kioskPath = context.getExternalFilesDir(null)?.absolutePath + "/retroarch-kiosk.cfg"
                val kioskFile = File(kioskPath)
                if (kioskFile.exists()) {
                    kioskFile.readLines().forEach { line ->
                        if (line.contains("=") && !line.startsWith("#")) {
                            val key = line.substringBefore("=").trim()
                            val value = line.substringAfter("=").trim()
                            updates[key] = value
                        }
                    }
                }
                android.util.Log.i("ConfigFileHelper", "Injecting Kiosk settings into $mainConfigPath")
            } else {
                // Disable kiosk mode and restore visibility
                updates["kiosk_mode_enable"] = "\"false\""
                updates["menu_show_advanced_settings"] = "\"true\"" // Critical: Restore top-level settings
                updates["menu_driver_navigation"] = "\"true\""      // Critical: Restore navigation
                updates["menu_show_load_core"] = "\"true\""
                updates["menu_show_load_content"] = "\"true\""
                updates["menu_show_online_updater"] = "\"true\""
                updates["menu_show_core_updater"] = "\"true\""
                updates["menu_show_information"] = "\"true\""
                updates["menu_show_configurations"] = "\"true\""
                updates["menu_show_help"] = "\"true\""
                updates["menu_show_reboot"] = "\"true\""
                updates["menu_show_restart_retroarch"] = "\"true\""
                
                // Content settings
                updates["content_show_settings"] = "\"true\""
                updates["content_show_favorites"] = "\"true\""
                updates["content_show_history"] = "\"true\""
                updates["content_show_playlists"] = "\"true\""
                updates["content_show_playlist_tabs"] = "\"true\""
                updates["content_show_explore"] = "\"true\""
                updates["content_show_add"] = "\"true\""
                android.util.Log.i("ConfigFileHelper", "Disabling Kiosk mode in $mainConfigPath")
            }

            if (updates.isNotEmpty()) {
                com.retroplayarch.browser.preferences.util.ConfigFile.writeSurgically(mainConfigPath, updates)
            }
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Failed to set kiosk mode (enabled=$enabled)", e)
        }
    }

    /**
     * Now returns the main configuration path.
     * Kiosk mode is now handled via setKioskMode(true) before launch.
     */
    fun generateRuntimeConfig(context: Context): String {
        return UserPreferences.getDefaultConfigPath(context)
    }

    /**
     * Ensures the retroarch-kiosk.cfg file is extracted from assets to the files directory.
     */
    fun ensureKioskSource(context: Context, force: Boolean = false) {
        val kioskPath = context.getExternalFilesDir(null)?.absolutePath + "/retroarch-kiosk.cfg"
        val kioskFile = File(kioskPath)
        
        if (!kioskFile.exists() || force) {
            try {
                context.assets.open("retroarch-kiosk.cfg").use { input ->
                    kioskFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                android.util.Log.i("ConfigFileHelper", "Extracted retroarch-kiosk.cfg from assets (force=$force)")
            } catch (e: Exception) {
                android.util.Log.e("ConfigFileHelper", "Failed to extract kiosk asset", e)
            }
        }
    }

    /**
     * Removes Kiosk restricted settings from the main retroarch.cfg (Unused/Legacy cleanup)
     */
    fun cleanMainConfig() {
        // Obsolete in dynamic mode, but kept for interface compatibility
    }

    /**
     * Applies Smart Arcade Redirection to a game-specific override.
     * Only applies if no manual overlay is already configured in the override.
     */
    fun applySmartOverlayToOverride(context: Context, coreNameOrPath: String, romPath: String): Boolean {
        try {
            val coreKey = getCoreId(context, coreNameOrPath)
            if (coreKey == "Unknown") return false

            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            val romName = getRetroArchGameName(romPath)
            val overrideFile = File("$externalRoot/retroplayarch/config/$coreKey/$romName.cfg")
            
            // 1. If override exists, check if it already has an overlay
            if (overrideFile.exists()) {
                val content = overrideFile.readText()
                if (content.contains("input_overlay =")) {
                    return true // Already has a selection (manual or previously auto)
                }
            }

            // 2. Check if we should apply smart redirection
            val isArcadeCore = coreKey.contains("MAME", ignoreCase = true) || 
                               coreKey.contains("FBNeo", ignoreCase = true) || 
                               coreKey.contains("FinalBurn", ignoreCase = true)
            
            if (!isArcadeCore) return false

            val smartOverlayPath = getSmartArcadeOverlay(context, romPath, isArcadeCore) ?: return false
            
            // 3. Write CLEAN game override
            return updateGameOverride(context, coreNameOrPath, romPath, mapOf(
                "input_overlay" to "\"$smartOverlayPath\"",
                "input_overlay_enable" to "\"true\""
            ))
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error applying Smart Overlay", e)
            return false
        }
    }

    /**
     * Applies Kiosk mode to a specific Content Directory Override file.
     * Path: .../files/config/<CoreName>/<ContentDir>.cfg
     * 
     * @param context App context
     * @param coreName Display Name of the core (e.g. "Snes9x")
     * @param contentDirName Name of the ROMs directory (e.g. "Super Nintendo")
     */
    fun applyKioskToOverride(context: Context, coreNameOrPath: String, contentDirName: String): Boolean {
        try {
            val coreKey = getCoreId(context, coreNameOrPath)
            if (coreKey == "Unknown") return false

            // 1. Determine Paths
            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            val overrideDir = File("$externalRoot/retroplayarch/config/$coreKey")
            if (!overrideDir.exists()) overrideDir.mkdirs()
            
            val appScopedFilesDir = context.getExternalFilesDir(null)?.absolutePath ?: return false
            
            
            val overrideFile = File(overrideDir, "$contentDirName.cfg")
            
            // 2. Load existing override or start fresh
            var content = if (overrideFile.exists()) overrideFile.readText() else ""
            
            // 3. Get Kiosk Source
            val kioskPath = "$appScopedFilesDir/retroarch-kiosk.cfg"
            val kioskFile = File(kioskPath)
            if (!kioskFile.exists()) return false
            val kioskContent = kioskFile.readText().trim()
            
            // 4. Append Kiosk Settings (Clean Append)
            val fusedContent = buildString {
                append(content)
                if (content.isNotEmpty() && !content.endsWith("\n")) append("\n")
                append("\n# Injected Meta-Config for Phoenix: $coreKey / $contentDirName\n")
                append(kioskContent)
                append("\n")
            }
            
            // 5. Write Override
            overrideFile.writeText(fusedContent)
            android.util.Log.i("ConfigFileHelper", "Kiosk Settings applied to Override: ${overrideFile.absolutePath}")
            return true
            
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error applying Kiosk to Override", e)
            return false
        }
    }

    /**
     * Helper to resolve arcade-auto redirection based on game metadata.
     */
    fun getSmartArcadeOverlay(context: Context, romPath: String, isArcadeCore: Boolean = false): String? {
        try {
            val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
            val game = kotlinx.coroutines.runBlocking { db.gameDao().getGameByPath(romPath) }
            
            val overlayBase = AssetsDownloader.getOverlaysPath(context) + "/gamepads/"

            if (game != null && game.preferredOverlay.isNotEmpty()) {
                return if (game.preferredOverlay.startsWith("/")) {
                    game.preferredOverlay
                } else {
                    overlayBase + game.preferredOverlay
                }
            }
            
            // On-the-fly resolution fallback (useful if DB not synced)
            val romName = File(romPath).nameWithoutExtension
            val entry = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(romName)
            if (entry != null || (game != null && !game.orientation.isNullOrEmpty())) {
                val buttonCount = game?.arcadeButtons?.takeIf { it > 0 } ?: entry?.effectiveCount?.coerceIn(1, 6) ?: 6
                val orientation = (game?.orientation ?: entry?.orientation)?.lowercase()
                val targetOrientation = if (orientation == "vertical") "portrait" else "landscape"
                val path = "${overlayBase}arcade-auto/$targetOrientation-${buttonCount}b.cfg"
                if (File(path).exists()) return path
            }
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Failed to resolve Smart Arcade Overlay", e)
        }
        
        // Final fallback: standard 6-button landscape (ONLY if it looks like an arcade game)
        val isArcadePath = romPath.contains("/arcade/", ignoreCase = true) || 
                           romPath.contains("/mame/", ignoreCase = true) || 
                           romPath.contains("/fbneo/", ignoreCase = true) ||
                           romPath.contains("/fba/", ignoreCase = true)
                       
        if (isArcadeCore || isArcadePath) {
            val fallback = AssetsDownloader.getOverlaysPath(context) + "/gamepads/arcade-auto/landscape-6b.cfg"
            if (File(fallback).exists()) return fallback
        }
        
        return null
    }

    /**
     * Configure per-game auto-load behavior using Game Override
     * Path: /storage/emulated/0/retroplayarch/config/<CoreName>/<RomName>.cfg
     * 
     * @param context App context
     * @param coreName Display Name of the core (e.g. "Snes9x")
     * @param romName Base name of ROM file (e.g. "Super Mario World")
     * @param enable If true, enables auto-load with slot -1. If false, disables auto-load.
     */
    fun setGameAutoLoad(context: Context, coreName: String, romPath: String, enable: Boolean): Boolean {
        return updateGameOverride(context, coreName, romPath, mapOf(
            "savestate_auto_load" to "\"$enable\"",
            "state_slot" to "\"-1\""
        ))
    }

    /**
     * Configure per-game auto-save behavior
     */
    fun setGameAutoSave(context: Context, coreName: String, romPath: String, enable: Boolean): Boolean {
        return updateGameOverride(context, coreName, romPath, mapOf(
            "savestate_auto_save" to "\"$enable\""
        ))
    }

    fun getRetroArchGameName(path: String): String {
        val fileName = File(path).name
        val subPath = if (fileName.contains("#")) {
            fileName.substringAfterLast("#")
        } else {
            fileName
        }
        return if (subPath.contains(".")) {
            subPath.substringBeforeLast(".")
        } else {
            subPath
        }
    }

    fun updateDirectoryOverride(context: Context, coreNameOrPath: String, directoryName: String, updates: Map<String, String>): Boolean {
        try {
            val coreKey = getCoreId(context, coreNameOrPath)
            if (coreKey == "Unknown") return false
            
            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            val overrideDir = File("$externalRoot/retroplayarch/config/$coreKey")
            if (!overrideDir.exists()) overrideDir.mkdirs()
            
            val overrideFile = File(overrideDir, "$directoryName.cfg")
            
            com.retroplayarch.browser.preferences.util.ConfigFile.writeSurgically(overrideFile.absolutePath, updates)
            android.util.Log.i("ConfigFileHelper", "Updated directory override: ${overrideFile.absolutePath}")
            return true
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error updating directory override: $coreNameOrPath / $directoryName", e)
            return false
        }
    }

    fun updateGameOverride(context: Context, coreNameOrPath: String, romPath: String, updates: Map<String, String>): Boolean {
        try {
            val coreKey = getCoreId(context, coreNameOrPath)
            if (coreKey == "Unknown") return false
            
            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            val romName = getRetroArchGameName(romPath)
            val overrideDir = File("$externalRoot/retroplayarch/config/$coreKey")
            if (!overrideDir.exists()) overrideDir.mkdirs()
            
            val gameConfigFile = File(overrideDir, "$romName.cfg")
            
            com.retroplayarch.browser.preferences.util.ConfigFile.writeSurgically(gameConfigFile.absolutePath, updates)
            android.util.Log.i("ConfigFileHelper", "Updated game override: ${gameConfigFile.absolutePath}")
            return true
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error updating game override: $coreNameOrPath", e)
            return false
        }
    }

    /**
     * Copy a save state file to .state.auto
     */
    fun copySlotToAuto(sourcePath: String, autoPath: String): Boolean {
        try {
            val sourceFile = File(sourcePath)
            val autoFile = File(autoPath)
            
            if (!sourceFile.exists()) {
                android.util.Log.w("ConfigFileHelper", "Source save does not exist: $sourcePath")
                return false
            }
            
            sourceFile.copyTo(autoFile, overwrite = true)
            android.util.Log.i("ConfigFileHelper", "Copied slot to auto: $autoPath")
            return true
            
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error copying slot to auto", e)
            return false
        }
    }

    /**
     * Check if an auto-save exists for a given ROM
     */
    fun getAutoSavePath(context: Context, romPath: String, coreNameOrPath: String): String? {
        try {
            val coreKey = getCoreId(context, coreNameOrPath)
            if (coreKey == "Unknown") return null

            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            
            // DYNAMIC: Read from config
            val saveRootRaw = readConfigValue(context, "savestate_directory")
            val saveRoot = if (!saveRootRaw.isNullOrEmpty() && saveRootRaw != "default") {
                File(saveRootRaw)
            } else {
                File("$externalRoot/retroplayarch/states")
            }
            
            val coreSaveDir = File(saveRoot, coreKey)
            
            if (!coreSaveDir.exists()) return null
            
            val romName = getRetroArchGameName(romPath)
            
            val autoFile = File(coreSaveDir, "$romName.state.auto")
            return if (autoFile.exists()) autoFile.absolutePath else null
            
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error checking auto-save path", e)
            return null
        }
    }
}
