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
            // Read original config - DEPRECATED for Kiosk
            // User Request: "Keep ONLY settings for kiosk config in retroarch-kiosk.cfg"
            // We do NOT inherit lines from retroarch.cfg anymore.
            val filteredLines = mutableListOf<String>()
            filteredLines.add("# --- KIOSK MODE CONFIGURATION (STANDALONE) ---")
            
            // 1. KIOKS MODE (UI Locks)
            filteredLines.add("menu_show_configurations = \"false\"")
            filteredLines.add("menu_show_load_core = \"false\"")
            filteredLines.add("menu_show_load_content = \"false\"")
            filteredLines.add("menu_show_online_updater = \"false\"")
            filteredLines.add("menu_show_core_updater = \"false\"")
            filteredLines.add("menu_show_help = \"false\"")
            filteredLines.add("menu_show_information = \"false\"")
            filteredLines.add("menu_content_show_playlists = \"false\"")
            filteredLines.add("menu_show_reboot = \"false\"")
            filteredLines.add("menu_show_quit_retroarch = \"true\"")
            filteredLines.add("quick_menu_show_close_content = \"true\"")
            
            filteredLines.add("kiosk_mode_enable = \"true\"")
            filteredLines.add("kiosk_mode_password = \"1234\"")
            
            filteredLines.add("content_show_settings = \"false\"")
            filteredLines.add("content_show_favorites = \"false\"")
            filteredLines.add("content_show_images = \"false\"")
            filteredLines.add("content_show_music = \"false\"")
            filteredLines.add("content_show_video = \"false\"")
            filteredLines.add("content_show_netplay = \"false\"")
            filteredLines.add("content_show_history = \"false\"")
            filteredLines.add("content_show_add = \"false\"")
            filteredLines.add("content_show_explore = \"false\"")
            filteredLines.add("menu_show_restart_retroarch = \"false\"")
            filteredLines.add("content_show_playlists = \"false\"")
            filteredLines.add("content_show_playlist_tabs = \"false\"")
            
            // 2. CUSTOM MODE (Functional Behavior)
            filteredLines.add("quit_on_close_content = \"1\"")       // Hard exit when game closes
            filteredLines.add("menu_savestate_resume = \"false\"")   // Prevents auto-resuming state
            filteredLines.add("menu_allow_tabs_back = \"false\"")    // Prevents navigation back from tabs
            filteredLines.add("menu_driver_navigation = \"false\"")  // Disable menu driver nav
            
            // 3. ESSENTIAL PATHS (Dynamic)
            // We MUST inject these or RetroArch will have no Assets/System dir.
            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            val appExtRoot = "$externalRoot/retroplayarch" 
            
            filteredLines.add("system_directory = \"$appExtRoot/system\"")
            // Assets removed: Fallback to internal /data/user/0/.../assets is safer/standard
            filteredLines.add("thumbnails_directory = \"$appExtRoot/thumbnails\"")
            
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
