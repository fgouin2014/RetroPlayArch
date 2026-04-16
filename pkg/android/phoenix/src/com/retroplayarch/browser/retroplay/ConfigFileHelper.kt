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
    fun getCoreId(context: Context?, coreNameOrPath: String?): String {
        if (coreNameOrPath == null || coreNameOrPath.isEmpty() || coreNameOrPath == "DETECT") return "Unknown"
        
        var id: String? = null

        // 1. Try to get it from the .info file (Most Accurate for RetroArch)
        if (context != null) {
            id = com.retroplayarch.browser.retroplay.save.CoreInfoHelper.getCoreDisplayName(context, coreNameOrPath)
        }

        // 2. Try Strict Mapping (User Preference / Fallback for consistent naming)
        if (id == null) {
            val rawFileName = coreNameOrPath.substringAfterLast("/").substringAfterLast("\\")
            val rawKey = rawFileName.removeSuffix(".so").lowercase()
            val sanitized = rawKey.removeSuffix("_android").removeSuffix("_libretro")
            
            // PHOENIX: Aggressive case-insensitive lookup
            val map = com.retroplayarch.browser.retroplay.save.StrictCoreMapping.MAP
            id = map["${sanitized}_libretro"] 
                 ?: map[sanitized]
                 ?: map[rawKey]
                 ?: map.entries.find { it.key.lowercase() == sanitized }?.value
        }

        // 3. Fallback to filename-based derivation
        if (id == null) {
            var derived = coreNameOrPath.substringAfterLast("/")
            derived = derived.substringBefore(".zip").substringBefore(".so")
            
            derived = derived.removeSuffix("_libretro_android").removeSuffix("_libretro").removeSuffix("_android")
            
            id = derived.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() }
        }

        // PHOENIX: Standardize MAME names
        if (id.startsWith("MAME", ignoreCase = true) && id.contains("(")) {
            id = id.substringBefore("(").trim()
        }

        return id
    }

    /**
     * Generates a temporary fused configuration file for a game launch.
     * This combines the main retroarch.cfg with the Kiosk restrictions.
     */
    /**
     * Surgically applies or removes Kiosk mode settings in the main retroarch.cfg.
     * This ensures the settings are respected by the RetroArch core and Java wrapper.
     */
    /**
     * PHOENIX: Deprecated surgical write. 
     * We now prefer generateRuntimeConfig which uses a transient fused config.
     */
    fun setKioskMode(context: Context, enabled: Boolean) {
        try {
            val mainConfigPath = UserPreferences.getDefaultConfigPath(context)
            val updates = mutableMapOf<String, String>()
            
            if (enabled) {
                ensureKioskSource(context)
                val kioskSource = File(context.getExternalFilesDir(null), "retroarch-kiosk.cfg")
                if (kioskSource.exists()) {
                    val kioskConfig = com.retroplayarch.browser.preferences.util.ConfigFile(kioskSource.absolutePath)
                    kioskConfig.allKeys.forEach { key ->
                        updates[key] = kioskConfig.getString(key) ?: ""
                    }
                }
            } else {
                updates["menu_show_advanced_settings"] = "\"true\""
                updates["kiosk_mode_enable"] = "\"false\""
                updates["content_show_settings"] = "\"true\""
                updates["content_show_favorites"] = "\"true\""
                updates["content_show_images"] = "\"true\""
                updates["content_show_music"] = "\"true\""
                updates["content_show_video"] = "\"true\""
                updates["content_show_netplay"] = "\"true\""
                updates["content_show_history"] = "\"true\""
                updates["content_show_add"] = "\"true\""
                updates["content_show_playlists"] = "\"true\""
                updates["content_show_explore"] = "\"true\""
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
    /**
     * PHOENIX: Generates a temporary "fused" configuration file for RetroArch.
     * This file '#include's the main retroarch.cfg and appends Kiosk/Overlay overrides.
     * This prevents race conditions and ensures Kiosk mode is only active for this specific launch.
     */
    suspend fun generateRuntimeConfig(context: Context, kioskEnabled: Boolean = true, romPath: String? = null, coreName: String? = null, forceIsolated: Boolean = false): String {
        val mainConfig = UserPreferences.getDefaultConfigPath(context)
        val fusedFile = File(context.cacheDir, "fused.cfg")
        
        try {
            fusedFile.bufferedWriter().use { writer ->
                writer.write("# Phoenix Isolated Runtime Configuration\n")
                writer.write("# Generated at: ${java.util.Date()}\n\n")
                
                if (forceIsolated) {
                    writer.write("# --- ISOLATED MODE (Bypassing main config) ---\n")
                    injectSafeDefaults(context, writer)
                } else {
                    // Use #include to pull in main vconfiguration
                    writer.write("#include \"$mainConfig\"\n\n")
                }
                
                if (kioskEnabled) {
                    ensureKioskSource(context)
                    val kioskSource = File(context.getExternalFilesDir(null), "retroarch-kiosk.cfg")
                    if (kioskSource.exists()) {
                        writer.write("# --- Kiosk Overrides ---\n")
                        writer.write(kioskSource.readText())
                        writer.write("\n")
                        android.util.Log.i("ConfigFileHelper", "Attached Kiosk overrides to fused.cfg")
                    }
                }

                // PHOENIX: Inject Overlay Override directly into Runtime Config
                if (romPath != null) {
                    val overlayPath = getSmartArcadeOverlay(context, romPath, coreName)
                    if (overlayPath != null) {
                        val overlayFile = File(overlayPath)
                        val overlayDir = overlayFile.parent ?: ""
                        
                        writer.write("# --- Runtime Overlay Injection ---\n")
                        writer.write("input_overlay = \"$overlayPath\"\n")
                        writer.write("input_overlay_enable = \"true\"\n")
                        writer.write("input_overlay_opacity = \"1.000000\"\n")
                        writer.write("input_overlay_scale = \"1.000000\"\n")
                        writer.write("input_overlay_hide_in_menu = \"true\"\n")
                        writer.write("input_overlay_hide_when_gamepad_connected = \"false\"\n")
                        writer.write("config_save_on_exit = \"false\"\n")
                        
                        if (overlayDir.isNotEmpty()) {
                            writer.write("overlay_directory = \"$overlayDir\"\n")
                        }
                        
                        android.util.Log.i("ConfigFileHelper", "Injected Overlay to fused.cfg: $overlayPath (Dir: $overlayDir)")
                    }
                }

                // Force Core Path if passed as filename
                if (coreName != null && coreName.endsWith(".so")) {
                    writer.write("libretro_path = \"$coreName\"\n")
                }
            }
            return fusedFile.absolutePath
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Failed to generate fused config", e)
            return mainConfig
        }
    }

    /**
     * Injects a set of "Gold Standard" paths to ensure the native engine doesn't 
     * depend on a corrupted main config.
     */
    private fun injectSafeDefaults(context: Context, writer: java.io.Writer) {
        val sharedSystemDir = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/system")
        if (!sharedSystemDir.exists()) sharedSystemDir.mkdirs()

        // PHOENIX: Universal Storage Redirection to "Safe Zone"
        val root = context.getExternalFilesDir(null)?.absolutePath ?: (android.os.Environment.getExternalStorageDirectory().absolutePath + "/retroplayarch")
        val data = context.applicationInfo.dataDir
        
        val defaults = mapOf(
            "libretro_directory" to "$data/cores",
            "libretro_info_path" to "$data/info",
            "content_database_path" to "$data/database/rdb",
            "cheat_database_path" to "$data/cheats",
            "cursor_directory" to "$data/database/cursors",
            "screenshot_directory" to "$root/screenshots",
            "savestate_directory" to "$root/states",
            "savefile_directory" to "$root/saves",
            "system_directory" to (android.os.Environment.getExternalStorageDirectory().absolutePath + "/retroplayarch/system"), // PHOENIX: Shared BIOS folder
            "playlist_directory" to "$root/playlists",
            "thumbnails_directory" to "$root/thumbnails",
            "assets_directory" to "$data/assets",
            "joypad_autoconfig_dir" to "$data/autoconfig",
            "video_filter_dir" to "$data/filters/video",
            "audio_filter_dir" to "$data/filters/audio",
            "video_shader_dir" to "$data/shaders/shaders_glsl",
            "core_assets_directory" to "$root/downloads",
            "cache_directory" to "$root/temp",
            "rgui_browser_directory" to root,
            "overlay_directory" to "$root/overlays",
            "video_driver" to "gl",
            "audio_driver" to "opensl",
            "input_driver" to "android",
            "menu_driver" to "glui", // PHOENIX: Use touch-friendly menu as failsafe
            "audio_enable" to "true",
            "video_vsync" to "true",
            "video_fullscreen" to "true",
            "config_save_on_exit" to "false",
            "input_autodetect_enable" to "true",
            "input_joypad_driver" to "android"
        )

        defaults.forEach { (k, v) ->
            writer.write("$k = $v\n")
        }
        writer.write("\n")
    }

    /**
     * Ensures the retroarch-kiosk.cfg file is extracted from assets to the files directory.
     */
    fun ensureKioskSource(context: Context, force: Boolean = false) {
        val kioskPath = context.getExternalFilesDir(null)?.absolutePath + "/retroarch-kiosk.cfg"
        val kioskFile = File(kioskPath)
        
        if (!kioskFile.exists() || force) {
            try {
                val assetContent = context.assets.open("retroarch-kiosk.cfg").use { it.readBytes() }
                if (kioskFile.exists() && java.util.Arrays.equals(assetContent, kioskFile.readBytes())) {
                    android.util.Log.d("ConfigFileHelper", "Kiosk source already matches assets. Skipping write.")
                    return
                }

                kioskFile.writeBytes(assetContent)
                android.util.Log.i("ConfigFileHelper", "Extracted retroarch-kiosk.cfg from assets (force=$force)")
            } catch (e: Exception) {
                android.util.Log.e("ConfigFileHelper", "Failed to extract kiosk asset", e)
            }
        }
    }

    /**
     * Removes Kiosk restricted settings from the main retroarch.cfg (Unlocks the interface).
     * This ensures that "Advanced Parameters" always provides a full experience.
     */
    fun cleanMainConfig(context: Context) {
        val mainConfig = UserPreferences.getDefaultConfigPath(context)
        val updates = mapOf(
            "kiosk_mode_enable" to "false",
            "menu_show_configurations" to "true",
            "menu_show_load_core" to "true",
            "menu_show_load_content" to "true",
            "menu_show_online_updater" to "true",
            "menu_show_core_updater" to "true",
            "menu_show_advanced_settings" to "true",
            "content_show_settings" to "true",
            "content_show_favorites" to "true",
            "content_show_history" to "true",
            "content_show_add" to "true",
            "content_show_playlists" to "true",
            "config_save_on_exit" to "true"
        )
        
        try {
            com.retroplayarch.browser.preferences.util.ConfigFile.writeSurgically(mainConfig, updates)
            android.util.Log.i("ConfigFileHelper", "Main configuration unlocked (Kiosk settings purged)")
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Failed to unlock main config", e)
        }
    }

    /**
     * Applies Smart Arcade Redirection to a game-specific override.
     * Only applies if no manual overlay is already configured in the override.
     */
    suspend fun applySmartOverlayToOverride(context: Context, coreNameOrPath: String, romPath: String): Boolean {
        try {
            // Use coreId to ensure we use the library name (e.g., MAME 2003) for the folder name
            val coreKey = getCoreId(context, coreNameOrPath)
            if (coreKey == "Unknown") return false

            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            
            // PHOENIX: IMPORTANT - RetroArch on Android stores config overrides here:
            // /storage/emulated/0/retroplayarch/config/<CoreId>/<GameName>.cfg
            // 1. Check for User-Preferred Overlay in Database (Strongest Priority)
            val smartOverlayPath = getSmartArcadeOverlay(context, romPath)
            
            if (smartOverlayPath != null) {
                // If we found a specific overlay (either user-selected or auto-calculated),
                // we FORCE apply it to the override file. 
                // This ensures that even if the file exists from a previous launch,
                // the current selection is respected on launch.
                return updateGameOverride(context, coreNameOrPath, romPath, mapOf(
                    "input_overlay" to "\"$smartOverlayPath\"",
                    "input_overlay_enable" to "\"true\"",
                    "overlay_directory" to "\"${File(smartOverlayPath).parent ?: ""}\""
                ))
            }

            // 1b. Check if a System-level override exists and has an overlay (e.g., Arcade Cycle)
            val directoryName = File(romPath).parentFile?.name ?: ""
            if (directoryName.isNotEmpty()) {
                val sysOverrideFile = File("$externalRoot/retroplayarch/config/$coreKey/$directoryName.cfg")
                if (sysOverrideFile.exists()) {
                    val sysContent = sysOverrideFile.readText()
                    if (sysContent.contains("input_overlay =")) {
                        android.util.Log.i("ConfigFileHelper", "System-level overlay detected for $directoryName. Skipping Smart Overlay.")
                        return true
                    }
                }
            }

            // 2. Check if we should apply smart redirection
            val isArcadeCore = coreKey.contains("MAME", ignoreCase = true) || 
                               coreKey.contains("FBNeo", ignoreCase = true) || 
                               coreKey.contains("FinalBurn", ignoreCase = true)
            
            if (!isArcadeCore) return false

            val arcadeOverlayPath = getSmartArcadeOverlay(context, romPath, coreNameOrPath) ?: return false
            
            // 3. Write CLEAN game override
            return updateGameOverride(context, coreNameOrPath, romPath, mapOf(
                "input_overlay" to "\"$arcadeOverlayPath\"",
                "input_overlay_enable" to "\"true\"",
                "overlay_directory" to "\"${File(arcadeOverlayPath).parent ?: ""}\""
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
     * PHOENIX: Sanitizes a ROM name by removing common tags (brackets, parentheses).
     * Used for metadata lookup and overlay matching without modifying the original path.
     * Example: "Super Mario Bros. (USA) [!]" -> "Super Mario Bros."
     */
    fun sanitizeRomName(romPathOrName: String): String {
        val name = romPathOrName.substringAfterLast("/").substringAfterLast("\\").substringBeforeLast(".")
        // PHOENIX: Cleanly remove (tags) and [tags]
        return name.replace(Regex("\\s*(\\(.*?\\)|\\[.*?\\])"), "").trim()
    }

    suspend fun getSmartArcadeOverlay(context: Context, romPath: String, coreNameOrPath: String? = null): String? {
        val isArcadeCore = if (coreNameOrPath != null) {
            val coreKey = getCoreId(context, coreNameOrPath)
            coreKey.contains("MAME", ignoreCase = true) || 
            coreKey.contains("FBNeo", ignoreCase = true) || 
            coreKey.contains("FinalBurn", ignoreCase = true)
        } else false

        try {
            // PHOENIX: Ensure arcade mapping is loaded before processing
            com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.ensureLoaded(context)

            val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
            val game = db.gameDao().getGameByPath(romPath)
            
            val overlayBase = AssetsDownloader.getOverlaysPath(context) + "/gamepads/"

            if (game != null && game.preferredOverlay.isNotEmpty()) {
                val resolvedOverlay = if (game.preferredOverlay.startsWith("/")) {
                    game.preferredOverlay
                } else {
                    overlayBase + game.preferredOverlay
                }
                
                // Only return early if the preferred overlay is NOT the auto-marker.
                // If the user deliberately selected "Arcade (Auto)" we should let the code fall
                // through to the dynamic layout calculation below.
                if (!resolvedOverlay.endsWith("arcade-auto.cfg")) {
                    return resolvedOverlay
                }
            }
            
            // On-the-fly resolution fallback (useful if DB not synced)
            val rawName = File(romPath).nameWithoutExtension
            val romName = sanitizeRomName(rawName)
            
            val entry = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(rawName) 
                     ?: com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(romName)
                     
            if (entry != null || (game != null && !game.orientation.isNullOrEmpty())) {
                val buttonCount = game?.arcadeButtons ?: entry?.effectiveCount ?: 0
                val targetCount = buttonCount.coerceIn(0, 6)
                
                // PHOENIX: Priority path matches GameDataManager
                val path = "${overlayBase}arcade-retroplay/retroplay-$targetCount.cfg"
                if (File(path).exists()) return path
                
                // Legacy Fallback
                val orientation = (game?.orientation ?: entry?.orientation)?.lowercase() ?: "landscape"
                val targetOrientation = if (orientation == "vertical" || orientation == "portrait") "portrait" else "landscape"
                val fallbackPath = "${overlayBase}arcade-auto/$targetOrientation-${targetCount.coerceIn(1, 6)}b.cfg"
                if (File(fallbackPath).exists()) return fallbackPath
            }
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Failed to resolve Smart Arcade Overlay for $romPath", e)
        }
        
        // Final fallback: standard 6-button landscape (ONLY if it looks like an arcade game)
        val isArcadePath = romPath.contains("arcade", ignoreCase = true) || 
                           romPath.contains("mame", ignoreCase = true) || 
                           romPath.contains("fbneo", ignoreCase = true) ||
                           romPath.contains("fba", ignoreCase = true) ||
                           romPath.contains("cps", ignoreCase = true) ||
                           romPath.contains("neogeo", ignoreCase = true)
                       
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
