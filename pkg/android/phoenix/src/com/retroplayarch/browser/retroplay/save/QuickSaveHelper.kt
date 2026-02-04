package com.retroplayarch.browser.retroplay.save

import android.content.Context
import java.io.File
import java.util.Date

object QuickSaveHelper {

    data class QuickSaveItem(
        val file: File,
        val displayName: String,
        val date: Long,
        val isAuto: Boolean,
        val screenshotPath: String? = null
    )

    /**
     * Scans specifically for the Inline Dropdown.
     * Returns a flat list of valid states, sorted by newest first.
     * 
     * @param context Application Context
     * @param romPath Path of the ROM file
     * @param coreFileName Filename of the core (e.g., "snes9x_libretro_android.so")
     */
    fun scanForDropdown(context: Context, romPath: String, coreFileName: String): List<QuickSaveItem> {
        val results = mutableListOf<QuickSaveItem>()
        
        // Validate Inputs
        if (romPath.isEmpty() || coreFileName.isEmpty()) return emptyList()
        val romFile = File(romPath)
        
        // 1. Determine Roots (Reuse SaveHelper logic for consistency)
        val roots = SaveHelper.getBrowserRoots(context)
        val stateRoot = roots.first
        
        // 2. Determine Target Directory (Standardized + Legacy Mapping)
        val coreId = com.retroplayarch.browser.retroplay.ConfigFileHelper.getCoreId(context, coreFileName)
        val knownKeys = com.retroplayarch.browser.retroplay.save.StrictCoreMapping.MAP.keys
            .sortedByDescending { it.length }
            
        val coreKey = knownKeys.find { coreFileName.contains(it) }
        val mappedDirName = if (coreKey != null) com.retroplayarch.browser.retroplay.save.StrictCoreMapping.MAP[coreKey] else null
        
        val targetDirs = mutableListOf<File>()
        val candidates = mutableSetOf<String>()
        candidates.add(coreId)
        if (mappedDirName != null) candidates.add(mappedDirName)
        
        for (candidate in candidates) {
            var targetDir = File(stateRoot, candidate)
            
            // Handle Case-Insensitivity (like SaveHelper)
            if (!targetDir.exists()) {
                 val allSubDirs = stateRoot.listFiles { f -> f.isDirectory }
                 if (allSubDirs != null) {
                     val bestMatch = allSubDirs.find { it.name.equals(candidate, ignoreCase = true) }
                     if (bestMatch != null) {
                         targetDir = bestMatch
                     }
                 }
            }

            if (targetDir.exists() && targetDir.isDirectory) {
                targetDirs.add(targetDir)
            }
        }
        
        if (stateRoot.exists()) {
             targetDirs.add(stateRoot)
        }

        // 3. Scan for Matching Files
        val romNameNoExt = romFile.nameWithoutExtension
        
        val seenPaths = mutableSetOf<String>()
        
        for (dir in targetDirs) {
            val files = dir.listFiles() ?: continue
            for (file in files) {
                if (file.isDirectory) continue
                if (seenPaths.contains(file.absolutePath)) continue
                
                val name = file.name
                
                if (name.startsWith(romNameNoExt)) {
                    // Check extension
                    val ext = file.extension
                    val isState = ext == "state" || name.contains(".state") 
                    
                    if (isState) {
                        // Create Item
                        var displayName = "Slot ?"
                        var isAuto = false
                        
                        if (name.endsWith(".auto") || ext == "auto") {
                            displayName = "Auto Save"
                            isAuto = true
                        } else {
                            val rawExt = name.substringAfterLast(".", "")
                            if (rawExt.startsWith("state") && rawExt.length > 5) {
                                val slot = rawExt.substring(5)
                                displayName = "Slot $slot"
                            } else if (rawExt.toIntOrNull() != null) {
                                displayName = "Slot $rawExt" // Old format
                            } else {
                                displayName = "Slot (Main)"
                            }
                        }
                        
                        // Check for PNG screenshot
                        val pngFile = File(dir, "$name.png")
                        val screenPath = if (pngFile.exists()) pngFile.absolutePath else null
                        
                        results.add(QuickSaveItem(file, displayName, file.lastModified(), isAuto, screenPath))
                        seenPaths.add(file.absolutePath)
                    }
                }
            }
        }
        
        return results.sortedByDescending { it.date }
    }
}
