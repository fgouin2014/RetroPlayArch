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
        "Sega - CD" to listOf(".cue", ".bin", ".chd", ".iso"),
        "Sega - Mega-CD - Sega CD" to listOf(".cue", ".bin", ".chd", ".iso"),
        "Sega - 32X" to listOf(".32x", ".bin") + COMPRESSED_EXTS,
        "Atari - 2600" to listOf(".a26", ".bin") + COMPRESSED_EXTS,
        "Atari - 5200" to listOf(".a52", ".bin") + COMPRESSED_EXTS,
        "Atari - 7800" to listOf(".a78", ".bin") + COMPRESSED_EXTS,
        "Atari - Lynx" to listOf(".lnx") + COMPRESSED_EXTS,
        "Atari - Jaguar" to listOf(".jag", ".j64") + COMPRESSED_EXTS,
        "Atari - 8-bit" to listOf(".atr", ".xfd", ".cas", ".bin"),
        "Atari - ST" to listOf(".st", ".stx", ".msa", ".dim"),
        "NEC - PC Engine - TurboGrafx 16" to listOf(".pce", ".cue", ".chd") + COMPRESSED_EXTS,
        "SNK - Neo Geo Pocket" to listOf(".ngp") + COMPRESSED_EXTS,
        "SNK - Neo Geo Pocket Color" to listOf(".ngc") + COMPRESSED_EXTS,
        "Commodore - 64" to listOf(".d64", ".t64", ".tap", ".prg", ".crt") + COMPRESSED_EXTS,
        "Commodore - Amiga" to listOf(".adf", ".uae", ".lha", ".ipf", ".dms"),
        "Commodore - VIC-20" to listOf(".prg", ".crt"),
        "Commodore - Plus-4" to listOf(".prg", ".d64"),
        "ZX Spectrum" to listOf(".tzx", ".tap", ".z80", ".szx") + COMPRESSED_EXTS,
        "Amstrad - CPC" to listOf(".dsk", ".cdt") + COMPRESSED_EXTS,
        "MSX" to listOf(".mx1", ".mx2", ".rom", ".dsk") + COMPRESSED_EXTS,
        "Magnavox - Odyssey2" to listOf(".bin") + COMPRESSED_EXTS,
        "Fairchild - Channel F" to listOf(".bin", ".chf") + COMPRESSED_EXTS,
        "FBNeo - Arcade Games" to COMPRESSED_EXTS,
        "MAME" to COMPRESSED_EXTS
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
        val updatedPlaylistNames: List<String>,
        val errors: List<String>,
        val skippedFiles: List<String>
    )

    suspend fun scanDirectory(
        context: Context, 
        rootDir: File, 
        target: GameDataManager.ScanTarget = GameDataManager.ScanTarget.ALL,
        updateCallback: (String) -> Unit
    ): ScanResult {
        if (!rootDir.exists() || !rootDir.isDirectory) {
            return ScanResult(0, 0, 0, emptyList(), listOf("Invalid directory: ${rootDir.absolutePath}"), emptyList())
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
                    playlist.items.forEach { it.path.let { p -> existingPaths.add(p) } }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to load existing playlist ${file.name}", e)
                }
            }
        }

        // Ensure Arcade Mapping is loaded for disambiguation
        com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.ensureLoaded(context)

        // 1. Recursive Walk with Target Filtering
        Log.d(TAG, "Starting recursive walk in: ${rootDir.absolutePath} (Target: $target)")
        var totalWalked = 0
        
        val logBuffer = mutableListOf<String>()
        logBuffer.add("Walk Details (Target: $target):")

        // Filter directories so we don't even enter irrelevant ones (Optimization & Safety)
        val walker = rootDir.walk().onEnter { dir ->
            if (target == GameDataManager.ScanTarget.ALL) return@onEnter true
            
            // If the folder explicitly identifies as the OPPOSITE target, skip it
            val info = PlaylistManager.identifySystemFromPath(dir.absolutePath)
            if (info != null) {
                if (target == GameDataManager.ScanTarget.CONSOLES && info.isArcade) {
                    // Log.d(TAG, "Skipping Arcade folder in Console scan: ${dir.name}")
                    return@onEnter false
                }
                if (target == GameDataManager.ScanTarget.ARCADES && !info.isArcade) {
                    // Log.d(TAG, "Skipping Console folder in Arcade scan: ${dir.name}")
                    return@onEnter false
                }
            }
            true // Enter ambiguous/neutral folders or matching folders
        }

        walker.forEach { file ->
            if (file.isFile) {
                totalWalked++
                val ext = ".${file.extension.lowercase()}"
                
                // Identify system for this file
                val systemResult = identifySystemExtended(file, ext)
                val systemName = systemResult.first
                
                // VERBOSE DEBUGGING FOR USER
                // Log.d(TAG, "File: ${file.name} | Sys: $systemName | SKIP: ${systemResult.second}")
                
                if (systemName != null) {
                    // FINAL CHECK: Does the identified system match our Target?
                    val isArcadeSystem = systemName.contains("MAME", ignoreCase = true) || 
                                         systemName.contains("FBNeo", ignoreCase = true) || 
                                         systemName.contains("Arcade", ignoreCase = true) ||
                                         systemName.contains("Capcom", ignoreCase = true)
                                         
                    val matchesTarget = when (target) {
                        GameDataManager.ScanTarget.ALL -> true
                        GameDataManager.ScanTarget.CONSOLES -> !isArcadeSystem
                        GameDataManager.ScanTarget.ARCADES -> isArcadeSystem
                    }

                    if (matchesTarget) {
                        logBuffer.add("  [OK] ${file.name} -> $systemName")
                        val cleanName = cleanFilename(file.nameWithoutExtension)
                        val crc32 = calculateCRC32(file)
                        val item = LplItem(
                            path = file.absolutePath,
                            label = cleanName,
                            core_path = "DETECT",
                            core_name = "DETECT",
                            crc = crc32,
                            db_name = "$systemName.rdb"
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
                    } else {
                        // Log.d(TAG, "Skipping $systemName file due to target mismatch")
                    }
                } else if (systemResult.second != null) {
                    logBuffer.add("  [SKIP] ${file.name} | Reason: ${systemResult.second}")
                    skippedFiles.add("${file.name}: ${systemResult.second}")
                } else {
                    // Quiet skip for junk
                    if (!JUNK_EXTENSIONS.contains(ext)) {
                        logBuffer.add("  [IGNORE] ${file.name} (Metadata/Junk)")
                    }
                }
            }
        }

        // 2. Write Playlists
        var savedCount = 0
        val savedPlaylists = mutableListOf<String>()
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
                savedPlaylists.add(systemName)
            } catch (e: Exception) {
                errors.add("Failed to write $systemName: ${e.message}")
                Log.e(TAG, "Error writing playlist", e)
            }
        }

        val result = ScanResult(foundCount, newCount, savedCount, savedPlaylists, errors, skippedFiles)
        saveScanLog(result, logBuffer, totalWalked)
        return result
    }

    private fun saveScanLog(result: ScanResult, walkDetails: List<String>, totalFiles: Int) {
        try {
            val logDir = File(Environment.getExternalStorageDirectory(), "retroplayarch/logs")
            if (!logDir.exists()) logDir.mkdirs()
            val logFile = File(logDir, "last_scan.txt")
            
            val sb = StringBuilder()
            val format = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
            sb.append("--- RetroPlay Scan Log (${format.format(java.util.Date())}) ---\n\n")
            sb.append("Summary:\n")
            sb.append("- Total Files Processed: $totalFiles\n")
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

            sb.append("Detailed Walk Output:\n")
            walkDetails.forEach { sb.append(it).append("\n") }
            sb.append("\n")
            
            if (result.skippedFiles.isNotEmpty()) {
                sb.append("Summary of Skips:\n")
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
        if (ext == "." || ext == "") return Pair(null, null) 
        
        // 1. EXCEPTION: Ignore BIOS files
        if (BIOS_NAMES.contains(nameLower)) return Pair(null, null)

        // 2. PRIMARY STRATEGY: Folder Nomenclature (Nomenclature is Law)
        val systemInfo = PlaylistManager.identifySystemFromPath(file.absolutePath)
        if (systemInfo != null) {
            // PHOENIX: ULTRA-ROBUST TRUST
            // If the folder matched a system, we TRUST it for any valid rom extension or compressed file.
            val allowedExts = SYSTEM_EXTENSIONS[systemInfo.name]
            
            // If it's a known extension for this system, or a ZIP/7Z, or it's a known Arcade folder
            if ((allowedExts != null && allowedExts.contains(ext)) || (ext == ".zip" || ext == ".7z")) {
                return Pair(systemInfo.name, null)
            }
        }

        // 3. SECONDARY STRATEGY: Extension Matching (If folder is generic/unknown)
        var candidate: String? = null
        var matchCount = 0
        SYSTEM_EXTENSIONS.forEach { (system, exts) ->
            if (exts.contains(ext)) {
                candidate = system
                matchCount++
            }
        }

        if (matchCount == 1) return Pair(candidate, null)

        // 4. RESOLVE AMBIGUITY (More than 1 system uses this extension)
        if (matchCount > 1 || ext == ".zip" || ext == ".7z") {
            // Arcade lookup first for compressed files
            if (ext == ".zip" || ext == ".7z") {
                val arcadeEntry = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(file.nameWithoutExtension)
                if (arcadeEntry != null) {
                    return Pair("FBNeo - Arcade Games", null)
                }
                
                // Heuristic: short name, no spaces = likely Arcade
                val isShortNative = !file.nameWithoutExtension.contains(" ") && 
                                   !file.nameWithoutExtension.contains("(") && 
                                   file.nameWithoutExtension.length <= 8
                
                if (isShortNative) return Pair("FBNeo - Arcade Games", null)
            }

            if (ext == ".bin") return Pair(null, "Ambiguous .bin without known parent folder")
            return Pair(null, "Ambiguous extension ($ext) without system folder context [Matches: $matchCount]")
        }
        
        if (matchCount == 0 && !JUNK_EXTENSIONS.contains(ext)) {
            return Pair(null, "Unknown extension ($ext)")
        }

        return Pair(null, null) 
    }

    fun cleanForSearch(name: String): String {
        // Aggressive stripper: Remove EVERYTHING in () or []
        // And specific common garbage tags
        var clean = name.replace(Regex("[\\(\\[].*?[\\)\\]]"), "")
        
        // Remove common extensions if present
        val extensions = listOf(".nes", ".sfc", ".smc", ".gb", ".gbc", ".gba", ".nds", ".n64", ".iso", ".bin", ".cue", ".zip", ".7z", ".chd", ".pbp")
        extensions.forEach { ext ->
            if (clean.lowercase().endsWith(ext)) {
                clean = clean.substring(0, clean.length - ext.length)
            }
        }

        clean = clean.replace("_", " ")
        clean = clean.replace("&", "and")
        clean = clean.replace("\\s+".toRegex(), " ")
        return clean.trim()
    }

    fun cleanFilename(name: String): String {
        var clean = name
        
        // 1. Strip common file extensions if they leaked into the label
        val extensions = listOf(".nes", ".sfc", ".smc", ".gb", ".gbc", ".gba", ".nds", ".n64", ".iso", ".bin", ".cue", ".zip", ".7z", ".chd", ".pbp")
        extensions.forEach { ext ->
            if (clean.lowercase().endsWith(ext)) {
                clean = clean.substring(0, clean.length - ext.length)
            }
        }

        // 2. Comprehensive Tag Stripping (Regions, Versions, Dumps)
        // This regex targets content inside () or [] that contains known keywords
        val regionKeywords = "USA|Japan|Europe|World|Asia|Korea|France|Germany|Italy|Spain|UK|Australia|Brazil|Canada|Netherlands|Sweden"
        val versionKeywords = "Rev|Beta|Demo|Alt|Hack|Proto|Sample|Dump|v[0-9]|Disc|Side|Bonus"
        val allKeywords = "$regionKeywords|$versionKeywords"
        
        // Greedy match for parentheses/brackets containing ANY of these keywords (case insensitive)
        val tagRegex = Regex("[\\(\\[][^\\)\\]]*(?:$allKeywords)[^\\)\\]]*[\\)\\]]", RegexOption.IGNORE_CASE)
        
        clean = clean.replace(tagRegex, "")
        
        // 3. Cleanup specific characters and whitespace
        clean = clean.replace("_", " ")
        clean = clean.replace("\\s+".toRegex(), " ") // Normalize spaces
        clean = clean.trim()
        
        return clean.ifEmpty { name }
    }

    private fun calculateCRC32(file: File): String {
        val ext = file.extension.lowercase()
        
        // 1. Optimized ZIP Handling: Read CRC from Central Directory (Instant)
        if (ext == "zip") {
            try {
                java.util.zip.ZipFile(file).use { zip ->
                    val entries = zip.entries().toList()
                    // Heuristic: The largest file inside is likely the ROM.
                    val bestEntry = entries
                        .filter { !it.isDirectory }
                        .maxByOrNull { it.size }
                    
                    if (bestEntry != null) {
                        // ZipEntry.crc returns a Long checksum
                        return "%08X".format(bestEntry.crc)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to read hash from ZIP: ${file.name}", e)
                // Fallthrough to full file read if ZIP structure read fails
            }
        }
        
        // 2. Standard File CRC (Full Read)
        return try {
            val crc = java.util.zip.CRC32()
            val buffer = ByteArray(8192)
            file.inputStream().use { input ->
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    crc.update(buffer, 0, bytesRead)
                }
            }
            "%08X".format(crc.value)
        } catch (e: Exception) {
            "DETECT"
        }
    }
}
