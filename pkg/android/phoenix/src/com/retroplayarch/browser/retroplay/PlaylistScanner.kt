package com.retroplayarch.browser.retroplay

import android.content.Context
import android.os.Environment
import android.util.Log
import com.retroplayarch.browser.retroplay.PlaylistManager.LplItem
import com.retroplayarch.browser.retroplay.PlaylistManager.LplPlaylist
import com.google.gson.GsonBuilder
import java.io.File

/**
 * Custom Playlist Scanner for RetroPlay.
 * Bypasses the strict RetroArch C scanner to find all files and clean names.
 */
object PlaylistScanner {

    private const val TAG = "PlaylistScanner"

    // Map of System Name -> Supported Extensions
    // Based on common Libretro extensions
    private val SYSTEM_EXTENSIONS = mapOf(
        "Sony - PlayStation" to listOf(".cue", ".bin", ".iso", ".pbp", ".chd", ".m3u"),
        "Sony - PlayStation Portable" to listOf(".iso", ".cso", ".pbp", ".elf", ".prx"),
        "Nintendo - Nintendo Entertainment System" to listOf(".nes", ".unf", ".unif", ".fds"),
        "Nintendo - Super Nintendo Entertainment System" to listOf(".sfc", ".smc", ".fig", ".swc"),
        "Nintendo - Nintendo 64" to listOf(".n64", ".v64", ".z64"),
        "Nintendo - Game Boy" to listOf(".gb"),
        "Nintendo - Game Boy Color" to listOf(".gbc"),
        "Nintendo - Game Boy Advance" to listOf(".gba"),
        "Nintendo - Nintendo DS" to listOf(".nds"),
        "Sega - Mega Drive - Genesis" to listOf(".md", ".smd", ".gen", ".bin", ".68k"),
        "Sega - Master System - Mark III" to listOf(".sms", ".sg"),
        "Sega - Game Gear" to listOf(".gg"),
        "Sega - Dreamcast" to listOf(".gdi", ".cdi", ".chd"),
        "Sega - Saturn" to listOf(".cue", ".bin", ".iso", ".chd"),
        "Atari - 2600" to listOf(".a26", ".bin"),
        "Atari - 7800" to listOf(".a78", ".bin"),
        "Atari - Lynx" to listOf(".lnx"),
        "NEC - PC Engine - TurboGrafx 16" to listOf(".pce", ".cue", ".chd"),
        "SNK - Neo Geo Pocket" to listOf(".ngp"),
        "SNK - Neo Geo Pocket Color" to listOf(".ngc"),
        "FBNeo - Arcade Games" to listOf(".zip", ".7z"),
        "MAME" to listOf(".zip", ".7z")
    )

    // Keywords to detect system from folder name if ambiguous
    private val FOLDER_KEYWORDS = mapOf(
        "psx" to "Sony - PlayStation",
        "ps1" to "Sony - PlayStation",
        "playstation" to "Sony - PlayStation",
        "psp" to "Sony - PlayStation Portable",
        "nes" to "Nintendo - Nintendo Entertainment System",
        "snes" to "Nintendo - Super Nintendo Entertainment System",
        "super nintendo" to "Nintendo - Super Nintendo Entertainment System",
        "n64" to "Nintendo - Nintendo 64",
        "gba" to "Nintendo - Game Boy Advance",
        "gbc" to "Nintendo - Game Boy Color",
        "gb" to "Nintendo - Game Boy",
        "nds" to "Nintendo - Nintendo DS",
        "megadrive" to "Sega - Mega Drive - Genesis",
        "genesis" to "Sega - Mega Drive - Genesis",
        "dreamcast" to "Sega - Dreamcast",
        "saturn" to "Sega - Saturn"
    )

    data class ScanResult(
        val addedGames: Int,
        val updatedPlaylists: Int,
        val errors: List<String>,
        val skippedFiles: List<String>
    )

