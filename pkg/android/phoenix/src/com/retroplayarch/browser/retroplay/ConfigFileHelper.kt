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

    private const val startMarker = "# --- PHOENIX KIOSK BEGIN ---"
    private const val endMarker = "# --- PHOENIX KIOSK END ---"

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

        // 2. Fallback to filename-based derivation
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
     * 
     * @param context Android context
     * @param romPath Path to the ROM being launched (optional, for smart overlays)
     * @return Path to the temporary fused config file
     */
    fun generateRuntimeConfig(context: Context, romPath: String? = null, coreName: String? = null, contentDirName: String? = null): String {
        try {
            // 0. Ensure source exists on device
            ensureKioskSource(context)
            AssetsDownloader.ensureArcadeAutoOverlays(context)

            // 1. Read main config (for PATHS ONLY)
            val mainConfigPath = UserPreferences.getDefaultConfigPath(context)
            val mainFile = File(mainConfigPath)
            
            // Extract ONLY directory/path settings from main config to ensure they work
            val mainLines = if (mainFile.exists()) mainFile.readLines() else emptyList()
            val validPaths = mainLines.filter { line ->
                val key = line.substringBefore("=").trim()
                // CRITICAL: Exclude input_overlay and config_directory from Global extraction
                // to prevent them from overriding our dynamic values in the runtime config.
                (key.endsWith("_directory") || key.endsWith("_path") || key == "libretro_directory") && 
                !key.startsWith("#") && 
                key != "input_overlay" && 
                key != "config_directory"
            }.joinToString("\n")
            
            // 2. Identify Kiosk source
            val kioskPath = context.getExternalFilesDir(null)?.absolutePath + "/retroarch-kiosk.cfg"
            val kioskFile = File(kioskPath)
            
            // Auto-recovery: If missing, try to re-extract
            if (!kioskFile.exists()) {
                android.util.Log.w("ConfigFileHelper", "Kiosk config missing, attempting re-extraction...")
                ensureKioskSource(context)
            }
            
            if (!kioskFile.exists()) {
                android.util.Log.e("ConfigFileHelper", "Kiosk config still missing. Aborting fusion.")
                return mainConfigPath
            }
            
            val kioskContent = kioskFile.readText().trim()
            
            // 3. Create Fused Content (Kiosk Base + Valid Paths)
            // We put Kiosk content FIRST, then override paths to match device specifics
            
            // 2.5 SMART OVERLAY REDIRECTION
            var finalOverlayInjection = ""
            if (romPath != null) {
                val smartOverlay = getSmartArcadeOverlay(context, romPath)
                if (smartOverlay != null) {
                    finalOverlayInjection = "input_overlay = \"$smartOverlay\"\n"
                }
            }

            val fusedContent = buildString {
                append("# PHOENIX KIOSK RUNTIME\n")
                append(kioskContent)
                append("\n\n")
                if (finalOverlayInjection.isNotEmpty()) {
                    append("# SMART OVERLAY OVERRIDE\n")
                    append(finalOverlayInjection)
                    append("\n")
                }
                append("\n")
                append("# PHOENIX UI OVERLAY SETTINGS\n")
                append("input_overlay_enable = \"true\"\n")
                append("input_overlay_opacity = \"1.000000\"\n")
                // Ensure config_directory is always our custom path if not already in validPaths
                if (!validPaths.contains("config_directory =")) {
                    val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
                    append("config_directory = \"$externalRoot/retroplayarch/config\"\n")
                }
                
                append("\n$startMarker\n")
                append("# INJECTED PATHS FROM MAIN CONFIG\n")
                append(validPaths)
                append("\n$endMarker\n")
            }
            
            // 4. Save to a temporary "runtime" file in app-scoped storage
            // We don't overwrite the main config!
            val runtimeFile = File(context.getExternalFilesDir(null), "retroarch-runtime.cfg")
            runtimeFile.writeText(fusedContent)
            
            android.util.Log.i("ConfigFileHelper", "Generated runtime config: ${runtimeFile.absolutePath}")
            return runtimeFile.absolutePath
            
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error generating runtime config", e)
            return UserPreferences.getDefaultConfigPath(context) // Fallback to main
        }
    }

    /**
     * Internal helper to clean up markers from a config string.
     */
    private fun cleanMarkers(content: String): String {
        if (content.contains(startMarker) && content.contains(endMarker)) {
            val startIndex = content.indexOf(startMarker)
            val endIndex = content.indexOf(endMarker) + endMarker.length
            if (startIndex != -1 && endIndex != -1 && endIndex > startIndex) {
                val before = content.substring(0, startIndex).trimEnd()
                val after = content.substring(endIndex).trimStart()
                return if (after.isNotEmpty()) "$before\n$after" else before
            }
        }
        return content
    }

    /**
     * Ensures the retroarch-kiosk.cfg file is extracted from assets to the files directory.
     */
    fun ensureKioskSource(context: Context) {
        val kioskPath = context.getExternalFilesDir(null)?.absolutePath + "/retroarch-kiosk.cfg"
        val kioskFile = File(kioskPath)
        
        if (!kioskFile.exists()) {
            try {
                context.assets.open("retroarch-kiosk.cfg").use { input ->
                    kioskFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                android.util.Log.i("ConfigFileHelper", "Extracted retroarch-kiosk.cfg from assets")
            } catch (e: Exception) {
                android.util.Log.e("ConfigFileHelper", "Failed to extract kiosk asset", e)
            }
        }
    }

    /**
     * Removes Kiosk markers and restricted settings from the main retroarch.cfg.
     * Use this to "unlock" the config after moving to runtime fusion.
     */
    fun cleanMainConfig(context: Context) {
        try {
            val path = UserPreferences.getDefaultConfigPath(context)
            val file = File(path)
            if (!file.exists()) return
            
            var content = file.readText()
            
            if (content.contains(startMarker) && content.contains(endMarker)) {
                val startIndex = content.indexOf(startMarker)
                val endIndex = content.indexOf(endMarker) + endMarker.length
                
                if (startIndex != -1 && endIndex != -1 && endIndex > startIndex) {
                    val before = content.substring(0, startIndex).trimEnd()
                    val after = content.substring(endIndex).trimStart()
                    val cleaned = if (after.isNotEmpty()) "$before\n$after" else before
                    file.writeText(cleaned)
                    android.util.Log.i("ConfigFileHelper", "Cleaned Kiosk markers from main config")
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Failed to clean main config", e)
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
    fun applyKioskToOverride(context: Context, coreNameOrPath: String, contentDirName: String, romPath: String? = null): Boolean {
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
            
            // 3. CLEANUP: Remove any existing Kiosk block
            
            if (content.contains(startMarker) && content.contains(endMarker)) {
                try {
                    val startIndex = content.indexOf(startMarker)
                    val endIndex = content.indexOf(endMarker) + endMarker.length
                    if (startIndex != -1 && endIndex != -1 && endIndex > startIndex) {
                        val before = content.substring(0, startIndex).trimEnd()
                        val after = content.substring(endIndex).trimStart()
                        content = if (after.isNotEmpty()) "$before\n$after" else before
                    }
                } catch (e: Exception) {
                    android.util.Log.w("ConfigFileHelper", "Failed to clean override Kiosk block", e)
                }
            }
            
            // 4. Get Kiosk Source
            val kioskPath = "$appScopedFilesDir/retroarch-kiosk.cfg"
            val kioskFile = File(kioskPath)
            if (!kioskFile.exists()) return false
            val kioskContent = kioskFile.readText().trim()
            
            // 5. SMART OVERLAY DETECTION (Dynamic)
            var overlayInjection = ""
            val currentOverlayInGlobal = readConfigValue(context, "input_overlay")
            
            // Logic: We inject a smart overlay if:
            // 1. The GLOBAL setting is arcade-auto.cfg AND the override doesn't have another manual selection.
            // 2. OR the override itself explicitly asks for arcade-auto.cfg.
            // 3. OR it's an arcade core/game and we haven't set a manual overlay yet.
            
            val isGlobalAuto = currentOverlayInGlobal?.contains("arcade-auto.cfg") == true
            val isOverrideAuto = content.contains("arcade-auto.cfg")
            val hasOtherManualOverlay = content.contains("input_overlay =") && !isOverrideAuto
            
            val isArcadeCore = coreKey.contains("MAME", ignoreCase = true) || 
                               coreKey.contains("FBNeo", ignoreCase = true) || 
                               coreKey.contains("FinalBurn", ignoreCase = true) ||
                               contentDirName.equals("Arcade", ignoreCase = true) ||
                               contentDirName.equals("MAME", ignoreCase = true)

             if ((isGlobalAuto && !hasOtherManualOverlay) || isOverrideAuto || (isArcadeCore && !hasOtherManualOverlay)) {
                  if (romPath != null) {
                      val smartOverlayPath = getSmartArcadeOverlay(context, romPath)
                      if (!smartOverlayPath.isNullOrEmpty()) {
                          overlayInjection = "input_overlay = \"$smartOverlayPath\"\n"
                          android.util.Log.i("ConfigFileHelper", "Applied Smart Redirection to override: $smartOverlayPath")
                      }
                  }
             }

            // 6. Append Kiosk & Smart Settings (Clean Append)
            val fusedContent = buildString {
                append(content)
                if (content.isNotEmpty() && !content.endsWith("\n")) append("\n")
                append("\n$startMarker\n")
                append("# Injected Meta-Config for Phoenix: $coreKey / $contentDirName\n")
                if (overlayInjection.isNotEmpty()) {
                    append("# SMART OVERLAY (Auto-Redirected)\n")
                    append(overlayInjection)
                    append("\n")
                }
                append(kioskContent)
                append("\n$endMarker\n")
            }
            
            // 7. Write Override
            overrideFile.writeText(fusedContent)
            android.util.Log.i("ConfigFileHelper", "Kiosk/Smart Settings applied to Override: ${overrideFile.absolutePath}")
            return true
            
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error applying Kiosk to Override", e)
            return false
        }
    }

    /**
     * Helper to resolve arcade-auto redirection based on game metadata.
     */
    fun getSmartArcadeOverlay(context: Context, romPath: String): String? {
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
            if (entry != null) {
                val buttonCount = entry.effectiveCount.coerceIn(1, 6)
                val orientation = if (entry.orientation?.lowercase() == "vertical") "portrait" else "landscape"
                val path = "${overlayBase}arcade-auto/$orientation-${buttonCount}b.cfg"
                if (File(path).exists()) return path
            }
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Failed to resolve Smart Arcade Overlay", e)
        }
        
        // Final fallback: standard 6-button landscape (ONLY if it looks like an arcade game)
        val isArcade = romPath.contains("/arcade/", ignoreCase = true) || 
                       romPath.contains("/mame/", ignoreCase = true) || 
                       romPath.contains("/fbneo/", ignoreCase = true) ||
                       romPath.contains("/fba/", ignoreCase = true)
                       
        if (isArcade) {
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
