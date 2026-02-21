package com.retroplayarch.browser.retroplay.scan

import android.content.Context
import android.os.Environment
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.db.GameEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.CRC32
import java.util.zip.ZipFile
import com.retroplayarch.browser.retroplay.db.ArcadeMappingManager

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
    
    data class DiscoveryResult(
        val discovered: Int,
        val skipped: Int,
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
        progressCallback: (current: Int, total: Int, currentFile: String) -> Unit = { _, _, _ -> }
    ): DiscoveryResult = withContext(Dispatchers.IO) {
        
        val startTime = System.currentTimeMillis()
        val errors = mutableListOf<String>()
        var discovered = 0
        var skipped = 0
        
        discoveryLog.clear()
        discoveryLog.add("--- Discovery Scan Started: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())} ---")
        
        // Load available RDBs for dynamic matching
        availableRdbs = getAvailableRdbSystems(context)
        discoveryLog.add("Loaded ${availableRdbs.size} available RDB systems for matching.")
        
        // Ensure Arcade Mapping is loaded
        ArcadeMappingManager.ensureLoaded(context)
        
        val gameDao = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context).gameDao()
        
        // Validate root path exists
        val rootDir = File(rootPath)
        android.util.Log.d(TAG, "Scanning directory: $rootPath")
        android.util.Log.d(TAG, "Directory exists: ${rootDir.exists()}, isDirectory: ${rootDir.isDirectory}")
        
        if (!rootDir.exists() || !rootDir.isDirectory) {
            errors.add("Directory does not exist or is not a directory: $rootPath")
            android.util.Log.e(TAG, "Invalid directory: $rootPath")
            return@withContext DiscoveryResult(
                discovered = 0,
                skipped = 0,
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
                // 2. Identify system
                val system = identifySystem(file)
                if (system == null) {
                    android.util.Log.d(TAG, "Skipped (no system): ${file.name}")
                    skipped++
                    return@forEachIndexed
                }
                
                // 3. Calculate CRC32
                val crc32 = calculateCrc32(file)
                
                // 4. Resolve Metadata (Specialized for Arcade)
                val isArcade = isArcadeSystem(system)
                var resolvedTitle = com.retroplayarch.browser.retroplay.PlaylistScanner.cleanFilename(file.nameWithoutExtension)
                var scanStatus = ScanStatus.DISCOVERED.name
                
                var manufacturer = ""
                var year = ""
                var orientation = ""
                var buttons = 0
                
                if (isArcade) {
                    val arcadeEntry = ArcadeMappingManager.getEntry(file.name)
                    if (arcadeEntry != null) {
                        resolvedTitle = arcadeEntry.name ?: resolvedTitle
                        scanStatus = "ENRICHED"
                        manufacturer = arcadeEntry.manufacturer ?: ""
                        year = arcadeEntry.year ?: ""
                        orientation = arcadeEntry.orientation ?: ""
                        buttons = arcadeEntry.effectiveCount
                        android.util.Log.d(TAG, "Arcade Mapping found: ${file.name} -> $resolvedTitle ($manufacturer)")
                    }
                }
                
                // 5. Insert into DB
                val entity = GameEntity(
                    path = file.absolutePath,
                    name = resolvedTitle,
                    label = resolvedTitle, 
                    system = system,
                    playlistName = mapSystemToDbName(system).removeSuffix(".rdb"), 
                    corePath = "",
                    coreName = "",
                    crc = crc32,
                    dbName = mapSystemToDbName(system),
                    scanStatus = scanStatus,
                    developer = manufacturer,
                    publisher = manufacturer,
                    releaseyear = year.toIntOrNull() ?: 0,
                    orientation = orientation,
                    arcadeButtons = buttons,
                    discoveredAt = System.currentTimeMillis(),
                    enrichedAt = if (scanStatus == "ENRICHED") System.currentTimeMillis() else 0,
                    lastPlayed = "",
                    playCount = 0,
                    runtimeTotalSeconds = 0,
                    systemCategory = if (isArcade) {
                        if (system.contains("MAME", ignoreCase = true)) "ARCADE_MAME" else "ARCADE_FBNEO"
                    } else "CONSOLE"
                ).let { 
                    // Special override: If system was generic but we used an arcade filter, set the real system
                    if (it.system == "ARCADE_GENERIC") {
                        val realSystem = if (systemFilter == "MAME") "MAME" else "FBNeo - Arcade Games"
                        it.copy(
                            system = realSystem,
                            playlistName = realSystem,
                            dbName = "$realSystem.rdb"
                        )
                    } else it
                }
                
                gameDao.insertOrReplace(entity)
                val status = if (scanStatus == "ENRICHED") "[OK/ARCADE] ${file.name} -> $resolvedTitle ($system)" else "[OK] ${file.name} -> $system"
                android.util.Log.d(TAG, status)
                discoveryLog.add(status)
                discovered++
                
            } catch (e: Exception) {
                val error = "[ERR] ${file.name}: ${e.message}"
                android.util.Log.e(TAG, error, e)
                discoveryLog.add(error)
                errors.add("${file.name}: ${e.message}")
                skipped++
            }
        }
        
        android.util.Log.d(TAG, "Scan complete: discovered=$discovered, skipped=$skipped, errors=${errors.size}")
        
        val result = DiscoveryResult(
            discovered = discovered,
            skipped = skipped,
            errors = errors,
            duration = System.currentTimeMillis() - startTime
        )
        
        saveDiscoveryLog(result)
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
            sb.append("- Total Files Processed: ${result.discovered + result.skipped}\n")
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
            "pce", "sgx",
            // SNK
            "ngp", "ngc",
            // Other
            "ws", "wsc",
            "zip", "7z"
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
     * 
     * Priority:
     * 1. Nomenclature in filename (e.g., "(NES)", "[SNES]")
     * 2. Parent directory name
     * 3. File extension
     */
    private fun identifySystem(file: File): String? {
        val name = file.nameWithoutExtension.lowercase()
        val ext = file.extension.lowercase()
        val parentDir = file.parentFile?.name?.lowercase() ?: ""
        
        // Priority 1: Nomenclature in filename
        when {
            name.contains("(nes)") || name.contains("[nes]") -> return "Nintendo - Nintendo Entertainment System"
            name.contains("(snes)") || name.contains("[snes]") -> return "Nintendo - Super Nintendo Entertainment System"
            name.contains("(n64)") || name.contains("[n64]") -> return "Nintendo - Nintendo 64"
            name.contains("(gb)") || name.contains("[gb]") -> return "Nintendo - Game Boy"
            name.contains("(gbc)") || name.contains("[gbc]") -> return "Nintendo - Game Boy Color"
            name.contains("(gba)") || name.contains("[gba]") -> return "Nintendo - Game Boy Advance"
            name.contains("(nds)") || name.contains("[nds]") -> return "Nintendo - Nintendo DS"
            name.contains("(genesis)") || name.contains("[genesis]") || name.contains("(md)") || name.contains("[md]") -> 
                return "Sega - Mega Drive - Genesis"
            name.contains("(sms)") || name.contains("[sms]") -> return "Sega - Master System - Mark III"
            name.contains("(psx)") || name.contains("[psx]") -> return "Sony - PlayStation"
            name.contains("(mame)") || name.contains("[mame]") -> return "MAME"
            name.contains("(fbneo)") || name.contains("[fbneo]") -> return "FBNeo - Arcade Games"
        }
        
        // Priority 2: RDB-based Match against Parent Folder Name
        if (parentDir.isNotEmpty()) {
            val normalizedDir = normalizeForMatch(parentDir)
            
            // Try normalized match against available RDBs
            val match = availableRdbs.find { normalizeForMatch(it) == normalizedDir }
            if (match != null) return match

            // Try fuzzy match: list RDBs that contain the normalized folder name
            val fuzzyMatch = availableRdbs.find { normalizeForMatch(it).contains(normalizedDir) }
            if (fuzzyMatch != null) return fuzzyMatch
            
            // Special shorthand mappings for folders
            when (parentDir) {
                "sms" -> return "Sega - Master System - Mark III"
                "megadrive", "genesis", "md" -> return "Sega - Mega Drive - Genesis"
                "pce", "tg16" -> return "NEC - PC Engine - TurboGrafx 16"
                "sfc", "superfamicom" -> return "Nintendo - Super Nintendo Entertainment System"
                "nes", "famicom" -> return "Nintendo - Nintendo Entertainment System"
                "c64" -> return "Commodore - 64"
                "a2600" -> return "Atari - 2600"
                "a5200" -> return "Atari - 5200"
                "a7800" -> return "Atari - 7800"
                "segacd", "scd" -> return "Sega - Mega-CD - Sega CD"
                "arcade", "arcades", "mameroms", "fbneo-roms", "roms", "mame", "fbneo" -> return "ARCADE_GENERIC"
            }

            // --- Recursive Parent Check (Up to 3 levels) ---
            var currentParent = file.parentFile
            var depth = 0
            while (currentParent != null && depth < 3) {
                val pName = currentParent.name.lowercase()
                val pMatched = availableRdbs.find { normalizeForMatch(it) == normalizeForMatch(pName) }
                if (pMatched != null) return pMatched
                
                // Fuzzy parent match
                val pFuzzy = availableRdbs.find { normalizeForMatch(it).contains(normalizeForMatch(pName)) }
                if (pFuzzy != null) return pFuzzy

                // Shorthand parent match
                when (pName) {
                    "mame", "fbneo", "arcade", "arcades" -> return "ARCADE_GENERIC"
                    "sms" -> return "Sega - Master System - Mark III"
                    "genesis", "megadrive" -> return "Sega - Mega Drive - Genesis"
                    "snes", "sfc" -> return "Nintendo - Super Nintendo Entertainment System"
                    "nes", "famicom" -> return "Nintendo - Nintendo Entertainment System"
                }
                
                currentParent = currentParent.parentFile
                depth++
            }
        }
        
        // Priority 3: Extension Matching
        when (ext) {
            "nes", "fds", "unf", "unif" -> return "Nintendo - Nintendo Entertainment System"
            "smc", "sfc", "swc", "fig" -> return "Nintendo - Super Nintendo Entertainment System"
            "gb" -> return "Nintendo - Game Boy"
            "gbc" -> return "Nintendo - Game Boy Color"
            "gba" -> return "Nintendo - Game Boy Advance"
            "n64", "z64", "v64" -> return "Nintendo - Nintendo 64"
            "nds" -> return "Nintendo - Nintendo DS"
            "md", "gen", "smd" -> return "Sega - Mega Drive - Genesis"
            "sms" -> return "Sega - Master System - Mark III"
            "gg" -> return "Sega - Game Gear"
            "32x" -> return "Sega - 32X"
            "pce", "sgx" -> return "NEC - PC Engine - TurboGrafx 16"
            "ngp", "ngc" -> return "SNK - Neo Geo Pocket Color"
            "a26" -> return "Atari - 2600"
            "a52" -> return "Atari - 5200"
            "a78" -> return "Atari - 7800"
            "lnx" -> return "Atari - Lynx"
            "jag", "j64" -> return "Atari - Jaguar"
            "st", "msa" -> return "Atari - ST"
            "d64", "t64", "prg", "crt" -> return "Commodore - 64"
            "adf", "uae" -> return "Commodore - Amiga"
            "ws", "wsc" -> return "Bandai - WonderSwan Color"
            "vb" -> return "Nintendo - Virtual Boy"
            "zip", "7z" -> {
                // Smart Arcade Identification Fallback
                if (ArcadeMappingManager.getEntry(file.name) != null) {
                    return "FBNeo - Arcade Games" // Default to FBNeo for most
                }
                return null
            }
            "cue", "chd", "iso", "pbp" -> {
                val dir = parentDir.lowercase()
                return when {
                    dir.contains("psx") || dir.contains("playstation") -> "Sony - PlayStation"
                    dir.contains("segacd") || dir.contains("mega-cd") || dir.contains("megacd") -> "Sega - Mega-CD - Sega CD"
                    dir.contains("saturn") -> "Sega - Saturn"
                    dir.contains("dreamcast") -> "Sega - Dreamcast"
                    dir.contains("pcecd") || dir.contains("turbografx-cd") -> "NEC - PC Engine CD"
                    dir.contains("3do") -> "The 3DO Company - 3DO"
                    dir.contains("psp") -> "Sony - PlayStation Portable"
                    else -> null
                }
            }
        }
        
        return null
    }

    private fun normalizeForMatch(input: String): String {
        return input.lowercase()
            .replace(" ", "")
            .replace("-", "")
            .replace("_", "")
    }
    
    /**
     * Calculate CRC32 for ROM file (with ZIP support)
     */
    private suspend fun calculateCrc32(file: File): String {
        return when (file.extension.lowercase()) {
            "zip" -> calculateZipCrc32(file)
            else -> calculateFileCrc32(file)
        }
    }
    
    /**
     * Calculate CRC32 for ZIP archive (first ROM file inside)
     */
    private suspend fun calculateZipCrc32(zipFile: File): String = withContext(Dispatchers.IO) {
        try {
            ZipFile(zipFile).use { zip ->
                val firstEntry = zip.entries().asSequence()
                    .firstOrNull { !it.isDirectory }
                    ?: return@withContext "DETECT"
                
                zip.getInputStream(firstEntry).use { input ->
                    val crc = CRC32()
                    val buffer = ByteArray(8192)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        crc.update(buffer, 0, read)
                    }
                    crc.value.toString(16).uppercase().padStart(8, '0')
                }
            }
        } catch (e: Exception) {
            "DETECT"
        }
    }
    
    /**
     * Calculate CRC32 for regular file
     */
    private suspend fun calculateFileCrc32(file: File): String = withContext(Dispatchers.IO) {
        try {
            file.inputStream().use { input ->
                val crc = CRC32()
                val buffer = ByteArray(8192)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    crc.update(buffer, 0, read)
                }
                crc.value.toString(16).uppercase().padStart(8, '0')
            }
        } catch (e: Exception) {
            "DETECT"
        }
    }
    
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
            "Sony - PlayStation" -> "Sony - PlayStation.rdb"
            else -> "$system.rdb"
        }
    }
}
