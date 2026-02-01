package com.retroplayarch.browser.retroplay

import android.content.Context
import com.retroplayarch.browser.preferences.util.UserPreferences
import java.io.File

object ConfigFileHelper {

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
        val configPath = UserPreferences.getDefaultConfigPath(context)
        val file = File(configPath)
        
        if (!file.exists()) return null
        
        try {
            // Basic parsing: key = "value"
            // Basic parsing: key = "value"
            val lines = file.readLines()
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.startsWith(key) && trimmed.contains("=")) {
                    val parts = trimmed.split("=", limit = 2)
                    if (parts.size == 2 && parts[0].trim() == key) {
                        var value = parts[1].trim()
                        // Remove quotes if present
                        if (value.startsWith("\"") && value.endsWith("\"")) {
                            value = value.substring(1, value.length - 1)
                        }
                        return value
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    /**
     * Generates a temporary fused configuration file for a game launch.
     * This combines the main retroarch.cfg with the Kiosk restrictions.
     * 
     * @param context Android context
     * @return Path to the temporary fused config file
     */
    fun generateRuntimeConfig(context: Context): String {
        try {
            // 0. Ensure source exists on device
            ensureKioskSource(context)

            // 1. Read main config (for PATHS ONLY)
            val mainConfigPath = UserPreferences.getDefaultConfigPath(context)
            val mainFile = File(mainConfigPath)
            
            // Extract ONLY directory/path settings from main config to ensure they work
            val mainLines = if (mainFile.exists()) mainFile.readLines() else emptyList()
            val validPaths = mainLines.filter { line ->
                val key = line.substringBefore("=").trim()
                (key.endsWith("_directory") || key.endsWith("_path") || key == "libretro_directory") && !key.startsWith("#")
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
            val startMarker = "# === PHOENIX KIOSK MODE START ==="
            val endMarker = "# === PHOENIX KIOSK MODE END ==="
            
            val fusedContent = buildString {
                append("# PHOENIX KIOSK RUNTIME\n")
                append(kioskContent)
                append("\n\n")
                append("$startMarker\n")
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
            val startMarker = "# === PHOENIX KIOSK MODE START ==="
            val endMarker = "# === PHOENIX KIOSK MODE END ==="
            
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
    fun applyKioskToOverride(context: Context, coreName: String, contentDirName: String): Boolean {
        try {
            if (coreName.isEmpty() || contentDirName.isEmpty()) return false

            // 1. Determine Paths
            // TARGET: Public External Storage for Overrides (Kept for user accessibility)
            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            val configDir = File("$externalRoot/retroplayarch/config")
            
            // Source: App-Scoped Storage (retroarch-kiosk.cfg)
            val appScopedFilesDir = context.getExternalFilesDir(null)?.absolutePath ?: return false
            
            val coreConfigDir = File(configDir, coreName)
            if (!coreConfigDir.exists()) coreConfigDir.mkdirs()
            
            val overrideFile = File(coreConfigDir, "$contentDirName.cfg")
            
            // 2. Read existing content (create empty if new)
            var content = if (overrideFile.exists()) overrideFile.readText() else ""
            
            // 3. CLEANUP: Remove any existing Kiosk block
            val startMarker = "# === PHOENIX KIOSK MODE START ==="
            val endMarker = "# === PHOENIX KIOSK MODE END ==="
            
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
            
            // 5. Append Kiosk (Clean Append)
            val fusedContent = buildString {
                append(content)
                if (content.isNotEmpty() && !content.endsWith("\n")) append("\n")
                append("\n$startMarker\n")
                append("# Kiosk Mode Injection for Override: $coreName / $contentDirName\n")
                append(kioskContent)
                append("\n$endMarker\n")
            }
            
            // 6. Write Override
            overrideFile.writeText(fusedContent)
            android.util.Log.i("ConfigFileHelper", "Kiosk applied to Override: ${overrideFile.absolutePath}")
            return true
            
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error applying Kiosk to Override", e)
            return false
        }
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

    private fun updateGameOverride(context: Context, coreName: String, romPath: String, updates: Map<String, String>): Boolean {
        try {
            val romName = getRetroArchGameName(romPath)
            
            // DYNAMIC: Read config directory for overrides
            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            val configDirRaw = readConfigValue(context, "config_directory")
            val configDir = if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
                File(configDirRaw)
            } else {
                File("$externalRoot/retroplayarch/config")
            }
            
            val coreConfigDir = File(configDir, coreName)
            if (!coreConfigDir.exists()) coreConfigDir.mkdirs()
            
            val gameConfigFile = File(coreConfigDir, "$romName.cfg")
            
            // Use common surgical writer
            com.retroplayarch.browser.preferences.util.ConfigFile.writeSurgically(gameConfigFile.absolutePath, updates)
            android.util.Log.i("ConfigFileHelper", "Updated override: ${gameConfigFile.absolutePath}")
            return true
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error updating game override: $coreName", e)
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
    fun getAutoSavePath(context: Context, romPath: String, coreName: String): String? {
        try {
            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            
            // DYNAMIC: Read from config
            val saveRootRaw = readConfigValue(context, "savestate_directory")
            val saveRoot = if (!saveRootRaw.isNullOrEmpty() && saveRootRaw != "default") {
                File(saveRootRaw)
            } else {
                File("$externalRoot/retroplayarch/states")
            }
            
            val coreSaveDir = File(saveRoot, coreName)
            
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