    fun scanDirectory(context: Context, rootDir: File, updateCallback: (String) -> Unit): ScanResult {
        if (!rootDir.exists() || !rootDir.isDirectory) {
            return ScanResult(0, 0, listOf("Invalid directory: ${rootDir.absolutePath}"), emptyList())
        }

        val playlistsMap = mutableMapOf<String, MutableList<LplItem>>()
        val errors = mutableListOf<String>()
        val skippedFiles = mutableListOf<String>()
        var addedCount = 0

        updateCallback("Scanning ${rootDir.name}...")

        // 1. Recursive Walk
        rootDir.walk().forEach { file ->
            if (file.isFile) {
                val ext = ".${file.extension.lowercase()}"
                
                // Identify system for this file
                val systemResult = identifySystemExtended(file, ext)
                val systemName = systemResult.first
                
                if (systemName != null) {
                    // Create Item
                    val cleanName = cleanFilename(file.nameWithoutExtension)
                    
                    val item = LplItem(
                        path = file.absolutePath,
                        label = cleanName,
                        core_path = "DETECT", // "DETECT" lets RetroArch choose default core
                        core_name = "DETECT",
                        crc32 = "DETECT", // Skip CRC check
                        db_name = "$systemName.lpl"
                    )

                    if (!playlistsMap.containsKey(systemName)) {
                        playlistsMap[systemName] = mutableListOf()
                        updateCallback("Found system: $systemName")
                    }
                    playlistsMap[systemName]?.add(item)
                    addedCount++
                } else if (systemResult.second != null) {
                     // Captured skip reason
                     skippedFiles.add("${file.name}: ${systemResult.second}")
                }
            }
        }

        // 2. Write Playlists
        var savedCount = 0
        val gson = GsonBuilder().setPrettyPrinting().create()
        val playlistDir = File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists")
        if (!playlistDir.exists()) playlistDir.mkdirs()

        playlistsMap.forEach { (systemName, items) ->
            updateCallback("Saving $systemName (${items.size} games)...")
            
            val playlistFile = File(playlistDir, "$systemName.lpl")
            
            // Sort items alphabetically
            items.sortBy { it.label }

            val playlistObj = LplPlaylist(
                version = "1.5",
                default_core_path = "",
                default_core_name = "",
                label_display_mode = 0,
                right_thumbnail_mode = 0,
                left_thumbnail_mode = 0,
                sort_mode = 0,
                items = items
            )

            try {
                playlistFile.writeText(gson.toJson(playlistObj))
                savedCount++
            } catch (e: Exception) {
                errors.add("Failed to write $systemName: ${e.message}")
                Log.e(TAG, "Error writing playlist", e)
            }
        }

        return ScanResult(addedCount, savedCount, errors, skippedFiles)
    }

    private fun identifySystemExtended(file: File, ext: String): Pair<String?, String?> {
        // Strategy 1: Check Parent Directory Name for explicit system keywords
        val parent = file.parentFile?.name?.lowercase() ?: ""
        
        // Exact keyword match logic
        FOLDER_KEYWORDS.forEach { (keyword, system) ->
            if (parent.contains(keyword)) {
                // Verify extension is valid for this system
                if (SYSTEM_EXTENSIONS[system]?.contains(ext) == true) {
                    return Pair(system, null)
                } else {
                     // Found folder but extension mismatch? 
                     // Not necessarily a failure (could be a readme), but worth noting if curious
                }
            }
        }

        // Strategy 2: Unique extensions (if not determined by folder)
        var candidate: String? = null
        var matchCount = 0
        
        SYSTEM_EXTENSIONS.forEach { (system, exts) ->
            if (exts.contains(ext)) {
                candidate = system
                matchCount++
            }
        }

        // If unique match, take it
        if (matchCount == 1) return Pair(candidate, null)

        // If ambiguous (e.g. .iso), and folder didn't match
        if (matchCount > 1) {
             return Pair(null, "Ambiguous extension ($ext) outside known folder")
        }
        
        // If no match at all, ignore (likely random file type) or return null
        if (matchCount == 0) {
             // Only report text/irrelevant files if explicitly desired, otherwise too noisy. 
             // But user asked for skipped/failed log.
             // We'll filter out extremely common garbage if needed, but let's report "Unknown extension"
             // Exception: Don't report .png/.srm/.state (save files/images)
             if (listOf(".png", ".jpg", ".srm", ".state", ".sav", ".txt", ".nfo").contains(ext)) return Pair(null, null) 
             
             return Pair(null, "Unknown extension ($ext)")
        }

        return Pair(null, null) 
    }

    private fun cleanFilename(name: String): String {
        // Replace underscores
        var clean = name.replace("_", " ")
        
        // Strip common tags (En,Fr), (Rev 1), etc. same as ThumbnailDownloader
        clean = clean.replace("\\s*\\([^)]*,[^)]*\\)".toRegex(), "") // (En,Fr)
        clean = clean.replace("\\s*\\(Rev\\s*\\d*\\)".toRegex(RegexOption.IGNORE_CASE), "")
        clean = clean.replace("\\s*\\(Beta\\s*\\d*\\)".toRegex(RegexOption.IGNORE_CASE), "")
        clean = clean.replace("\\s*\\(Disc\\s*\\d*\\)".toRegex(RegexOption.IGNORE_CASE), "") // Disc usually signifies multi-disc game, usually we want to keep it or handle m3u. 
        // Note: RetroArch often keeps (Disc 1) in label. Let's keep it for now but the ThumbnailDownloader strips it for image search.
        // Actually, for the *Playlist Label*, cleaner is better for UI.
        
        return clean.trim()
    }
}
