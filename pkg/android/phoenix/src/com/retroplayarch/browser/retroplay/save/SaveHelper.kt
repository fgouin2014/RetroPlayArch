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
        val screenshotPath: String? = null
    )

    data class SaveFile(
        val file: File,
        val date: Long
    )

    data class GameSaves(
        val states: List<SaveState>,
        val saves: List<SaveFile>
    )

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

            addDirToScan(rootStateDir) // Always check root

            // Resolve Core Subdirectory
            val coreDisplayName = CoreInfoHelper.getCoreDisplayName(context, coreFileName)
            log("Resolution: $coreFileName -> $coreDisplayName")
            
            if (coreDisplayName != null) {
                val coreDir = File(rootStateDir, coreDisplayName)
                if (coreDir.exists() && coreDir.isDirectory) {
                    addDirToScan(coreDir)
                } else {
                     log("Core Dir (via Info) not found: ${coreDir.absolutePath}")
                }
            } else {
                log("Core Info Resolution Failed for: $coreFileName")
            }
            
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
        
        val stateDirStr = config.getString("savestate_directory")
        log("State Dir (Config): $stateDirStr")
        
        if (!stateDirStr.isNullOrEmpty() && stateDirStr != "default") {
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
                                if (suffix.equals(".state", ignoreCase = true)) {
                                    slotString = "Auto"
                                } else if (suffix.matches(Regex("^\\.state\\d+$", RegexOption.IGNORE_CASE))) {
                                    val slotNum = suffix.drop(6) // ".state" is 6 chars
                                    slotString = "Slot $slotNum"
                                }
                                
                                if (slotString != null) {
                                    val pngFile = File(dir, "$name.png")
                                    val screenPath = if (pngFile.exists()) pngFile.absolutePath else null
                                    states.add(SaveState(file, file.lastModified(), slotString, screenPath))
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
        val saveDirStr = config.getString("savefile_directory")
        log("Save Dir (Config): $saveDirStr")
        
        if (!saveDirStr.isNullOrEmpty() && saveDirStr != "default") {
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
                uniqueStates.sortedByDescending { it.date }, 
                uniqueSaves.sortedByDescending { it.date }
            ), 
            debugLog
        )
    }
}
