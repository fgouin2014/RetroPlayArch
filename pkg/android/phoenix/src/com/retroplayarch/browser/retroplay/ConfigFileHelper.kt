package com.retroplayarch.browser.retroplay

import android.content.Context
import com.retroplayarch.browser.preferences.util.UserPreferences
import java.io.File

object ConfigFileHelper {

    fun createKioskConfig(context: Context, extraOverrides: Map<String, String> = emptyMap()): String {
        val defaultConfigPath = UserPreferences.getDefaultConfigPath(context)
        val defaultConfigFile = File(defaultConfigPath)
        
        // Define paths (Use same directory as default config to ensure asset resolution works)
        // Fix: proper handling of nullable parentFile
        val parentDir = defaultConfigFile.parentFile ?: File(context.applicationInfo.dataDir)
        val kioskConfigPath = File(parentDir, "retroarch-kiosk.cfg")
        
        if (!defaultConfigFile.exists()) {
            return defaultConfigPath // Fallback if no config exists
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
