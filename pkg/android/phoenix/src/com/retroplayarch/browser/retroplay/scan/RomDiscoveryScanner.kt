package com.retroplayarch.browser.retroplay.scan

import android.content.Context
import android.os.Environment
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.db.GameEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.CRC32
import com.retroplayarch.browser.retroplay.db.ArcadeMappingManager
import com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils

/**
 * ROM Discovery Scanner
 * 
 * Scans directories for ROM files, identifies systems, calculates CRC32,
 * and inserts into database with DISCOVERED status.
 * 
 * Part of LPL Decoupling - Phase 43.1
 */
object RomDiscoveryScanner {
    
    private const val TAG = "RomDiscoveryScanner"
    
    private val discoveryLog = mutableListOf<String>()
    private var availableRdbs = setOf<String>()
    
    private val BIOS_NAMES = setOf(
        "neogeo", "pgm", "skns", "awbios", "naomi", "naomigd", "cpis", "qsound", 
        "dc_boot", "dc_flash", "hod2bios", "konami", "namco", "taitobio", "stvbios",
        "lynxboot"
    )
    
    data class DiscoveryResult(
        val discovered: Int,
        val skipped: List<String>,
        val errors: List<String>,
        val duration: Long
    )
    
    /**
     * Scan a directory for ROM files
     * 
     * @param rootPath Root directory to scan
     * @param systemFilter Optional system filter (null = all systems)
     * @param progressCallback Progress updates (current, total, currentFile)
     * @return Discovery result with statistics
     */
    suspend fun scanDirectory(
        context: Context,
        rootPath: String,
        systemFilter: String? = null,
        newRomsOnly: Boolean = false,
        progressCallback: (current: Int, total: Int, currentFile: String) -> Unit = { _, _, _ -> }
    ): DiscoveryResult = withContext(Dispatchers.IO) {
        
        val startTime = System.currentTimeMillis()
        val errors = mutableListOf<String>()
        var discovered = 0
        val skipped = mutableListOf<String>()
        
        discoveryLog.clear()
        discoveryLog.add("--- Discovery Scan Started: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())} ---")
        
        // Load available RDBs for dynamic matching
        availableRdbs = getAvailableRdbSystems(context)
        discoveryLog.add("Loaded ${availableRdbs.size} available RDB systems for matching.")
        discoveryLog.add("Mode: ${if (newRomsOnly) "NEW ROMS ONLY (metadata preserved)" else "FULL RESCAN"}")
        
        val gameDao = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context).gameDao()
        
        // PHOENIX: Pre-load existing IDENTIFIED paths for "New ROMs Only" mode
        // We only skip if the game is already in DB AND recognized.
        // This allows "repairing" unidentified games even in "New ROMs Only" mode.
        val identifiedPaths: Set<String> = if (newRomsOnly) {
            gameDao.getAllGamesList()
                .filter { it.localStatus == com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED.name }
                .map { it.path.replace("\\", "/") }
                .toHashSet()
                .also { android.util.Log.d(TAG, "New ROMs Only: loaded ${it.size} identified paths to skip.") }
        } else {
            emptySet()
        }
        
