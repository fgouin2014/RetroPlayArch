package com.retroplayarch.browser.retroplay

import android.content.Context
import com.retroplayarch.browser.preferences.util.UserPreferences
import java.io.File

object OverlayManager {

    /**
     * Returns the directory where flat overlays are stored:
     * .../overlays/gamepads/flat
     */
    fun getFlatOverlaysDir(context: Context): File {
        val overlaysRoot = AssetsDownloader.getOverlaysPath(context)
        return File(overlaysRoot, "gamepads/flat")
    }

    fun getDefaultOverlayPath(context: Context): File {
        val overlaysRoot = AssetsDownloader.getOverlaysPath(context)
        return File(overlaysRoot, "gamepads/neo-retropad/neo-retropad.cfg")
    }

    fun getOverlaysRootDir(context: Context): File {
        return File(AssetsDownloader.getOverlaysPath(context), "gamepads")
    }

    /**
     * Lists all .cfg files in the gamepads/flat directory.
     * Returns empty list if directory doesn't exist.
     */
    fun listFlatOverlays(context: Context): List<File> {
        val dir = getFlatOverlaysDir(context)
        if (!dir.exists() || !dir.isDirectory) {
            return emptyList()
        }
        return dir.listFiles { _, name -> name.endsWith(".cfg") }
            ?.sortedBy { it.name }
            ?: emptyList()
    }

    /**
     * Updates retroarch.cfg with the new input_overlay path.
     */
    fun setOverlay(context: Context, overlayFile: File): Boolean {
        val configPath = UserPreferences.getDefaultConfigPath(context)
        val configFile = File(configPath)
        
        if (!configFile.exists()) {
            return false
        }

        try {
            val lines = configFile.readLines().toMutableList()
            var replaced = false
            val newLine = "input_overlay = \"${overlayFile.absolutePath}\""

            for (i in lines.indices) {
                if (lines[i].trim().startsWith("input_overlay =")) {
                     lines[i] = newLine
                     replaced = true
                     break
                }
            }
            
            if (!replaced) {
                lines.add(newLine)
            }
            
            configFile.writeText(lines.joinToString("\n"))
            return true
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        }
    }
}
