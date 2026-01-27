package com.retroplayarch.browser.retroplay.save

import android.content.Context
import com.retroplayarch.browser.preferences.util.ConfigFile
import com.retroplayarch.browser.preferences.util.UserPreferences
import java.io.File
import java.util.Date

object SaveHelper {

    data class SaveState(
        val file: File,
        val date: Long,
        val slotString: String, // "Auto", "Slot 1", etc.

        val screenshotPath: String? = null,
        val directoryLabel: String = "ROOT"
    )

    data class SaveFile(
        val file: File,
        val date: Long
    )

    data class GameSaves(
        val states: List<SaveState>,
        val saves: List<SaveFile>
    )

    data class BrowserItem(
        val file: File,
        val isDirectory: Boolean,
        val name: String,
        val date: Long,
        val type: ItemType
    )

    enum class ItemType {
        FOLDER,
        UP,
        STATE,
        SAVE
    }

    /**
     * Browses a specific directory for files matching extensions, plus subdirectories.
     * Enforces Root Lock (cannot go above rootPath).
     */
    fun browseDirectory(context: Context, currentPath: File, rootPath: File, extensions: List<String>): List<BrowserItem> {
        val items = mutableListOf<BrowserItem>()
        
        if (!currentPath.exists() || !currentPath.isDirectory) {
            return emptyList()
        }

        // 1. ".." (Up Directory) - REMOVED (Moved to Header UI)
        // if (currentPath.absolutePath != rootPath.absolutePath) {
        //      val parent = currentPath.parentFile
        //      if (parent != null && parent.absolutePath.startsWith(rootPath.absolutePath)) {
        //          items.add(BrowserItem(parent, true, "..", 0, ItemType.UP))
        //      }
        // }

        // 2. List Files & Dirs
        val rawList = currentPath.listFiles() ?: return items
        
        // Seprate Folders and Files
        val folders = rawList.filter { it.isDirectory && !it.name.startsWith(".") }.sortedBy { it.name.lowercase() }
        val files = rawList.filter { !it.isDirectory }.sortedByDescending { it.lastModified() }

        // Add Folders
        folders.forEach { dir ->
            items.add(BrowserItem(dir, true, dir.name, dir.lastModified(), ItemType.FOLDER))
        }

        // Add Matching Files
        files.forEach { file ->
            val ext = file.extension.lowercase()
            if (extensions.contains(ext) || extensions.any { file.name.endsWith(it, ignoreCase = true) }) {
                 // Determine type
                 val type = if (ext == "state" || file.name.contains(".state")) ItemType.STATE else ItemType.SAVE
                 
                 // Cosmetic Name (remove extension if needed, or keep full)
                 // User wants "clean", keep filename
                 items.add(BrowserItem(file, false, file.name, file.lastModified(), type))
            }
        }

        return items
    }

    fun getBrowserRoots(context: Context): Pair<File, File> {
        val configPath = UserPreferences.getDefaultConfigPath(context)
        val config = ConfigFile(configPath)
        
        // Resolve State Dir
        val stateDirRaw = config.getString("savestate_directory") ?: ""
        val stateDir = if (stateDirRaw == "default" || stateDirRaw.isEmpty()) {
             // Fallback
             File(context.applicationInfo.dataDir, "states") // Usually remapped manually in other places, check verify
             // Actually, usually it's /storage/emulated/0/retroplayarch/states if config is standard
             // But ConfigFile usually returns the *value*.
             // Safe default:
             File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/states")
        } else {
             File(stateDirRaw.replace("\"", ""))
        }

        // Resolve Save Dir
        val saveDirRaw = config.getString("savefile_directory") ?: ""
        val saveDir = if (saveDirRaw == "default" || saveDirRaw.isEmpty()) {
             File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/saves")
        } else {
             File(saveDirRaw.replace("\"", ""))
        }
        
        if (!stateDir.exists()) stateDir.mkdirs()
        if (!saveDir.exists()) saveDir.mkdirs()
        
        return Pair(stateDir, saveDir)
    }

