package com.retroplayarch.browser.retroplay

import android.content.Context
import com.retroplayarch.browser.preferences.util.UserPreferences
import java.io.File

object OverlayManager {

    /**
     * Lists all overlays categorized by their parent folder name.
     * "Flat" will be the primary category.
     */
    fun listCategorizedOverlays(context: Context): Map<String, List<File>> {
        val overlaysRoot = AssetsDownloader.getOverlaysPath(context)
        val gamepadsDir = File(overlaysRoot, "gamepads")
        
        if (!gamepadsDir.exists() || !gamepadsDir.isDirectory) {
            return emptyMap()
        }

        val result = mutableMapOf<String, MutableList<File>>()
        
        // Scan subdirectories
        gamepadsDir.listFiles()?.forEach { subDir ->
            if (subDir.isDirectory) {
                val categoryName = when (subDir.name.lowercase()) {
                    "flat" -> "Flat"
                    "arcade" -> "Arcade" // Still allow 'arcade' if exists
                    "arcade-cycler" -> "Arcade (Old Cycler)"
                    "arcade-auto" -> "Arcade (Old Auto)"
                    "arcade-retroplay" -> "Arcade (RetroPlay) 🎮"
                    "neo-retropad" -> "Neo-Retropad"
                    else -> subDir.name.replaceFirstChar { it.uppercase() }
                }
                
                val cfgs = subDir.listFiles { _, name -> name.endsWith(".cfg") }
                    ?.sortedBy { it.name }
                
                if (!cfgs.isNullOrEmpty()) {
                    val list = result.getOrPut(categoryName) { mutableListOf() }
                    list.addAll(cfgs)
                }
                
                // Shallow recursive scan (1 level deeper for folders like 'arcade/...')
                subDir.listFiles()?.forEach { nested ->
                    if (nested.isDirectory) {
                        val nestedCfgs = nested.listFiles { _, name -> name.endsWith(".cfg") }
                        if (!nestedCfgs.isNullOrEmpty()) {
                            val list = result.getOrPut(categoryName) { mutableListOf() }
                            list.addAll(nestedCfgs)
                        }
                    }
                }
            }
        }
        
        return result.mapValues { it.value.distinctBy { file -> file.absolutePath }.sortedBy { file -> file.name } }
    }

    fun getDefaultOverlayPath(context: Context): File {
        val overlaysRoot = AssetsDownloader.getOverlaysPath(context)
        return File(overlaysRoot, "gamepads/neo-retropad/neo-retropad.cfg")
    }

    fun getOverlaysRootDir(context: Context): File {
        return File(AssetsDownloader.getOverlaysPath(context), "gamepads")
    }

    suspend fun setSystemOverlay(context: Context, overlayFile: File, coreName: String, systemName: String, romPath: String? = null): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val resolvedSystem = resolveRealSystemName(romPath, systemName)
        
        ConfigFileHelper.updateDirectoryOverride(context, coreName, resolvedSystem, mapOf(
            "input_overlay" to "\"${overlayFile.absolutePath}\"",
            "input_overlay_enable" to "\"true\""
        ))
    }

    /**
     * Resolves the real system name (folder name) if given a virtual system name like "History".
     */
    fun resolveRealSystemName(romPath: String?, systemName: String): String {
        return if (systemName == "History" || systemName == "Favorites" || systemName.startsWith("content_")) {
            if (romPath != null && romPath.isNotEmpty()) {
                val file = File(romPath)
                file.parentFile?.name ?: systemName
            } else {
                systemName
            }
        } else {
            systemName
        }
    }

    suspend fun setGameOverlay(context: Context, overlayFile: File, coreName: String, romPath: String): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        android.util.Log.i("OverlayManager", "Setting Game Overlay: ${overlayFile.absolutePath} for Core: $coreName / ROM: $romPath")
        
        // 1. Update Database (for Phoenix persistence)
        val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
        db.gameDao().updatePreferredOverlay(romPath, overlayFile.absolutePath)

        // 2. Update RetroArch Override (for technical application)
        val result = ConfigFileHelper.updateGameOverride(context, coreName, romPath, mapOf(
            "input_overlay" to "\"${overlayFile.absolutePath}\"",
            "input_overlay_enable" to "\"true\""
        ))
        
        android.util.Log.i("OverlayManager", "Result of updateGameOverride: $result")
        result
    }

    /**
     * Updates retroarch.cfg with the new input_overlay path.
     */
    suspend fun setOverlay(context: Context, overlayFile: File): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val configPath = UserPreferences.getDefaultConfigPath(context)
            com.retroplayarch.browser.preferences.util.ConfigFile.writeSurgically(configPath, mapOf(
                "input_overlay" to "\"${overlayFile.absolutePath}\"",
                "input_overlay_enable" to "\"true\""
            ))
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
