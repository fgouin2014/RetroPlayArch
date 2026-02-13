package com.retroplayarch.browser.retroplay.scan

import android.content.Context
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.db.GameEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipFile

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
                val system = identifySystem(file, rootPath)
                if (system == null) {
                    android.util.Log.d(TAG, "Skipped (no system): ${file.name}")
                    skipped++
                    return@forEachIndexed
                }
                
                // 3. Calculate CRC32
                val crc32 = calculateCrc32(file)
                
                // 4. Insert into DB
                val entity = GameEntity(
                    path = file.absolutePath,
                    title = com.retroplayarch.browser.retroplay.PlaylistScanner.cleanFilename(file.nameWithoutExtension),
                    label = com.retroplayarch.browser.retroplay.PlaylistScanner.cleanFilename(file.nameWithoutExtension),
                    system = system,
                    playlistName = mapSystemToDbName(system).removeSuffix(".rdb"), // Use standard DB name as playlist name
                    corePath = "",
                    coreName = "",
                    crc32 = crc32,
                    dbName = mapSystemToDbName(system),
                    scanStatus = ScanStatus.DISCOVERED.name,
                    discoveredAt = System.currentTimeMillis(),
                    enrichedAt = 0,
                    lastPlayed = "",
                    playCount = 0,
                    runtimeTotalSeconds = 0,
                    systemCategory = if (system.contains("MAME", ignoreCase = true)) "ARCADE_MAME" else if (system.contains("FBNeo", ignoreCase = true) || system.contains("Arcade", ignoreCase = true)) "ARCADE_FBNEO" else "CONSOLE"
                )
                
                gameDao.insertOrReplace(entity)
                android.util.Log.d(TAG, "Discovered: ${file.name} -> $system")
                discovered++
                
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Error processing ${file.name}: ${e.message}", e)
                errors.add("${file.name}: ${e.message}")
                skipped++
            }
        }
        
        android.util.Log.d(TAG, "Scan complete: discovered=$discovered, skipped=$skipped, errors=${errors.size}")
        
        DiscoveryResult(
            discovered = discovered,
            skipped = skipped,
            errors = errors,
            duration = System.currentTimeMillis() - startTime
        )
    }
    
    private val ARCADE_SYSTEMS = listOf("MAME", "FBNeo - Arcade Games")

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
            // Sega
            "sms", "gg",
            "md", "gen", "smd", "bin",
            "32x",
            "gg",
            // Sony
            "cue", "chd", "iso", "pbp",
            // Atari
            "a26", "a52", "a78",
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
                val system = identifySystem(file, rootPath)
                when (systemFilter) {
                    "ALL_CONSOLES" -> system != null && system !in ARCADE_SYSTEMS
                    "ALL_ARCADES" -> system != null && system in ARCADE_SYSTEMS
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
    private fun identifySystem(file: File, rootPath: String): String? {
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
        }
        
        // Priority 2: Parent directory name
        when {
            parentDir.contains("nes") && !parentDir.contains("snes") -> return "Nintendo - Nintendo Entertainment System"
            parentDir.contains("snes") || parentDir.contains("super nintendo") -> 
                return "Nintendo - Super Nintendo Entertainment System"
            parentDir.contains("n64") || parentDir.contains("nintendo 64") -> return "Nintendo - Nintendo 64"
            parentDir.contains("game boy advance") || parentDir.contains("gba") -> return "Nintendo - Game Boy Advance"
            parentDir.contains("game boy color") || parentDir.contains("gbc") -> return "Nintendo - Game Boy Color"
            parentDir.contains("game boy") || parentDir.contains("gameboy") -> return "Nintendo - Game Boy"
            parentDir.contains("nds") || parentDir.contains("nintendo ds") -> return "Nintendo - Nintendo DS"
            parentDir.contains("genesis") || parentDir.contains("mega drive") || parentDir.contains("megadrive") -> 
                return "Sega - Mega Drive - Genesis"
            parentDir.contains("master system") || parentDir.contains("sms") -> return "Sega - Master System - Mark III"
            parentDir.contains("game gear") -> return "Sega - Game Gear"
            parentDir.contains("psx") || parentDir.contains("playstation") && !parentDir.contains("playstation 2") -> 
                return "Sony - PlayStation"
            
            // Arcades (Priority 2)
            parentDir == "mame" || parentDir.contains("mame 20") || parentDir.contains("mame20") -> "MAME"
            parentDir.contains("fbneo") || parentDir.contains("finalburn") -> "FBNeo - Arcade Games"
        }
        
         // Priority 3: File extension (less reliable)
        when (ext) {
            "nes", "fds", "unf", "unif" -> return "Nintendo - Nintendo Entertainment System"
            "smc", "sfc", "swc", "fig" -> return "Nintendo - Super Nintendo Entertainment System"
            "gb" -> return "Nintendo - Game Boy"
            "gbc" -> return "Nintendo - Game Boy Color"
            "gba" -> return "Nintendo - Game Boy Advance"
            "n64", "z64", "v64" -> return "Nintendo - Nintendo 64"
            "nds" -> return "Nintendo - Nintendo DS"
            "md", "gen", "smd", "bin" -> return "Sega - Mega Drive - Genesis"
            "sms" -> return "Sega - Master System - Mark III"
            "gg" -> return "Sega - Game Gear"
            "cue", "chd", "iso", "pbp" -> {
                // Need more context for disc images
                if (parentDir.contains("psx") || parentDir.contains("playstation")) {
                    return "Sony - PlayStation"
                }
                return null
            }
            // For compressed archives, try generic parent directory detection
            "zip", "7z" -> {
                // Try to infer from parent directory even if not exact match
                when {
                    // Start with specific arcade checks again for safety if they weren't caught by parentDir check above (e.g. mixed case)
                    parentDir.contains("mame") -> return "MAME"
                    parentDir.contains("fbneo") || parentDir.contains("finalburn") -> return "FBNeo - Arcade Games"
                    
                    parentDir.isNotEmpty() -> {
                        // Return the parent directory name as-is if it exists
                        // This allows archives in any properly named directory to be detected
                        val normalized = file.parentFile?.name ?: return null
                        return normalized
                    }
                }
                return null
            }
        }
        
        return null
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