    fun scanGameSaves(context: Context, gamePath: String, coreFileName: String): Pair<GameSaves, List<String>> {
        val debugLog = mutableListOf<String>()
        val TAG = "RetroSaveHelper"
        
        fun log(msg: String) {
            android.util.Log.d(TAG, msg)
            debugLog.add(msg)
        }

        // --- Helper: Resolve Dirs ---
        fun resolveScanDirs(rootStateDir: File): List<File> {
            val dirsToScan = mutableListOf<File>()
            val scannedPaths = mutableSetOf<String>()
            
            fun addDirToScan(dir: File) {
                if (!dir.exists() || !dir.isDirectory) return
                
                val pathKey = (try { dir.canonicalPath } catch (e: Exception) { dir.absolutePath }).lowercase()
                if (scannedPaths.contains(pathKey)) {
                    log("Skipping duplicate scan dir: ${dir.absolutePath} (Key: $pathKey)")
                    return
                }
                scannedPaths.add(pathKey)
                dirsToScan.add(dir)
            }

            // addDirToScan(rootStateDir) // REMOVED: Do not always check root. Move to fallback.
            
            // Resolve Core Subdirectory Candidates
            // -1. CORE FILES from .info (Best Match)
            // Use coreFileName to resolve coreKey
            
            // 0. VERIFIED MAPPING (New Priority 0)
            val coreFileNameOnly = File(coreFileName).name
            val verifiedDir = VerifiedCoreMapping.getVerifiedFolderName(context, coreFileNameOnly)
            if (verifiedDir != null) {
                log("Verified Mapping Match: '$verifiedDir'")
                val verifiedFile = File(rootStateDir, verifiedDir)
                if (verifiedFile.exists()) {
                    addDirToScan(verifiedFile)
                    // If we found a verified directory, we generally trust it.
                    // But if the User has legacy saves in other folders, we might want to continue scanning?
                    // The user said "1 seul state apparait and ignores the others".
                    // This suggests they might have saves in Verified AND in Legacy spots.
                    // So we should NOT return here. We should accumulate.
                }
            }
            // Clean filename to match keys (remove .so, _android, etc)
            val cleanName = File(coreFileName).name
                .removeSuffix(".so")
                .replace("_android", "")
                .replace("_libretro", "_libretro") // Ensure _libretro suffix is kept for the key if needed, or stripped?
            // The keys in CoreMapping.kt are like "snes9x_libretro". They HAVE _libretro.
            // But our `cleanName` logic above strips it? No wait, above logic was:
            // .replace("_libretro", "") -> This was for OLD logic.
            
            // Let's re-derive key for CoreMapping.
            // The keys in CoreMapping are exactly the base filename from .info (e.g. "snes9x_libretro")
            // The input `coreFileName` is likely something like "/data/app/.../snes9x_libretro_android.so"
            val coreKey = File(coreFileName).name
                .removeSuffix(".so")
                .replace("_android", "") 
                // Note: Keys in CoreMapping HAVE "_libretro". 
            
            val mappedName = StrictCoreMapping.MAP[coreKey]
            
            if (mappedName != null) {
                // Strict Match Found!
                // Resolution: Check if `mappedName` exists strictly. If not, check case-insensitive variant in rootStateDir.
                
                var targetDir = File(rootStateDir, mappedName)
                
                if (!targetDir.exists()) {
                     // Try Case-Insensitive Search in rootStateDir
                     val allSubDirs = rootStateDir.listFiles { f -> f.isDirectory }
                     if (allSubDirs != null) {
                         val bestMatch = allSubDirs.find { it.name.equals(mappedName, ignoreCase = true) }
                         if (bestMatch != null) {
                             targetDir = bestMatch
                             log("Strict CoreMapping Match (Case Variant): '${targetDir.name}' (Wanted: '$mappedName')")
                         }
                     }
                } else {
                    log("Strict CoreMapping Match (Exact): '${targetDir.name}'")
                }
                
                if (targetDir.exists()) {
                    addDirToScan(targetDir)
                    // return dirsToScan // REMOVED: Continue scanning to find legacy saves or other variants
                } else {
                    // Mapped directory doesn't exist yet. 
                    // Should we trigger creation? Or just fall back?
                    // For scanning, if it doesn't exist, we can't scan it.
                    log("Strict CoreMapping Match found ('$mappedName'), but directory does not exist.")
                    // Fallthrough to old logic? Or return empty?
                    // User said: "If not found, fall back to existing logic."
                }
            }

            // 1. Strict Core Name from .info (Best Match)
            // Resolve Core Subdirectory Candidates
            // 1. Strict Core Name from .info (Best Match)
            val coreDisplayName = CoreInfoHelper.getCoreDisplayName(context, coreFileName)
            
            // 2. ID from filename (e.g. "snes9x" from "snes9x_libretro_android.so")
            // Also strip variant suffixes like "_balanced", "_accuracy" to match folder names like "bsnes-mercury"
            val coreId = File(coreFileName).name
                .removeSuffix(".so")
                .replace("_libretro", "")
                .replace("_android", "")
                .replace("_balanced", "")
                .replace("_accuracy", "")
                .replace("_performance", "")
                .replace("_profile", "")
            
            // 3. Spaced ID (e.g. "Genesis Plus GX" from "genesis_plus_gx")
            val prettyId = coreId.replace("_", " ").trim()
                .split(" ").joinToString(" ") { it.capitalize() }

            val candidates = mutableSetOf<String>()
            if (coreDisplayName != null) candidates.add(coreDisplayName)
            candidates.add(coreId)
            candidates.add(prettyId)
            // Also try raw filename base just in case
            candidates.add(File(coreFileName).nameWithoutExtension)

            log("Resolution Candidates for $coreFileName: $candidates")
            
            // Helper for "Hyper-Fuzzy" Normalization (remove spaces, underscores, dashes)
            fun normalize(s: String): String = s.replace(Regex("[_\\- ]"), "").lowercase()
            
            var foundSubDir = false
            for (candidate in candidates) {
                if (candidate.isBlank()) continue
                
                val coreDir = File(rootStateDir, candidate)
                if (coreDir.exists() && coreDir.isDirectory) {
                    addDirToScan(coreDir)
                    log("Matched State Subdir (Strict): ${coreDir.absolutePath}")
                    foundSubDir = true
                }
            }
            
            if (!foundSubDir) {
                // FALLBACK: Fuzzy Directory Match (Case Insensitive + Normalized)
                log("Strict lookup failed. Attempting Normalized Scan in: ${rootStateDir.absolutePath}")
                
                val allSubDirs = rootStateDir.listFiles { file -> file.isDirectory }
                if (allSubDirs != null) {
                    log("Fuzzy Scan: Checking ${allSubDirs.size} subdirs against candidates: $candidates")
                    for (subDir in allSubDirs) {
                        val normDir = normalize(subDir.name)
                        
                        for (candidate in candidates) {
                            val normCand = normalize(candidate)
                            
                            // Check 1: Exact Normalized Match
                            // e.g. "Snes9x 2010" vs "Snes9x_2010" -> "snes9x2010" == "snes9x2010"
                            val exactMatch = normDir == normCand
                            
                            // Check 2: StartsWith (Prefix Match)
                            // e.g. "bsnes-mercury" (dir) vs "bsnes_mercury_balanced" (cand) -> "bsnesmercury" in "bsnesmercurybalanced"
                            // BUT CAREFUL: "snes" match "snes9x"? Maybe too loose?
                            // Let's enforce that if we match prefix, at least 8 chars match? 
                            // Or just accept it as better than nothing.
                            // Better logic: `candidate` starts with `dir` OR `dir` starts with `candidate`
                            val prefixMatch = (normDir.length > 3 && normCand.startsWith(normDir)) || 
                                              (normCand.length > 3 && normDir.startsWith(normCand))

                            if (exactMatch || prefixMatch) {
                                log("Fuzzy MATCH: '${subDir.name}' ~ '$candidate' (Norm: '$normDir' vs '$normCand')")
                                addDirToScan(subDir)
                                foundSubDir = true
                                // Continue scanning to be safe?
                            }
                        }
                    }
                } else {
                     log("Fuzzy Scan: rootStateDir.listFiles() returned NULL")
                }
            }

            // ALWAYS scan Root for legacy saves (files in root)
            // Even if we found a subdir, older saves might still be in the root.
            log("Scanning root directory for legacy saves.")
            addDirToScan(rootStateDir)
            
            return dirsToScan
        }

        // --- Prep Game Names ---
        // STRICT MATCHING: Extract the exact filename, preserving tags like (U), [!], etc.
        // If path contains '#', the real file is the one AFTER the hash.
        val searchNames = mutableListOf<String>()
        
        val effectivePath = if (gamePath.contains("#")) gamePath.substringAfterLast("#") else gamePath
        val strictName = File(effectivePath).nameWithoutExtension
        
        searchNames.add(strictName)
        log("Searching for STRICT Name: '$strictName' (derived from: $gamePath)")

        // --- 1. SCAN STATES ---
        val states = mutableListOf<SaveState>()
        val configPath = UserPreferences.getDefaultConfigPath(context)
        val config = ConfigFile(configPath)
        
        var stateDirStr = config.getString("savestate_directory")
        log("State Dir (Config): $stateDirStr")
        
        // --- FALLBACK: If config is missing or default, use standard RetroPlay path ---
        if (stateDirStr.isNullOrEmpty() || stateDirStr == "default") {
            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            stateDirStr = "$externalRoot/retroplayarch/states"
            log("State Dir (Fallback): $stateDirStr")
        }

        if (!stateDirStr.isNullOrEmpty()) {
            val rootStateDir = File(stateDirStr)
            if (rootStateDir.exists()) {
                log("Scanning STATES in: $stateDirStr")
                val stateDirs = resolveScanDirs(rootStateDir)
                
                for (dir in stateDirs) {
                    val files = dir.listFiles() ?: continue
                    for (file in files) {
                        if (file.isDirectory) continue
                        val name = file.name
                        
                        // Strict Match Logic
                        for (candidate in searchNames) {
                            if (name.startsWith(candidate, ignoreCase = true)) {
                                val suffix = name.substring(candidate.length)
                                var slotString: String? = null
                                
                                // Case-Insensitive Extension Check
                                if (suffix.equals(".state.auto", ignoreCase = true) || suffix.equals(".stateauto", ignoreCase = true)) {
                                    slotString = "Auto"
                                } else if (suffix.equals(".state", ignoreCase = true)) {
                                    slotString = "Slot 0"
                                } else if (suffix.matches(Regex("^\\.state\\d+$", RegexOption.IGNORE_CASE))) {
                                    val slotNum = suffix.drop(6) // ".state" is 6 chars
                                    slotString = "Slot $slotNum"
                                }
                                
                                if (slotString != null) {
                                    val pngFile = File(dir, "$name.png")
                                    val screenPath = if (pngFile.exists()) pngFile.absolutePath else null
                                    
                                    // Determine Label: If dir is rootStateDir, use "ROOT", else dir.name
                                    val label = if (dir == rootStateDir) "ROOT (Unsorted)" else dir.name
                                    
                                    states.add(SaveState(file, file.lastModified(), slotString, screenPath, label))
                                    log("Found State: $name ($slotString)")
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- 2. SCAN SAVES (SRAM) ---
        val saves = mutableListOf<SaveFile>()
        var saveDirStr = config.getString("savefile_directory")
        log("Save Dir (Config): $saveDirStr")
        
        // --- FALLBACK: If config is missing or default, use standard RetroPlay path ---
        if (saveDirStr.isNullOrEmpty() || saveDirStr == "default") {
            val externalRoot = android.os.Environment.getExternalStorageDirectory().absolutePath
            saveDirStr = "$externalRoot/retroplayarch/saves"
            log("Save Dir (Fallback): $saveDirStr")
        }

        if (!saveDirStr.isNullOrEmpty()) {
            val rootSaveDir = File(saveDirStr)
            if (rootSaveDir.exists()) {
                log("Scanning SAVES (SRAM) in: $saveDirStr")
                val saveDirs = resolveScanDirs(rootSaveDir)
                
                for (dir in saveDirs) {
                    val files = dir.listFiles() ?: continue
                    for (file in files) {
                        if (file.isDirectory) continue
                        val name = file.name
                        
                        for (candidate in searchNames) {
                             // Match .srm (mostly) - Strict & Case Insensitive
                             if (name.equals("$candidate.srm", ignoreCase = true) || 
                                 name.equals("$candidate.sav", ignoreCase = true)) {
                                 saves.add(SaveFile(file, file.lastModified()))
                                 log("Found Save: $name")
                                 break
                             }
                        }
                    }
                }
            }
        }

        // Deduplicate Logic (File Canonical)
        val uniqueStates = states.distinctBy { try { it.file.canonicalPath } catch (e: Exception) { it.file.absolutePath } }
        val uniqueSaves = saves.distinctBy { try { it.file.canonicalPath } catch (e: Exception) { it.file.absolutePath } }

        return Pair(
            GameSaves(
                uniqueStates.sortedWith(Comparator { s1, s2 ->
                    // Priority: Auto -> Slot 0 -> Slot 1...
                    fun getRank(s: SaveState): Int {
                        if (s.slotString == "Auto") return -1
                        if (s.slotString == "Slot 0") return 0
                        if (s.slotString.startsWith("Slot ")) {
                            return s.slotString.substring(5).toIntOrNull() ?: 999
                        }
                        return 999
                    }
                    getRank(s1).compareTo(getRank(s2))
                }), 
                uniqueSaves.sortedByDescending { it.date }
            ), 
            debugLog
        )
    }

    fun hasAnySaveState(context: Context, gamePath: String, coreFileName: String): Boolean {
        if (coreFileName.isEmpty()) return false
        val (saves, _) = scanGameSaves(context, gamePath, coreFileName)
        return saves.states.isNotEmpty() || saves.saves.isNotEmpty()
    }
}