        // Ensure Managers are loaded
        ArcadeMappingManager.ensureLoaded(context)
        com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)
        com.retroplayarch.browser.retroplay.util.RegionTagManager.ensureLoaded(context)
        
        // Validate root path exists
        val rootDir = File(rootPath)
        android.util.Log.d(TAG, "Scanning directory: $rootPath")
        android.util.Log.d(TAG, "Directory exists: ${rootDir.exists()}, isDirectory: ${rootDir.isDirectory}")
        
        if (!rootDir.exists() || !rootDir.isDirectory) {
            errors.add("Directory does not exist or is not a directory: $rootPath")
            android.util.Log.e(TAG, "Invalid directory: $rootPath")
            return@withContext DiscoveryResult(
                discovered = 0,
                skipped = emptyList(),
                errors = errors,
                duration = System.currentTimeMillis() - startTime
            )
        }
        
        // 1. Collect ROM files
        val romFiles = collectRomFiles(rootPath, systemFilter)
        val totalFiles = romFiles.size
        
        android.util.Log.d(TAG, "Found $totalFiles ROM files to process")
        
        romFiles.forEachIndexed { index, file ->
            progressCallback(index + 1, totalFiles, file.name)
            
            try {
                // PHOENIX: "New ROMs Only" — skip ROM if already in DB and IDENTIFIED
                if (newRomsOnly) {
                    val normalizedPath = file.absolutePath.replace("\\", "/")
                    if (normalizedPath in identifiedPaths) {
                        skipped.add("[EXISTING/IDENTIFIED] ${file.name}")
                        return@forEachIndexed
                    }
                }

                // 2. Identify system
                val system = identifySystem(file)
                if (system == null) {
                    android.util.Log.d(TAG, "Skipped (no system): ${file.name}")
                    skipped.add(file.name)
                    return@forEachIndexed
                }
                
                // 3. Hashes (via PhoenixScannerUtils)
                val crc32 = PhoenixScannerUtils.calculateCrc32(file)
                val md5 = PhoenixScannerUtils.calculateMd5(file)
                
                // 4. Resolve Metadata (Specialized for Arcade + Gamelist)
                val isArcade = isArcadeSystem(system)
                val glMeta = com.retroplayarch.browser.retroplay.metadata.GamelistParser.findAndParseGamelist(context, file, system)
                
                var resolvedTitle = glMeta?.name?.takeIf { it.isNotEmpty() } 
                    ?: PhoenixScannerUtils.cleanFilename(file.nameWithoutExtension)
                var localStatus = if (glMeta != null) com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED else com.retroplayarch.browser.retroplay.scan.LocalStatus.DISCOVERED
                var remoteStatus = com.retroplayarch.browser.retroplay.scan.RemoteStatus.NONE

                // PHOENIX: BIOS & Runnable Filtering (Phase 135)
                // Skip if filename matches known BIOS or if gamelist metadata flags it
                val isBiosFilename = BIOS_NAMES.contains(file.nameWithoutExtension.lowercase())
                val isBiosMeta = glMeta?.isBios == true
                val isNotRunnable = glMeta?.isRunnable == false
                
                if (isBiosFilename || isBiosMeta || isNotRunnable) {
                    val reason = when {
                        isBiosFilename -> "Known BIOS filename"
                        isBiosMeta -> "Flagged as BIOS in Metadata"
                        isNotRunnable -> "Flagged as Not Runnable in Metadata"
                        else -> "BIOS/System file"
                    }
                    android.util.Log.d(TAG, "Skipped ($reason): ${file.name}")
                    discoveryLog.add("[SKIP/BIOS] ${file.name} ($reason)")
                    skipped.add(file.name)
                    return@forEachIndexed
                }
                
                var manufacturer = glMeta?.developer ?: ""
                var publisher = glMeta?.publisher ?: ""
                var year = glMeta?.releaseDate ?: ""
                var genre = glMeta?.genre ?: ""
                var orientation = ""
                var buttons = 0
                
                if (isArcade) {
                    val arcadeEntry = ArcadeMappingManager.getEntry(file.name)
                    if (arcadeEntry != null) {
                        resolvedTitle = glMeta?.name?.takeIf { it.isNotEmpty() } ?: arcadeEntry.name ?: resolvedTitle
                        localStatus = com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED
                        manufacturer = glMeta?.developer?.takeIf { it.isNotEmpty() } ?: arcadeEntry.manufacturer ?: ""
                        year = glMeta?.releaseDate?.takeIf { it.isNotEmpty() } ?: arcadeEntry.year ?: ""
                        orientation = arcadeEntry.orientation ?: ""
                        buttons = arcadeEntry.effectiveCount
                        android.util.Log.d(TAG, "Arcade Mapping/Gamelist found: ${file.name} -> $resolvedTitle ($manufacturer)")
                    }
                } else if (glMeta == null) {
                    // PHOENIX: Console Local Enrichment (OpenVGDB) during discovery
                    val localMeta = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByCrc(crc32)
                    if (localMeta != null) {
                        resolvedTitle = localMeta["name"] ?: resolvedTitle
                        manufacturer = localMeta["developer"] ?: localMeta["publisher"] ?: ""
                        publisher = localMeta["publisher"] ?: manufacturer
                        year = localMeta["releaseDate"]?.take(4) ?: ""
                        genre = localMeta["genre"] ?: ""
                        localStatus = com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED
                        android.util.Log.d(TAG, "OpenVGDB Enrichment for ${file.name} -> $resolvedTitle ($year)")
                    }
                }
                

                val regionsExtracted = com.retroplayarch.browser.retroplay.util.RegionTagManager.extractRegions(file.nameWithoutExtension)
                val thumbnailsDir = GameDataManager.getThumbnailsDirectory(context)
                
                // 5. Insert into DB (with Media Resolution)
                val rawPath = file.absolutePath.replace("\\", "/")
                // PHOENIX: Normalize path to be Scoped Storage compliant
                val normalizedPath = if (rawPath.startsWith("/storage/emulated/0/")) rawPath else rawPath 

                var entity = GameEntity(
                    path = rawPath,
                    name = resolvedTitle,
                    label = resolvedTitle, 
                    system = system,
                    playlistName = mapSystemToDbName(system).removeSuffix(".rdb"), 
                    corePath = "",
                    coreName = "",
                    crc = crc32,
                    md5 = md5,
                    dbName = mapSystemToDbName(system),
                    localStatus = localStatus.name,
                    remoteStatus = remoteStatus.name,
                    developer = manufacturer,
                    publisher = publisher,
                    genre = genre,
                    releaseyear = year.toIntOrNull() ?: 0,
                    arcadeButtons = buttons,
                    orientation = orientation,
                    regions = regionsExtracted,
                    discoveredAt = System.currentTimeMillis(),
                    enrichedAt = if (localStatus == com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED) System.currentTimeMillis() else 0,
                    systemCategory = if (isArcade) {
                        val isHack = file.name.contains("plus", true) || 
                                     file.name.contains("unity", true) || 
                                     file.name.contains("mix", true) ||
                                     file.name.contains("hbmame", true)
                        if (isHack) "ARCADE_HACKS"
                        else if (system.contains("MAME", ignoreCase = true)) "ARCADE_MAME" 
                        else "ARCADE_FBNEO"
                    } else "CONSOLE"
                )

                // RESOLVE LOCAL MEDIA (PHOENIX V16)
                entity = GameDataManager.resolveMediaPathsForEntity(entity, thumbnailsDir)

                // PHOENIX: Use safe insert based on scan mode
                if (newRomsOnly) {
                    gameDao.insertIfNotExists(entity)
                } else {
                    gameDao.insertOrReplace(entity)
                }
                val status = if (localStatus == com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED) "[OK/IDENTIFIED] ${file.name} -> $resolvedTitle ($system)" else "[OK] ${file.name} -> $system"
                android.util.Log.d(TAG, status)
                discoveryLog.add(status)
                discovered++
                
            } catch (e: Exception) {
                val error = "[ERR] ${file.name}: ${e.message}"
                android.util.Log.e(TAG, error, e)
                discoveryLog.add(error)
                errors.add("${file.name}: ${e.message}")
                skipped.add("${file.name}: catch ${e.message}")
            }
        }
        
        android.util.Log.d(TAG, "Scan complete: discovered=$discovered, skipped=${skipped.size}, errors=${errors.size}")
        
        val result = DiscoveryResult(
            discovered = discovered,
            skipped = skipped,
            errors = errors,
            duration = System.currentTimeMillis() - startTime
        )
        
        saveDiscoveryLog(result)
        
        // PHOENIX: Trigger UI Refresh so newly found games appear immediately
        GameDataManager.refreshUiData(context)
        
        // PHOENIX: Export DB state back to LPL files for RetroArch compatibility
        GameDataManager.syncAllPlaylistsToLpl(context)
        
        // PHOENIX: Update Web Server static indexing (Phase 8)
        com.retroplayarch.browser.retroplay.service.WebServerService.generateAll(context)
        
        return@withContext result
    }
    
    private fun getAvailableRdbSystems(context: Context): Set<String> {
        val systems = mutableSetOf<String>()
        
        // 1. Internal RDBs
        val internalDir = File(context.applicationInfo.dataDir, "database/rdb")
        if (internalDir.exists()) {
            internalDir.listFiles()?.filter { it.extension.lowercase() == "rdb" }?.forEach {
                systems.add(it.name.removeSuffix(".rdb"))
            }
        }
        
        // 2. External RDBs (RetroPlayArch standard path)
        val externalRoot = Environment.getExternalStorageDirectory().absolutePath
        val externalDir = File(externalRoot, "retroplayarch/database/rdb")
        if (externalDir.exists()) {
            externalDir.listFiles()?.filter { it.extension.lowercase() == "rdb" }?.forEach {
                systems.add(it.name.removeSuffix(".rdb"))
            }
        }
        
        return systems
    }

    private fun saveDiscoveryLog(result: DiscoveryResult) {
        try {
            val logDir = File(Environment.getExternalStorageDirectory(), "retroplayarch/logs")
            if (!logDir.exists()) logDir.mkdirs()
            val logFile = File(logDir, "last_scan.txt")
            
            val sb = StringBuilder()
            val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            sb.append("--- RetroPlay Discovery Log (${format.format(Date())}) ---\n\n")
            sb.append("Summary:\n")
            sb.append("- Duration: ${result.duration / 1000}s\n")
            sb.append("- Total Files Processed: ${result.discovered + result.skipped.size}\n")
            sb.append("- Total Games Discovered: ${result.discovered}\n")
            sb.append("- Errors: ${result.errors.size}\n")
            sb.append("- Skipped Files: ${result.skipped}\n\n")
            
            if (result.errors.isNotEmpty()) {
                sb.append("Errors:\n")
                result.errors.forEach { sb.append("! $it\n") }
                sb.append("\n")
            }

            sb.append("Detailed Discovery Output:\n")
            discoveryLog.forEach { sb.append(it).append("\n") }
            
            logFile.writeText(sb.toString())
            android.util.Log.i(TAG, "Discovery log saved to: ${logFile.absolutePath}")
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to save discovery log", e)
        }
    }
    
    private fun isArcadeSystem(system: String): Boolean {
        if (system.contains("OpenBOR", ignoreCase = true)) return false
        val arcadeKeywords = listOf("MAME", "FBNeo", "FB Alpha", "FBA", "Arcade", "Neo Geo", "CP System", "CPS", "PlaySystem", "Atomiswave", "Naomi", "Model 2", "Model 3")
        return arcadeKeywords.any { system.contains(it, ignoreCase = true) }
    }

    private val ARCADE_SYSTEMS = listOf(
        "MAME", "FBNeo - Arcade Games", "FB Alpha - Arcade Games", 
        "Capcom - CP System I", "Capcom - CP System II", "Capcom - CP System III",
        "SNK - Neo Geo"
    )

    /**
     * Collect all ROM files from directory tree
     */
    private fun collectRomFiles(
        rootPath: String,
        systemFilter: String?
    ): List<File> {
        val validExtensions = setOf(
            // Nintendo
            "nes", "fds", "unf", "unif",
            "smc", "sfc", "swc", "fig",
            "gb", "gbc",
            "gba",
            "n64", "z64", "v64",
            "nds",
            "rvz", "iso", "wua", // GC/Wii/WiiU
            "3ds", "cia", // 3DS
            // Sega
            "sms", "gg",
            "md", "gen", "smd", "bin",
            "32x",
            "cd", "cue", "iso", "chd",
            // Sony
            "cue", "chd", "iso", "pbp",
            // Atari
            "a26", "a52", "a78", "lnx", "jag",
            // NEC
            "pce", "sgx", "pbp",
            // SNK
            "ngp", "ngc",
            // Other
            "ws", "wsc",
            "zip", "7z",
            // Engines
            "pak",
            // Computer/Other
            "tap", "tzx", "d64", "prg", "t64", "adf", "vhd", "img", "lha", // Amiga/C64/Others
            "cdi", "gdi", // Dreamcast
            "cso", // PSP
            "vb", // Virtual Boy
            "m3u" // Playlists
        )
        
        return File(rootPath).walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in validExtensions }
            .filter { file ->
                val system = identifySystem(file)
                when (systemFilter) {
                    "ALL_CONSOLES" -> system != null && system !in ARCADE_SYSTEMS
                    "ALL_ARCADES" -> system != null && (system in ARCADE_SYSTEMS || system == "ARCADE_GENERIC")
                    "FBNeo - Arcade Games" -> system == "FBNeo - Arcade Games" || system == "ARCADE_GENERIC"
                    "MAME" -> system == "MAME" || system == "ARCADE_GENERIC"
                    null -> true
                    else -> system == systemFilter
                }
            }
            .toList()
    }
    
    /**
     * Identify system from file path and name
     * Delegated to PlaylistManager for unified logic (Phase 115)
     */
    private fun identifySystem(file: File): String? {
        val ext = ".${file.extension.lowercase()}"
        
        // 1. PRIMARY STRATEGY: Unified Folder/Path Identification
        val systemInfo = com.retroplayarch.browser.retroplay.PlaylistManager.identifySystemFromPath(file.absolutePath)
        if (systemInfo != null) {
            // PHOENIX: ULTRA-ROBUST TRUST (Same as PlaylistScanner)
            // If the folder matched a system, we TRUST it for any valid extension.
            return systemInfo.name
        }
        
        // 2. SECONDARY STRATEGY: Extension Catch-all (for files in generic folders)
        return when (ext.removePrefix(".")) {
            "nes", "fds" -> "Nintendo - Nintendo Entertainment System"
            "sfc", "smc" -> "Nintendo - Super Nintendo Entertainment System"
            "gb" -> "Nintendo - Game Boy"
            "gbc" -> "Nintendo - Game Boy Color"
            "gba" -> "Nintendo - Game Boy Advance"
            "n64", "z64", "v64" -> "Nintendo - Nintendo 64"
            "nds" -> "Nintendo - Nintendo DS"
            "md", "gen", "smd" -> "Sega - Mega Drive - Genesis"
            "sms" -> "Sega - Master System - Mark III"
            "gg" -> "Sega - Game Gear"
            "pce", "sgx" -> "NEC - PC Engine - TurboGrafx 16"
            "chd", "pbp", "cue" -> "Sony - PlayStation" // Generic PSX
            "3ds", "cia" -> "Nintendo - Nintendo 3DS"
            "iso", "rvz", "wua" -> {
                // Heuristic for GC/Wii/WiiU if folder identification failed
                if (file.absolutePath.contains("Wii", ignoreCase = true)) "Nintendo - Wii"
                else if (file.absolutePath.contains("GameCube", ignoreCase = true)) "Nintendo - GameCube"
                else null
            }
            "a26" -> "Atari - 2600"
            "a52" -> "Atari - 5200"
            "a78" -> "Atari - 7800"
            "lnx" -> "Atari - Lynx"
            "jag" -> "Atari - Jaguar"
            "ws", "wsc" -> "Bandai - WonderSwan Color"
            "tap", "tzx" -> "Sinclair - ZX Spectrum"
            "lha" -> "Commodore - Amiga"
            "cdi", "gdi" -> "Sega - Dreamcast"
            "cso" -> "Sony - PlayStation Portable"
            "vb" -> "Nintendo - Virtual Boy"
            "32x" -> "Sega - 32X"
            "zip", "7z" -> {
                // If folder didn't match, check Arcade Mapping
                val arcadeEntry = ArcadeMappingManager.getEntry(file.name)
                if (arcadeEntry != null) return "FBNeo - Arcade Games"
                null
            }
            else -> null
        }
    }
    // PHOENIX: MD5 and CRC32 methods removed. Now using PhoenixScannerUtils.
    
    /**
     * Map system name to RDB database filename
     */
    private fun mapSystemToDbName(system: String): String {
        return when (system) {
            "Nintendo - Nintendo Entertainment System" -> "Nintendo - Nintendo Entertainment System.rdb"
            "Nintendo - Super Nintendo Entertainment System" -> "Nintendo - Super Nintendo Entertainment System.rdb"
            "Nintendo - Game Boy" -> "Nintendo - Game Boy.rdb"
            "Nintendo - Game Boy Color" -> "Nintendo - Game Boy Color.rdb"
            "Nintendo - Game Boy Advance" -> "Nintendo - Game Boy Advance.rdb"
            "Nintendo - Nintendo 64" -> "Nintendo - Nintendo 64.rdb"
            "Nintendo - Nintendo DS" -> "Nintendo - Nintendo DS.rdb"
            "Sega - Mega Drive - Genesis" -> "Sega - Mega Drive - Genesis.rdb"
            "Sega - Master System - Mark III" -> "Sega - Master System - Mark III.rdb"
            "Sega - Game Gear" -> "Sega - Game Gear.rdb"
            "Sega - Mega-CD - Sega CD" -> "Sega - Mega-CD - Sega CD.rdb"
            "Sega - Saturn" -> "Sega - Saturn.rdb"
            "Sega - Dreamcast" -> "Sega - Dreamcast.rdb"
            "Sony - PlayStation" -> "Sony - PlayStation.rdb"
            "Sony - PlayStation Portable" -> "Sony - PlayStation Portable.rdb"
            "NEC - PC Engine - TurboGrafx 16" -> "NEC - PC Engine - TurboGrafx 16.rdb"
            "Atari - 2600" -> "Atari - 2600.rdb"
            "Atari - 5200" -> "Atari - 5200.rdb"
            "Atari - 7800" -> "Atari - 7800.rdb"
            "Atari - Lynx" -> "Atari - Lynx.rdb"
            "Atari - Jaguar" -> "Atari - Jaguar.rdb"
            "Bandai - WonderSwan" -> "Bandai - WonderSwan.rdb"
            "Bandai - WonderSwan Color" -> "Bandai - WonderSwan Color.rdb"
            "Sinclair - ZX Spectrum" -> "Sinclair - ZX Spectrum.rdb"
            "Nintendo - GameCube" -> "Nintendo - GameCube.rdb"
            "Nintendo - Wii" -> "Nintendo - Wii.rdb"
            "Nintendo - Nintendo 3DS" -> "Nintendo - Nintendo 3DS.rdb"
            "Nintendo - Virtual Boy" -> "Nintendo - Virtual Boy.rdb"
            "The 3DO Company - 3DO" -> "The 3DO Company - 3DO.rdb"
            "Commodore - 64" -> "Commodore - 64.rdb"
            "Commodore - Amiga" -> "Commodore - Amiga.rdb"
            "MAME" -> "MAME.rdb"
            "FBNeo - Arcade Games" -> "FBNeo - Arcade Games.rdb"
            else -> "$system.rdb"
        }
    }
}
