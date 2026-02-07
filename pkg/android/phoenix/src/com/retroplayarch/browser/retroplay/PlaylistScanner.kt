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
    private val COMPRESSED_EXTS = listOf(".zip", ".7z")
    
    private val SYSTEM_EXTENSIONS = mapOf(
        "Sony - PlayStation" to listOf(".cue", ".bin", ".iso", ".pbp", ".chd", ".m3u"),
        "Sony - PlayStation Portable" to listOf(".iso", ".cso", ".pbp", ".elf", ".prx"),
        "Nintendo - Nintendo Entertainment System" to listOf(".nes", ".unf", ".unif", ".fds") + COMPRESSED_EXTS,
        "Nintendo - Super Nintendo Entertainment System" to listOf(".sfc", ".smc", ".fig", ".swc") + COMPRESSED_EXTS,
        "Nintendo - Nintendo 64" to listOf(".n64", ".v64", ".z64") + COMPRESSED_EXTS,
        "Nintendo - Game Boy" to listOf(".gb") + COMPRESSED_EXTS,
        "Nintendo - Game Boy Color" to listOf(".gbc") + COMPRESSED_EXTS,
        "Nintendo - Game Boy Advance" to listOf(".gba") + COMPRESSED_EXTS,
        "Nintendo - Nintendo DS" to listOf(".nds") + COMPRESSED_EXTS,
        "Sega - Mega Drive - Genesis" to listOf(".md", ".smd", ".gen", ".bin", ".68k") + COMPRESSED_EXTS,
        "Sega - Master System - Mark III" to listOf(".sms", ".sg") + COMPRESSED_EXTS,
        "Sega - Game Gear" to listOf(".gg") + COMPRESSED_EXTS,
        "Sega - Dreamcast" to listOf(".gdi", ".cdi", ".chd"),
        "Sega - Saturn" to listOf(".cue", ".bin", ".iso", ".chd"),
        "Atari - 2600" to listOf(".a26", ".bin") + COMPRESSED_EXTS,
        "Atari - 7800" to listOf(".a78", ".bin") + COMPRESSED_EXTS,
        "Atari - Lynx" to listOf(".lnx") + COMPRESSED_EXTS,
        "NEC - PC Engine - TurboGrafx 16" to listOf(".pce", ".cue", ".chd") + COMPRESSED_EXTS,
        "SNK - Neo Geo Pocket" to listOf(".ngp") + COMPRESSED_EXTS,
        "SNK - Neo Geo Pocket Color" to listOf(".ngc") + COMPRESSED_EXTS,
        "Commodore - 64" to listOf(".d64", ".t64", ".tap", ".prg", ".crt") + COMPRESSED_EXTS,
        "ZX Spectrum" to listOf(".tzx", ".tap", ".z80", ".szx") + COMPRESSED_EXTS,
        "Amstrad - CPC" to listOf(".dsk", ".cdt") + COMPRESSED_EXTS,
        "MSX" to listOf(".mx1", ".mx2", ".rom", ".dsk") + COMPRESSED_EXTS,
        "FBNeo - Arcade Games" to COMPRESSED_EXTS,
        "MAME" to COMPRESSED_EXTS
    )

    // Keywords to detect system from folder name if ambiguous
    private val FOLDER_KEYWORDS = mapOf(
        "psx" to "Sony - PlayStation",
        "ps1" to "Sony - PlayStation",
        "playstation" to "Sony - PlayStation",
        "psp" to "Sony - PlayStation Portable",
        "nes" to "Nintendo - Nintendo Entertainment System",
        " famicom" to "Nintendo - Nintendo Entertainment System",
        " fc" to "Nintendo - Nintendo Entertainment System",
        "snes" to "Nintendo - Super Nintendo Entertainment System",
        "super nintendo" to "Nintendo - Super Nintendo Entertainment System",
        " sfc" to "Nintendo - Super Nintendo Entertainment System",
        "n64" to "Nintendo - Nintendo 64",
        "gba" to "Nintendo - Game Boy Advance",
        "gbc" to "Nintendo - Game Boy Color",
        "gb" to "Nintendo - Game Boy",
        "nds" to "Nintendo - Nintendo DS",
        "megadrive" to "Sega - Mega Drive - Genesis",
        "genesis" to "Sega - Mega Drive - Genesis",
        " md" to "Sega - Mega Drive - Genesis",
        "dreamcast" to "Sega - Dreamcast",
        "dc" to "Sega - Dreamcast",
        "saturn" to "Sega - Saturn",
        "sms" to "Sega - Master System - Mark III",
        "gg" to "Sega - Game Gear",
        "pce" to "NEC - PC Engine - TurboGrafx 16",
        "turbografx" to "NEC - PC Engine - TurboGrafx 16",
        "tg16" to "NEC - PC Engine - TurboGrafx 16",
        "fbneo" to "FBNeo - Arcade Games",
        "fba" to "FBNeo - Arcade Games",
        "cps" to "FBNeo - Arcade Games",
        "neogeo" to "FBNeo - Arcade Games",
        "arcade" to "FBNeo - Arcade Games",
        "mame" to "MAME",
        "hbmame" to "MAME",
        "c64" to "Commodore - 64",
        "spectrum" to "ZX Spectrum",
        "amstrad" to "Amstrad - CPC",
        "msx" to "MSX",
        "data east" to "FBNeo - Arcade Games",
        "konami" to "FBNeo - Arcade Games",
        "taito" to "FBNeo - Arcade Games",
        "namco" to "FBNeo - Arcade Games",
        "midway" to "FBNeo - Arcade Games",
        "technos" to "FBNeo - Arcade Games",
        "iremu" to "FBNeo - Arcade Games",
        "irem" to "FBNeo - Arcade Games",
        "capcom" to "FBNeo - Arcade Games",
        "snk" to "FBNeo - Arcade Games"
    )

    private val JUNK_EXTENSIONS = listOf(
        ".json", ".xml", ".hi", ".nv", ".cfg", ".bak", ".mp4", ".db", ".fs", ".dat", 
        ".ini", ".info", ".txt", ".nfo", ".html", ".png", ".jpg", ".jpeg", ".srm", 
        ".state", ".sav", ".lha", ".pak", ".bin.bak", ".zip.bak", ".cfg.bak"
    )

    private val BIOS_NAMES = listOf(
        "neogeo", "pgm", "skns", "awbios", "naomi", "naomigd", "cpis", "qsound", 
        "dc_boot", "dc_flash", "hod2bios"
    )

    data class ScanResult(
        val totalGames: Int,
        val newGames: Int,
        val updatedPlaylists: Int,
        val errors: List<String>,
        val skippedFiles: List<String>
    )

    suspend fun scanDirectory(context: Context, rootDir: File, updateCallback: (String) -> Unit): ScanResult {
        if (!rootDir.exists() || !rootDir.isDirectory) {
            return ScanResult(0, 0, 0, listOf("Invalid directory: ${rootDir.absolutePath}"), emptyList())
        }

        val playlistsMap = mutableMapOf<String, MutableList<LplItem>>()
        val errors = mutableListOf<String>()
        val skippedFiles = mutableListOf<String>()
        var foundCount = 0
        var newCount = 0

        // 0. Load existing playlists to detect NEW games
        val playlistDir = File(Environment.getExternalStorageDirectory(), "retroplayarch/playlists")
        if (!playlistDir.exists()) playlistDir.mkdirs()
        
        val existingPaths = mutableSetOf<String>()
        val gson = GsonBuilder().create()
        
        playlistDir.listFiles()?.forEach { file ->
            if (file.extension == "lpl") {
                try {
                    val playlist = gson.fromJson(file.readText(), LplPlaylist::class.java)
                    playlist.items?.forEach { it.path?.let { p -> existingPaths.add(p) } }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to load existing playlist ${file.name}", e)
                }
            }
        }

        // Ensure Arcade Mapping is loaded for disambiguation
        com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.ensureLoaded(context)

        // 1. Recursive Walk
        rootDir.walk().forEach { file ->
            if (file.isFile) {
                val ext = ".${file.extension.lowercase()}"
                
                // Identify system for this file
                val systemResult = identifySystemExtended(file, ext)
                val systemName = systemResult.first
                
                if (systemName != null) {
                    val cleanName = cleanFilename(file.nameWithoutExtension)
                    val item = LplItem(
                        path = file.absolutePath,
                        label = cleanName,
                        core_path = "DETECT",
                        core_name = "DETECT",
                        crc32 = "DETECT",
                        db_name = "$systemName.lpl"
                    )

                    if (!playlistsMap.containsKey(systemName)) {
                        playlistsMap[systemName] = mutableListOf()
                        updateCallback("Found system: $systemName")
                    }
                    playlistsMap[systemName]?.add(item)
                    foundCount++
                    
                    if (!existingPaths.contains(file.absolutePath)) {
                        newCount++
                    }
                } else if (systemResult.second != null) {
                    skippedFiles.add("${file.name}: ${systemResult.second}")
                }
            }
        }

        // 2. Write Playlists
        var savedCount = 0
        val gsonPretty = GsonBuilder().setPrettyPrinting().create()

        playlistsMap.forEach { (systemName, items) ->
            updateCallback("Saving $systemName (${items.size} games)...")
            val playlistFile = File(playlistDir, "$systemName.lpl")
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
                playlistFile.writeText(gsonPretty.toJson(playlistObj))
                savedCount++
            } catch (e: Exception) {
                errors.add("Failed to write $systemName: ${e.message}")
                Log.e(TAG, "Error writing playlist", e)
            }
        }

        val result = ScanResult(foundCount, newCount, savedCount, errors, skippedFiles)
        saveScanLog(result)
        return result
    }

    private fun saveScanLog(result: ScanResult) {
        try {
            val logDir = File(Environment.getExternalStorageDirectory(), "retroplayarch/logs")
            if (!logDir.exists()) logDir.mkdirs()
            val logFile = File(logDir, "last_scan.txt")
            
            val sb = StringBuilder()
            val format = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
            sb.append("--- RetroPlay Scan Log (${format.format(java.util.Date())}) ---\n\n")
            sb.append("Summary:\n")
            sb.append("- Total Games Identified: ${result.totalGames}\n")
            sb.append("- New Games Added: ${result.newGames}\n")
            sb.append("- Playlists Updated: ${result.updatedPlaylists}\n")
            sb.append("- Errors: ${result.errors.size}\n")
            sb.append("- Skipped Files: ${result.skippedFiles.size}\n\n")
            
            if (result.errors.isNotEmpty()) {
                sb.append("Errors:\n")
                result.errors.forEach { sb.append("! $it\n") }
                sb.append("\n")
            }
            
            if (result.skippedFiles.isNotEmpty()) {
                sb.append("History / Skipped / Ambiguous:\n")
                result.skippedFiles.forEach { sb.append("? $it\n") }
                sb.append("\n")
            }
            
            logFile.writeText(sb.toString())
            Log.i(TAG, "Scan log saved to: ${logFile.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save scan log", e)
        }
    }

    private fun identifySystemExtended(file: File, ext: String): Pair<String?, String?> {
        val nameLower = file.nameWithoutExtension.lowercase()

        // 0. EXCEPTION: Ignore Junk/Metadata files immediately
        if (JUNK_EXTENSIONS.contains(ext)) return Pair(null, null)
        if (ext == "." || ext == "") return Pair(null, null) // No extension or trailing dot
        
        // 1. EXCEPTION: Ignore BIOS files immediately
        if (BIOS_NAMES.contains(nameLower)) return Pair(null, null)

        // 1.5 NEW PRIORITY: If file is inside the standardized FBNeo folder, force Arcade system
        // This ensures nested publisher folders (Sega, Capcom) don't get misidentified as consoles.
        val pathLower = file.absolutePath.lowercase().replace("\\", "/")
        if (pathLower.contains("fbneo - arcade games")) {
            return Pair("FBNeo - Arcade Games", null)
        }

        // 2. STRATEGY: Check Parent Directory Name for explicit system keywords
        val parent = file.parentFile?.name?.lowercase() ?: ""
        FOLDER_KEYWORDS.forEach { (keyword, system) ->
            if (parent.contains(keyword)) {
                if (SYSTEM_EXTENSIONS[system]?.contains(ext) == true) {
                    return Pair(system, null)
                }
            }
        }

        // 3. STRATEGY: Count matches
        var candidate: String? = null
        var matchCount = 0
        SYSTEM_EXTENSIONS.forEach { (system, exts) ->
            if (exts.contains(ext)) {
                candidate = system
                matchCount++
            }
        }

        if (matchCount == 1) return Pair(candidate, null)

        // 4. STRATEGY: Resolve Ambiguity (matchCount > 1)
        if (matchCount > 1) {
            // Check if it's a known Arcade ROM (Definitive)
            if (ext == ".zip" || ext == ".7z") {
                val isArcade = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(file.nameWithoutExtension) != null
                if (isArcade) return Pair("FBNeo - Arcade Games", null)
                
                // HEURISTIC for unknown Arcade ROMs: short name, no spaces, no parens
                val isShortNative = !file.nameWithoutExtension.contains(" ") && 
                                   !file.nameWithoutExtension.contains("(") && 
                                   file.nameWithoutExtension.length <= 8
                
                if (isShortNative) return Pair("FBNeo - Arcade Games", null)
            }

            // Heuristic for Console ZIPs
            val isProbablyConsole = file.nameWithoutExtension.contains(" ") || 
                                   file.nameWithoutExtension.contains("(") || 
                                   file.nameWithoutExtension.length > 12
            
            if (isProbablyConsole) {
                val consoleCandidate = SYSTEM_EXTENSIONS.entries.find { (sys, exts) ->
                    exts.contains(ext) && !sys.lowercase().contains("arcade") && !sys.lowercase().contains("mame")
                }?.key
                if (consoleCandidate != null) return Pair(consoleCandidate, null)
            }

            // Loose .bin (matchCount > 1 because many systems use .bin) - usually part of .cue/BIOS
            if (ext == ".bin") return Pair(null, null)
            
            return Pair(null, "Ambiguous extension ($ext) outside known folder")
        }
        
        if (matchCount == 0) {
            return Pair(null, "Unknown extension ($ext)")
        }

        return Pair(null, null) 
    }

    private fun cleanFilename(name: String): String {
        var clean = name.replace("_", " ")
        clean = clean.replace("\\s*\\([^)]*,[^)]*\\)".toRegex(), "")
        clean = clean.replace("\\s*\\(Rev\\s*\\d*\\)".toRegex(RegexOption.IGNORE_CASE), "")
        clean = clean.replace("\\s*\\(Beta\\s*\\d*\\)".toRegex(RegexOption.IGNORE_CASE), "")
        clean = clean.replace("\\s*\\(Disc\\s*\\d*\\)".toRegex(RegexOption.IGNORE_CASE), "")
        return clean.trim()
    }
}
