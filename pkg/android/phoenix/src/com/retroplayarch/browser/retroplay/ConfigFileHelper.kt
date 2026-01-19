package com.retroplayarch.browser.retroplay

import android.content.Context
import com.retroplayarch.browser.preferences.util.UserPreferences
import java.io.File

object ConfigFileHelper {

    fun createKioskConfig(context: Context, extraOverrides: Map<String, String> = emptyMap()): String {
        // FORCE INTERNAL STORAGE for Config Files
        val internalFilesDir = context.filesDir
        
        // 1. Source: Try to find 'retroarch.cfg' in internal storage first, fallback to Preference path
        var defaultConfigPath = File(internalFilesDir, "retroarch.cfg").absolutePath
        var defaultConfigFile = File(defaultConfigPath)
        
        if (!defaultConfigFile.exists()) {
             // Fallback to legacy/external path if internal doesn't exist yet
             val extPath = UserPreferences.getDefaultConfigPath(context)
             val extFile = File(extPath)
             
             if (extFile.exists()) {
                 // COPY external config to internal storage to satisfy core requirements
                 try {
                     extFile.copyTo(File(internalFilesDir, "retroarch.cfg"), overwrite = true)
                     defaultConfigPath = File(internalFilesDir, "retroarch.cfg").absolutePath
                     defaultConfigFile = File(defaultConfigPath)
                 } catch (e: Exception) {
                     e.printStackTrace()
                     // Keep using external as source if copy fails
                     defaultConfigPath = extPath
                     defaultConfigFile = extFile
                 }
             } else {
                 defaultConfigPath = extPath
                 defaultConfigFile = extFile
             }
        }
        
        // 2. Target: ALWAYS write kiosk config to app's internal files directory
        val kioskConfigPath = File(internalFilesDir, "retroarch-kiosk.cfg")
        
        if (!defaultConfigFile.exists()) {
            return kioskConfigPath.absolutePath // Return path to (potentially empty or default) kiosk config rather than null/external if neither exists
        }

        try {
            // Read original config
            val lines = defaultConfigFile.readLines().toMutableList()
            
            // Define Overrides Map
            val overrides = mapOf(
                "menu_show_configurations" to "false",
                // Driver and Scale will be inherited from retroarch.cfg (copied below)
                //"menu_driver" to "glui", 
                //"menu_scale_factor" to "0.75", 
                
                "menu_show_load_core" to "false",
                "menu_show_load_content" to "false",
                "menu_show_online_updater" to "false",
                "menu_show_core_updater" to "false",
                "menu_show_help" to "false",
                "menu_show_information" to "false",
                "menu_content_show_playlists" to "false",
                "menu_show_reboot" to "false",
                "menu_show_quit_retroarch" to "true",
                "quick_menu_show_close_content" to "true",
                "quit_on_close_content" to "1", 
                "menu_driver_navigation" to "false",
                
                // Hard Locking
                "kiosk_mode_enable" to "true",
                "kiosk_mode_password" to "1234", // Dummy
                
                // Content Tabs (Ozone/XMB)
                "content_show_settings" to "false",
                "content_show_favorites" to "false",
                "content_show_images" to "false",
                "content_show_music" to "false",
                "content_show_video" to "false",
                "content_show_netplay" to "false",
                "content_show_history" to "false",
                "content_show_add" to "false",
                "content_show_explore" to "false",
                "menu_show_restart_retroarch" to "false",
                
                // User Requested Restrictions
                "content_show_playlists" to "false",
                "content_show_playlist_tabs" to "false",
                "menu_allow_tabs_back" to "false"
            ).toMutableMap()
            
            // Combine all overrides to ensure we filter them ALL out from the original file
            val allOverrides = overrides + extraOverrides
            
            // Apply Overrides (Remove existing lines first to avoid duplicates)
            val filteredLines = lines.filter { line ->
                val key = line.split("=").firstOrNull()?.trim()
                // Check against ALL overrides
                key == null || !allOverrides.containsKey(key)
            }.toMutableList()
            
            // Append Overrides
            filteredLines.add("\n# --- KIOSK MODE OVERRIDES ---")
            
            // CRITICAL: Ensure system/assets paths are ABSOLUTE and reachable
            // When running from internal config, relative paths might break or point to empty internal folders.
            // We force them to the known external location where the user's data actually is.
            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            val appExtRoot = "$externalRoot/retroplayarch" // Simplified based on logs
            
            if (!allOverrides.containsKey("system_directory")) {
                 filteredLines.add("system_directory = \"$appExtRoot/system\"")
            }
             if (!allOverrides.containsKey("assets_directory")) {
                 filteredLines.add("assets_directory = \"$appExtRoot/assets\"")
            }
            // End Critical Fix
            
            allOverrides.forEach { (key, value) ->
                if (value == "true" || value == "false" || value.toLongOrNull() != null) {
                    filteredLines.add("$key = $value")
                } else {
                    filteredLines.add("$key = \"$value\"")
                }
            }
            
            // Write new file
            kioskConfigPath.writeText(filteredLines.joinToString("\n"))
            
            return kioskConfigPath.absolutePath
            
        } catch (e: Exception) {
            e.printStackTrace()
            return defaultConfigPath // Fallback on error
        }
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
}
