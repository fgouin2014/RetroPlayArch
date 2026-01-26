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
     * Applies Kiosk mode fusion by permanently appending retroarch-kiosk.cfg to retroarch.cfg
     * This is done once and uses markers to prevent duplicate application.
     * 
     * @param context Android context
     * @return true if fusion was applied or already exists, false on error
     */
    fun applyKioskFusion(context: Context): Boolean {
        try {
            // 1. Get main config path
            val configPath = UserPreferences.getDefaultConfigPath(context)
            val configFile = File(configPath)
            
            if (!configFile.exists()) {
                android.util.Log.w("ConfigFileHelper", "Main config does not exist: $configPath")
                return false
            }
            
            // 2. Read existing content
            var content = configFile.readText()
            
            // 3. CLEANUP: Remove ANY existing Kiosk block (to ensure we re-apply cleanly at the end)
            // This handles the case where RetroArch kept the markers but maybe messed up the order or values.
            // We want our Kiosk config to ALWAYS be the last thing in the file (highest priority).
            val startMarker = "# === PHOENIX KIOSK MODE START ==="
            val endMarker = "# === PHOENIX KIOSK MODE END ==="
            
            if (content.contains(startMarker) && content.contains(endMarker)) {
                try {
                    val startIndex = content.indexOf(startMarker)
                    // Find end of the block (after the end marker)
                    val endIndex = content.indexOf(endMarker) + endMarker.length
                    
                    if (startIndex != -1 && endIndex != -1 && endIndex > startIndex) {
                        // Remove the block including markers and potentially surrounding newlines
                        val before = content.substring(0, startIndex).trimEnd()
                        val after = content.substring(endIndex).trimStart()
                        content = if (after.isNotEmpty()) "$before\n$after" else before
                        android.util.Log.i("ConfigFileHelper", "Removed existing Kiosk block for clean re-application")
                    }
                } catch (e: Exception) {
                    android.util.Log.w("ConfigFileHelper", "Failed to clean existing Kiosk block", e)
                }
            }
            
            // 4. Get kiosk config path (app-scoped storage)
            val kioskPath = context.getExternalFilesDir(null)?.absolutePath + "/retroarch-kiosk.cfg"
            val kioskFile = File(kioskPath)
            
            if (!kioskFile.exists()) {
                android.util.Log.w("ConfigFileHelper", "Kiosk config not found: $kioskPath")
                return false
            }
            
            // 5. Read kiosk config
            val kioskContent = kioskFile.readText().trim()
            
            // 6. Append kiosk config (Clean Fresh Append at the VERY END)
            val fusedContent = buildString {
                append(content)
                if (content.isNotEmpty() && !content.endsWith("\n")) append("\n")
                append("\n$startMarker\n")
                append("# This section was automatically added to enable Kiosk restrictions\n")
                append("# DO NOT REMOVE these markers\n")
                append(kioskContent)
                append("\n$endMarker\n")
            }
            
            // 7. Write fused config
            configFile.writeText(fusedContent)
            android.util.Log.i("ConfigFileHelper", "Kiosk fusion applied successfully (Clean & Append)")
            return true
            
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error applying Kiosk fusion", e)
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
    fun setGameAutoLoad(context: Context, coreName: String, romName: String, enable: Boolean): Boolean {
        try {
            if (coreName.isEmpty() || romName.isEmpty()) return false
            
            // 1. Construct path to game override
            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            val configDir = File("$externalRoot/retroplayarch/config")
            val coreConfigDir = File(configDir, coreName)
            
            if (!coreConfigDir.exists()) coreConfigDir.mkdirs()
            
            val gameConfigFile = File(coreConfigDir, "$romName.cfg")
            
            // 2. Read existing content (or start empty)
            var content = if (gameConfigFile.exists()) gameConfigFile.readText() else ""
            
            // 3. Define target lines
            val autoLoadLine = if (enable) "savestate_auto_load = \"true\"" else "savestate_auto_load = \"false\""
            val slotLine = "state_slot = \"-1\""
            
            // 4. Replace or append lines using regex
            val autoLoadRegex = Regex("^savestate_auto_load\\s*=.*$", RegexOption.MULTILINE)
            val slotRegex = Regex("^state_slot\\s*=.*$", RegexOption.MULTILINE)
            
            var updated = content
            
            // Replace auto_load line
            if (autoLoadRegex.containsMatchIn(updated)) {
                updated = autoLoadRegex.replace(updated, autoLoadLine)
            } else {
                // Append if not found
                if (updated.isNotEmpty() && !updated.endsWith("\n")) updated += "\n"
                updated += "$autoLoadLine\n"
            }
            
            // Replace slot line (always set to -1)
            if (slotRegex.containsMatchIn(updated)) {
                updated = slotRegex.replace(updated, slotLine)
            } else {
                // Append if not found
                if (updated.isNotEmpty() && !updated.endsWith("\n")) updated += "\n"
                updated += "$slotLine\n"
            }
            
            // 5. Write back
            gameConfigFile.writeText(updated)
            android.util.Log.i("ConfigFileHelper", "Game auto-load set to $enable: ${gameConfigFile.absolutePath}")
            return true
            
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error setting game auto-load", e)
            return false
        }
    }

    /**
     * Copy a save state file to .state.auto
     * 
     * @param sourcePath Path to the source save state (e.g. /path/to/game.state1)
     * @param autoPath Path to the auto save (e.g. /path/to/game.state.auto)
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
     * 
     * @param context App context
     * @param romPath Full path to the ROM file
     * @param coreName Display name of the core
     * @return Path to .state.auto if it exists, null otherwise
     */
    fun getAutoSavePath(context: Context, romPath: String, coreName: String): String? {
        try {
            // Get save directory using the same logic as SaveHelper
            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            val saveRoot = File("$externalRoot/retroplayarch/states")
            val coreSaveDir = File(saveRoot, coreName)
            
            if (!coreSaveDir.exists()) return null
            
            // Extract ROM base name (without extension)
            val romFile = File(romPath)
            var baseName = romFile.nameWithoutExtension
            
            // Handle .zip#file syntax
            if (baseName.contains("#")) {
                baseName = baseName.substringAfter("#")
                if (baseName.contains(".")) {
                    baseName = baseName.substringBeforeLast(".")
                }
            }
            
            // Check for auto save
            val autoFile = File(coreSaveDir, "$baseName.state.auto")
            return if (autoFile.exists()) autoFile.absolutePath else null
            
        } catch (e: Exception) {
            android.util.Log.e("ConfigFileHelper", "Error checking auto-save path", e)
            return null
        }
    }

    /**
     * Performs a non-destructive update of a key-value configuration file.
     * Preserves comments, whitespace, and formatting of untouched lines.
     * 
     * @param targetFile The file to update
     * @param updates A map of key to new value (as string)
     */
    fun writeConfigSurgically(targetFile: File, updates: Map<String, String>) {
        if (!targetFile.exists()) {
            // Fresh creation
            val content = updates.entries.joinToString("\n") { (k, v) -> 
                if (v.startsWith("\"")) "$k = $v" else "$k = \"$v\"" 
            }
            targetFile.writeText(content + "\n")
            return
        }

        val lines = targetFile.readLines().toMutableList()
        val remainingUpdates = updates.toMutableMap()

        // 1. Update existing keys
        for (i in lines.indices) {
            val line = lines[i].trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (!line.contains("=")) continue

            val key = line.substringBefore("=").trim()
            if (remainingUpdates.containsKey(key)) {
                val newValue = remainingUpdates.remove(key)
                // Preserve quotes if they weren't passed in the update value
                var finalValue = newValue ?: ""
                if (!finalValue.startsWith("\"")) {
                    finalValue = "\"$finalValue\""
                }
                
                // Construct new line with original key (preserves case/spacing of key itself if possible, 
                // but here we just align to RetroArch's "key = value" standard)
                lines[i] = "$key = $finalValue"
            }
        }

        // 2. Append new keys at the end
        if (remainingUpdates.isNotEmpty()) {
            if (lines.isNotEmpty() && lines.last().isNotBlank()) {
                lines.add("") // Add newline before new section
            }
            remainingUpdates.forEach { (k, v) ->
                val finalValue = if (v.startsWith("\"")) v else "\"$v\""
                lines.add("$k = $finalValue")
            }
        }

        // 3. Write back
        targetFile.writeText(lines.joinToString("\n") + "\n")
    }
}
