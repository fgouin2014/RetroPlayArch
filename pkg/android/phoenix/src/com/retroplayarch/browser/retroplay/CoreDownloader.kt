package com.retroplayarch.browser.retroplay

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import com.retroplayarch.browser.retroplay.save.CoreInfoHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.os.Build

/**
 * Utility class for downloading and managing LibRetro cores
 */
object CoreDownloader {
    
    private const val TAG = "CoreDownloader"
    
    // Performance Cache
    @Volatile
    private var cachedDetailedCores: List<CoreInfo>? = null
    private var lastCoresCheckTime: Long = 0
    private const val CACHE_TTL = 300000 // 5 minutes
    private val cacheMutex = Mutex()

    // Regex Constants (PHOENIX: Optimization to avoid recompilation in loops)
    private val STRIP_BUILDBOT_SUFFIXES = Regex("\\s\\((Git|SVN|v[0-9.]+|[0-9a-f]{7,})\\)", RegexOption.IGNORE_CASE)
    private val YEAR_REGEX = Regex(".*[ _](199\\d|20\\d\\d).*")
    private val APACHE_HREF_REGEX = Regex("href=['\"]?([^'\">]+\\.so\\.zip)['\">]?")

    
    private val BUILDBOT_BASE: String
        get() {
             // CRITICAL FIX: Base download architecture on the RUNNING PROCESS and SUPPORTED_ABIS.
             val abis = Build.SUPPORTED_ABIS
             val arch = when {
                 abis.contains("arm64-v8a") -> "arm64-v8a"
                 abis.contains("armeabi-v7a") -> "armeabi-v7a"
                 abis.contains("x86_64") -> "x86_64"
                 abis.contains("x86") -> "x86"
                 else -> if (android.os.Process.is64Bit()) "arm64-v8a" else "armeabi-v7a"
             }
             return "https://buildbot.libretro.com/nightly/android/latest/$arch"
        }
    private const val INFO_ZIP_URL = "https://buildbot.libretro.com/assets/frontend/info.zip"
    private const val INFO_ZIP_FALLBACK = "https://buildbot.libretro.com/assets/info.zip"
    private val INDEX_URL: String
        get() = "$BUILDBOT_BASE/.index"

    /**
     * Clear the core info cache to force a filesystem rescan.
     */
    fun invalidateCache() {
        cachedDetailedCores = null
        lastCoresCheckTime = 0
    }

    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    
    /**
     * All available cores with their metadata
     * Note: This is a curated list of cores that work well on Android
     */
    private val coreDefinitions = listOf(
        CoreInfo(
            id = "gambatte",
            displayName = "Gambatte",
            description = "Game Boy / Game Boy Color",
            systems = listOf("Nintendo - Game Boy", "Nintendo - Game Boy Color"),
            fileName = "gambatte_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/gambatte_libretro_android.so.zip",
            coreName = "Gambatte",
            manufacturer = "Nintendo",
            systemName = "Game Boy / Game Boy Color",
            type = CoreType.HANDHELD
        ),
        CoreInfo(
            id = "mgba",
            displayName = "mGBA",
            description = "Game Boy Advance",
            systems = listOf("Nintendo - Game Boy Advance"),
            fileName = "mgba_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/mgba_libretro_android.so.zip",
            coreName = "mGBA",
            manufacturer = "Nintendo",
            systemName = "Game Boy Advance",
            type = CoreType.HANDHELD
        ),
        CoreInfo(
            id = "fceumm",
            displayName = "FCEUmm",
            description = "Nintendo Entertainment System",
            systems = listOf("Nintendo - Nintendo Entertainment System"),
            fileName = "fceumm_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/fceumm_libretro_android.so.zip",
            coreName = "FCEUmm",
            manufacturer = "Nintendo",
            systemName = "NES",
            type = CoreType.CONSOLE
        ),
        CoreInfo(
            id = "nestopia",
            displayName = "Nestopia UE",
            description = "Nintendo Entertainment System",
            systems = listOf("Nintendo - Nintendo Entertainment System"),
            fileName = "nestopia_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/nestopia_libretro_android.so.zip",
            coreName = "Nestopia UE",
            manufacturer = "Nintendo",
            systemName = "NES",
            type = CoreType.CONSOLE
        ),
        CoreInfo(
            id = "snes9x",
            displayName = "Snes9x",
            description = "Super Nintendo Entertainment System",
            systems = listOf("Nintendo - Super Nintendo Entertainment System"),
            fileName = "snes9x_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/snes9x_libretro_android.so.zip",
            coreName = "Snes9x",
            manufacturer = "Nintendo",
            systemName = "SNES",
            type = CoreType.CONSOLE
        ),
        CoreInfo(
            id = "mupen64plus_next",
            displayName = "Mupen64Plus-Next",
            description = "Nintendo 64",
            systems = listOf("Nintendo - Nintendo 64"),
            fileName = "mupen64plus_next_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/mupen64plus_next_libretro_android.so.zip",
            coreName = "Mupen64Plus-Next",
            manufacturer = "Nintendo",
            systemName = "Nintendo 64",
            type = CoreType.CONSOLE
        ),
        CoreInfo(
            id = "genesis_plus_gx",
            displayName = "Genesis Plus GX",
            description = "Sega Master System / Genesis / Game Gear",
            systems = listOf("Sega - Master System - Mark III", "Sega - Mega Drive - Genesis", "Sega - Game Gear"),
            fileName = "genesis_plus_gx_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/genesis_plus_gx_libretro_android.so.zip",
            coreName = "Genesis Plus GX",
            manufacturer = "Sega",
            systemName = "Mega Drive",
            type = CoreType.CONSOLE
        ),
        CoreInfo(
            id = "picodrive",
            displayName = "PicoDrive",
            description = "Sega Master System / Genesis / 32X",
            systems = listOf("Sega - Master System - Mark III", "Sega - Mega Drive - Genesis"),
            fileName = "picodrive_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/picodrive_libretro_android.so.zip",
            coreName = "PicoDrive",
            manufacturer = "Sega",
            systemName = "Mega Drive",
            type = CoreType.CONSOLE
        ),
        CoreInfo(
            id = "pcsx_rearmed",
            displayName = "PCSX ReARMed",
            description = "Sony PlayStation",
            systems = listOf("Sony - PlayStation"),
            fileName = "pcsx_rearmed_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/pcsx_rearmed_libretro_android.so.zip",
            coreName = "PCSX ReARMed",
            manufacturer = "Sony",
            systemName = "PlayStation",
            type = CoreType.CONSOLE
        ),
        CoreInfo(
            id = "flycast",
            displayName = "Flycast",
            description = "Sega Dreamcast",
            systems = listOf("Sega - Dreamcast"),
            fileName = "flycast_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/flycast_libretro_android.so.zip",
            coreName = "Flycast",
            manufacturer = "Sega",
            systemName = "Dreamcast",
            type = CoreType.CONSOLE
        ),
        CoreInfo(
            id = "ppsspp",
            displayName = "PPSSPP",
            description = "PlayStation Portable",
            systems = listOf("Sony - PlayStation Portable"),
            fileName = "ppsspp_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/ppsspp_libretro_android.so.zip",
            coreName = "PPSSPP",
            manufacturer = "Sony",
            systemName = "PSP",
            type = CoreType.HANDHELD
        ),
        CoreInfo(
            id = "stella",
            displayName = "Stella",
            description = "Atari 2600",
            systems = listOf("Atari - 2600"),
            fileName = "stella_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/stella_libretro_android.so.zip",
            coreName = "Stella",
            manufacturer = "Atari",
            systemName = "2600",
            type = CoreType.CONSOLE
        ),
        CoreInfo(
            id = "prosystem",
            displayName = "ProSystem",
            description = "Atari 7800",
            systems = listOf("Atari - 7800"),
            fileName = "prosystem_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/prosystem_libretro_android.so.zip",
            coreName = "ProSystem",
            manufacturer = "Atari",
            systemName = "7800",
            type = CoreType.CONSOLE
        ),
        CoreInfo(
            id = "handy",
            displayName = "Handy",
            description = "Atari Lynx",
            systems = listOf("Atari - Lynx"),
            fileName = "handy_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/handy_libretro_android.so.zip",
            coreName = "Handy",
            manufacturer = "Atari",
            systemName = "Lynx",
            type = CoreType.HANDHELD
        ),
        CoreInfo(
            id = "mednafen_pce_fast",
            displayName = "Mednafen PCE Fast",
            description = "PC Engine / TurboGrafx-16",
            systems = listOf("NEC - PC Engine - TurboGrafx 16"),
            fileName = "mednafen_pce_fast_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/mednafen_pce_fast_libretro_android.so.zip",
            coreName = "Mednafen PCE Fast",
            manufacturer = "NEC",
            systemName = "PC Engine",
            type = CoreType.CONSOLE
        ),
        CoreInfo(
            id = "mednafen_wswan",
            displayName = "Mednafen WonderSwan",
            description = "WonderSwan / WonderSwan Color",
            systems = listOf("Bandai - WonderSwan", "Bandai - WonderSwan Color"),
            fileName = "mednafen_wswan_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/mednafen_wswan_libretro_android.so.zip",
            coreName = "Mednafen WonderSwan",
            manufacturer = "Bandai",
            systemName = "WonderSwan",
            type = CoreType.HANDHELD
        ),
        CoreInfo(
            id = "mednafen_ngp",
            displayName = "Mednafen NGP",
            description = "Neo Geo Pocket / Neo Geo Pocket Color",
            systems = listOf("SNK - Neo Geo Pocket", "SNK - Neo Geo Pocket Color"),
            fileName = "mednafen_ngp_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/mednafen_ngp_libretro_android.so.zip",
            coreName = "Mednafen NGP",
            manufacturer = "SNK",
            systemName = "Neo Geo Pocket",
            type = CoreType.HANDHELD
        ),
        CoreInfo(
            id = "fbneo",
            displayName = "FBNeo",
            description = "Arcade (FinalBurn Neo)",
            systems = listOf("FBNeo - Arcade Games", "MAME"),
            fileName = "fbneo_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/fbneo_libretro_android.so.zip",
            coreName = "FBNeo",
            manufacturer = "Various",
            systemName = "Arcade",
            type = CoreType.ARCADE
        ),
        CoreInfo(
            id = "mame2003_plus",
            displayName = "MAME 2003-Plus",
            description = "Arcade (MAME 2003+)",
            systems = listOf("MAME"),
            fileName = "mame2003_plus_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/mame2003_plus_libretro_android.so.zip",
            coreName = "MAME 2003-Plus",
            manufacturer = "MAME",
            systemName = "Arcade",
            type = CoreType.ARCADE
        ),
        CoreInfo(
            id = "mame2003",
            displayName = "MAME 2003 (0.78)",
            description = "Arcade (MAME 2003)",
            systems = listOf("MAME"),
            fileName = "mame2003_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/mame2003_libretro_android.so.zip",
            coreName = "MAME 2003 (0.78)",
            manufacturer = "MAME",
            systemName = "Arcade",
            type = CoreType.ARCADE
        ),
        CoreInfo(
            id = "mame2010",
            displayName = "MAME 2010 (0.139)",
            description = "Arcade (MAME 2010)",
            systems = listOf("MAME"),
            fileName = "mame2010_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/mame2010_libretro_android.so.zip",
            coreName = "MAME 2010 (0.139)",
            manufacturer = "MAME",
            systemName = "Arcade",
            type = CoreType.ARCADE
        ),
        CoreInfo(
            id = "melonds",
            displayName = "melonDS",
            description = "Nintendo DS",
            systems = listOf("Nintendo - Nintendo DS"),
            fileName = "melonds_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/melonds_libretro_android.so.zip",
            coreName = "melonDS",
            manufacturer = "Nintendo",
            systemName = "DS",
            type = CoreType.HANDHELD
        ),
        CoreInfo(
            id = "mame",
            displayName = "MAME (Current)",
            description = "Arcade (MAME Current)",
            systems = listOf("MAME", "Arcade"),
            fileName = "mame_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/mame_libretro_android.so.zip",
            coreName = "MAME",
            manufacturer = "MAME Dev",
            systemName = "Arcade",
            type = CoreType.ARCADE
        ),
        CoreInfo(
            id = "fbalpha2012_cps1",
            displayName = "FB Alpha 2012 CPS-1",
            description = "Arcade (Capcom Play System 1)",
            systems = listOf("Capcom - CP System I", "Arcade"),
            fileName = "fbalpha2012_cps1_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/fbalpha2012_cps1_libretro_android.so.zip",
            coreName = "FB Alpha 2012 CPS-1",
            manufacturer = "Capcom",
            systemName = "Arcade",
            type = CoreType.ARCADE
        ),
        CoreInfo(
            id = "fbalpha2012_cps2",
            displayName = "FB Alpha 2012 CPS-2",
            description = "Arcade (Capcom Play System 2)",
            systems = listOf("Capcom - CP System II", "Arcade"),
            fileName = "fbalpha2012_cps2_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/fbalpha2012_cps2_libretro_android.so.zip",
            coreName = "FB Alpha 2012 CPS-2",
            manufacturer = "Capcom",
            systemName = "Arcade",
            type = CoreType.ARCADE
        ),
        CoreInfo(
            id = "fbalpha2012_cps3",
            displayName = "FB Alpha 2012 CPS-3",
            description = "Arcade (Capcom Play System 3)",
            systems = listOf("Capcom - CP System III", "Arcade"),
            fileName = "fbalpha2012_cps3_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/fbalpha2012_cps3_libretro_android.so.zip",
            coreName = "FB Alpha 2012 CPS-3",
            manufacturer = "Capcom",
            systemName = "Arcade",
            type = CoreType.ARCADE
        ),
        CoreInfo(
            id = "fbalpha2012_neogeo",
            displayName = "FB Alpha 2012 Neo Geo",
            description = "Arcade (SNK Neo Geo)",
            systems = listOf("SNK - Neo Geo", "Arcade"),
            fileName = "fbalpha2012_neogeo_libretro_android.so.zip",
            downloadUrl = "$BUILDBOT_BASE/fbalpha2012_neogeo_libretro_android.so.zip",
            coreName = "FB Alpha 2012 Neo Geo",
            manufacturer = "SNK",
            systemName = "Arcade",
            type = CoreType.ARCADE
        )
    )
    
    /**
     * Returns the cores directory path
     * Note: Standard RetroArch path is dataDir/cores, not filesDir/cores
     */
    fun getCoresPath(context: Context): String {
        // Use applicationInfo.dataDir + "/cores" to match RetroArch standard path
        val coresDir = File(context.applicationInfo.dataDir, "cores")
        if (!coresDir.exists()) {
            coresDir.mkdirs()
        }
        return coresDir.absolutePath
    }
    
    /**
     * Download the raw .index file from the buildbot
     * This is the STRICT source of truth for the updater.
     */
    suspend fun updateExtendedIndex(context: Context) = withContext(Dispatchers.IO) {
        // 1. Force update info files (The "Extended" metadata) - Ignore "exists" check
        val infoSuccess = downloadInfoFiles(context)
        if (!infoSuccess) {
             throw Exception("Failed to download/extract info files")
        }
        
        // 2. Fetch index to confirm connectivity/existence
        val index = fetchRawIndex()
        if (index.isEmpty()) {
            throw Exception("Failed to fetch core index from buildbot")
        }
    }

    private suspend fun fetchRawIndex(): List<String> = withContext(Dispatchers.IO) {
        val coreFiles = mutableListOf<String>()
        try {
            val url = URL(INDEX_URL)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val stream = connection.inputStream
                // .index is a plain text list of filenames, one per line
                stream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty() && trimmed.endsWith(".zip")) {
                            coreFiles.add(trimmed)
                        }
                    }
                }
                stream.close()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch .index", e)
        }

        // FALLBACK: If .index failed or is empty, try HTML parsing (Legacy Behavior)
        if (coreFiles.isEmpty()) {
            Log.w(TAG, ".index missing or empty, falling back to HTML scraping...")
            return@withContext fetchCoresViaHtml()
        }

        coreFiles
    }

    private suspend fun fetchCoresViaHtml(): List<String> = withContext(Dispatchers.IO) {
        val coreFiles = mutableListOf<String>()
        try {
            val url = URL(BUILDBOT_BASE)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val stream = connection.inputStream
                val html = stream.bufferedReader().use { it.readText() }
                stream.close()
                
                // Simple parser for Apache directory listing
                APACHE_HREF_REGEX.findAll(html).forEach { match ->
                    val rawPath = match.groupValues[1]
                    // Ensure we only get the filename, not the full URL or relative path
                    val filename = rawPath.substringAfterLast('/')
                    if (!coreFiles.contains(filename)) {
                        coreFiles.add(filename)
                    }
                }
            } else {
                 Log.e(TAG, "HTML Fallback failed with code ${connection.responseCode}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch via HTML fallback", e)
        }
        coreFiles
    }



    suspend fun ensureInfoFiles(context: Context) = withContext(Dispatchers.IO) {
        val infoPath = CoreInfoHelper.getInfoDirectoryPath(context)
        val infoDir = File(infoPath)
        
        // PHOENIX FIX: Verify the directory directly rather than via a "dummy" file.
        // Also check if it has at least a few info files to avoid "empty dir" false positives.
        if (!infoDir.exists() || infoDir.listFiles()?.any { it.name.endsWith(".info") } != true) {
             Log.i(TAG, "Info files missing or incomplete in $infoPath, downloading...")
             downloadInfoFiles(context)
        }
    }

    suspend fun downloadInfoFiles(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            val zipFile = File(context.cacheDir, "info.zip")
            var success = downloadFile(INFO_ZIP_URL, zipFile) { _, _ -> }
            
            if (!success) {
                Log.w(TAG, "Primary info.zip failed, trying fallback...")
                success = downloadFile(INFO_ZIP_FALLBACK, zipFile) { _, _ -> }
            }

            if (success) {
                val infoPath = CoreInfoHelper.getInfoDirectoryPath(context)
                
                File(infoPath).mkdirs()
                extractZip(zipFile, infoPath)
                zipFile.delete()
                true
            } else {
                Log.e(TAG, "All info.zip download attempts failed.")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to download info files", e)
            false
        }
    }
    
    private fun extractZip(zipFile: File, destination: String) {
        ZipInputStream(zipFile.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val file = File(destination, entry.name)
                if (entry.isDirectory) {
                    file.mkdirs()
                } else {
                    file.parentFile?.mkdirs()
                    FileOutputStream(file).use { output ->
                        zip.copyTo(output)
                    }
                }
                entry = zip.nextEntry
            }
        }
    }

    suspend fun getAvailableCores(context: Context): List<CoreInfo> = withContext(Dispatchers.IO) {
        // Fetch ALL cores using strict Index -> Info logic
        val allCores = getAdvancedCores(context)
        
        if (allCores.isEmpty()) {
            return@withContext coreDefinitions // Fallback if offline
        }
        
        allCores
    }


    suspend fun getAdvancedCores(context: Context): List<CoreInfo> = withContext(Dispatchers.IO) {
        val installedCores = getInstalledCoreIds(context)
        val coresPath = getCoresPath(context)
        
        // 1. Fetch RAW INDEX (The Source of Truth)
        val indexFiles = fetchRawIndex()
        
        if (indexFiles.isEmpty()) {
             Log.w(TAG, "Index fetch failed, cannot build core list.")
             return@withContext emptyList<CoreInfo>()
        }
        
        // 2. Ensure INFO files are present (The Secret Sauce for Grouping)
        ensureInfoFiles(context)

        // 3. Match Index -> Info
        val onlineCores = indexFiles.mapNotNull { filename ->
            
            // Clean ID: "snes9x_libretro_android.so.zip" -> "snes9x"
            val id = filename
                .substringBefore("_libretro_android.so.zip")
                .substringBefore(".so.zip")



            // 4. Parse Metadata from Info
            val simSoName = "${id}_libretro_android.so" // What the file WILL be named locally
            val infoFile = CoreInfoHelper.getInfoFile(context, simSoName)
            val infoMap = if (infoFile != null) CoreInfoHelper.parseInfoFile(infoFile) else emptyMap()
            
            // Grouping Keys (Strictly from Metadata)
            val mappedConsole = CoreMapping.getConsoleForCore(id)
            var systemName = infoMap["systemname"] ?: (if (mappedConsole?.contains("Arcade", ignoreCase = true) == true || mappedConsole == "MAME") "Arcade" else null) ?: "Unknown System"
            var manufacturer = infoMap["manufacturer"] ?: (if (systemName == "Arcade") "Various" else null) ?: "Various"
            var category = infoMap["categories"] ?: "Emulator"
            
            // Fix: Force Arcade System for known arcade cores if metadata is missing
            val arcadeKeywords = listOf("mame", "fbneo", "fba", "fbalpha", "cps", "neogeo", "arcade", "finalburn")
            if (systemName == "Unknown System" || systemName == "Arcade") {
                if (arcadeKeywords.any { id.contains(it, ignoreCase = true) }) {
                    systemName = "Arcade"
                    manufacturer = "Various"
                    category = "Emulator"
                }
            }
            
            // Display Name Construction: 
            // "Nintendo - Super NES (Snes9x)" logic
            // Nomenclature Update: Use strict functionality from .info (Standard LibRetro)
            var coreName = infoMap["corename"] ?: id
            var displayName = infoMap["display_name"] ?: coreName

            // Fallback for missing info
            if (infoMap.isEmpty()) {
                 coreName = id.replace("_", " ").split(" ").joinToString(" ") { it.replaceFirstChar { char -> if (char.isLowerCase()) char.titlecase(java.util.Locale.getDefault()) else char.toString() } }
                 displayName = if (systemName == "Arcade" && !coreName.contains("Arcade", ignoreCase = true)) "$coreName (Arcade)" else coreName
            }
            
            // CLEAN DISPLAY NAME: Strip buildbot suffixes
            displayName = STRIP_BUILDBOT_SUFFIXES.replace(displayName, "").trim()
            
            // Legacy / Arcade Tagging
            var isLegacy = YEAR_REGEX.matches(displayName) || YEAR_REGEX.matches(id)
            
            // Special case: Don't hide important modern cores by default
            if (id == "mame2003_plus" || id == "fbneo" || id == "mamearcade" || id == "mame") isLegacy = false
            
            // Systems List (for search/filtering)
            val systemsList = mutableListOf<String>()
            if (systemName != "Unknown System") systemsList.add(systemName)
            if (manufacturer != "Various") systemsList.add(manufacturer)
            
            // Ensure internal mapping still works if needed (optional)
            if (mappedConsole != null && !systemsList.contains(mappedConsole)) {
                systemsList.add(mappedConsole)
            }

            val coreFile = File(coresPath, "${id}_libretro_android.so")
            val simpleFile = File(coresPath, "${id}.so")
            val localVersion = if (coreFile.exists()) coreFile.lastModified() else if (simpleFile.exists()) simpleFile.lastModified() else 0L

            val coreType = CoreMapping.getCoreType(id, systemName, category)
            
            CoreInfo(
                id = id,
                displayName = displayName,
                description = systemName, 
                systems = systemsList,
                fileName = filename,
                downloadUrl = "$BUILDBOT_BASE/$filename",
                installed = installedCores.contains(id),
                localVersion = localVersion,
                systemName = systemName,
                manufacturer = manufacturer,
                category = category,
                isLegacy = isLegacy,
                coreName = coreName,
                type = coreType
            )
        }

        // 4. Add Installed Cores that were NOT in the Index (Offline/Delisted/Renamed)
        val onlineIds = onlineCores.map { it.id }.toSet()
        val missingInstalledIds = installedCores.minus(onlineIds)
        
        val localOnlyCores = missingInstalledIds.map { id ->
            val simSoName = "${id}_libretro_android.so"
            val infoFile = CoreInfoHelper.getInfoFile(context, simSoName)
            val infoMap = if (infoFile != null) CoreInfoHelper.parseInfoFile(infoFile) else emptyMap()
            
            val mappedConsole = CoreMapping.getConsoleForCore(id)
            var systemName = infoMap["systemname"] ?: (if (mappedConsole?.contains("Arcade", ignoreCase = true) == true || mappedConsole == "MAME") "Arcade" else null) ?: "Unknown System"
            var manufacturer = infoMap["manufacturer"] ?: (if (systemName == "Arcade") "Various" else null) ?: "Various"
            var category = infoMap["categories"] ?: "Emulator"
            
            // Fix: Force Arcade System for known arcade cores if metadata is missing
            val arcadeKeywords = listOf("mame", "fbneo", "fba", "fbalpha", "cps", "neogeo", "arcade", "finalburn")
            if (systemName == "Unknown System" || systemName == "Arcade") {
                if (arcadeKeywords.any { id.contains(it, ignoreCase = true) }) {
                    systemName = "Arcade"
                    manufacturer = "Various"
                    category = "Emulator"
                }
            }
            
            var coreName = infoMap["corename"] ?: id
            var displayName = infoMap["display_name"] ?: coreName

            if (infoMap.isEmpty()) {
                 coreName = id.replace("_", " ").split(" ").joinToString(" ") { it.replaceFirstChar { char -> if (char.isLowerCase()) char.titlecase(java.util.Locale.getDefault()) else char.toString() } }
                 displayName = if (systemName == "Arcade" && !coreName.contains("Arcade", ignoreCase = true)) "$coreName (Arcade)" else coreName
            }
             
            val systemsList = mutableListOf<String>()
            systemsList.add(systemName)
            if (manufacturer != "Various") systemsList.add(manufacturer)
             // Ensure internal mapping still works if needed (optional)
            if (mappedConsole != null && !systemsList.contains(mappedConsole)) {
                systemsList.add(mappedConsole)
            }
            
            val coreFile = File(coresPath, "${id}_libretro_android.so")
            
            val coreType = CoreMapping.getCoreType(id, systemName, "Emulator") // Local usually emulators
            
            CoreInfo(
                id = id,
                displayName = displayName,
                description = systemName,
                systems = systemsList,
                fileName = "${id}_libretro_android.so.zip",
                downloadUrl = "", // Locally installed, no URL needed
                installed = true,
                localVersion = coreFile.lastModified(),
                systemName = systemName,
                manufacturer = manufacturer,
                category = "Emulator",
                isDetected = false,
                coreName = coreName,
                type = coreType
            )
        }

        (onlineCores + localOnlyCores).sortedWith(compareBy({ it.manufacturer }, { it.systemName }, { it.displayName }))

    }


    
    /**
     * Get list of installed cores
     */
    suspend fun getInstalledCores(context: Context): List<CoreInfo> {
        return getAvailableCores(context).filter { it.installed }
    }

    /**
     * Download and install a core
     */
    suspend fun downloadCore(
        context: Context,
        coreInfo: CoreInfo,
        progressCallback: (Int, String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            progressCallback(0, "Connecting to server...")
            
            val coresPath = getCoresPath(context)
            val tempZip = File(context.cacheDir, coreInfo.fileName)
            
            // Download the core ZIP
            val downloaded = downloadFile(coreInfo.downloadUrl, tempZip) { progress, status ->
                progressCallback(progress, status)
            }
            
            if (!downloaded) {
                return@withContext false
            }
            
            progressCallback(90, "Extracting core...")
            
            // Extract the .so file from the ZIP
            val extracted = extractCore(tempZip, coresPath, coreInfo.id)
            
            if (extracted) {
                progressCallback(100, "Installation complete!")
                tempZip.delete()
                invalidateCache() // PHOENIX: Force refresh after download
                true
            } else {
                progressCallback(0, "Extraction failed")
                tempZip.delete()
                false
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Error downloading core ${coreInfo.id}", e)
            progressCallback(0, "Error: ${e.message}")
            false
        }
    }
    
    /**
     * Download a file from URL
     */
    private fun downloadFile(
        urlString: String,
        destination: File,
        progressCallback: (Int, String) -> Unit
    ): Boolean {
        return try {
            val url = URL(urlString)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.connectTimeout = 30000
            connection.readTimeout = 30000
            connection.connect()
            
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.e(TAG, "Server returned HTTP ${connection.responseCode}")
                return false
            }
            
            val fileLength = connection.contentLength
            val input = connection.inputStream
            val output = FileOutputStream(destination)
            
            val buffer = ByteArray(8192)
            var total: Long = 0
            var count: Int
            
            while (input.read(buffer).also { count = it } != -1) {
                total += count
                output.write(buffer, 0, count)
                
                if (fileLength > 0) {
                    val progress = ((total * 80) / fileLength).toInt()
                    val mb = total / (1024.0 * 1024.0)
                    val totalMb = fileLength / (1024.0 * 1024.0)
                    progressCallback(progress, String.format("Downloading... %.2f/%.2f MB", mb, totalMb))
                }
            }
            
            output.flush()
            output.close()
            input.close()
            connection.disconnect()
            
            // Verify content length to prevent broken zips
            if (fileLength > 0 && total != fileLength.toLong()) {
                Log.e(TAG, "Download incomplete: expected $fileLength, got $total")
                return false
            }
            
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error downloading file", e)
            false
        }
    }
    
    /**
     * Extract core .so file from ZIP
     */
    private fun extractCore(zipFile: File, destinationPath: String, coreId: String): Boolean {
        return try {
            val zipInputStream = ZipInputStream(zipFile.inputStream())
            var entry = zipInputStream.nextEntry
            
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".so")) {
                    val outputFile = File(destinationPath, "${coreId}_libretro_android.so")
                    val outputStream = FileOutputStream(outputFile)
                    
                    val buffer = ByteArray(8192)
                    var count: Int
                    
                    while (zipInputStream.read(buffer).also { count = it } != -1) {
                        outputStream.write(buffer, 0, count)
                    }
                    
                    outputStream.close()
                    zipInputStream.closeEntry()
                    zipInputStream.close()
                    
                    // PHOENIX: Make the core executable (Crucial for Android)
                    outputFile.setExecutable(true)
                    
                    Log.d(TAG, "Core extracted and marked executable: ${outputFile.absolutePath}")
                    return true
                }
                
                zipInputStream.closeEntry()
                entry = zipInputStream.nextEntry
            }
            
            zipInputStream.close()
            Log.e(TAG, "No .so file found in ZIP")
            false
            
        } catch (e: Exception) {
            Log.e(TAG, "Error extracting core", e)
            false
        }
    }
    
    /**
     * Delete an installed core
     * Checks multiple filename variants to ensure thorough removal.
     */
    fun deleteCore(context: Context, coreInfo: CoreInfo): Boolean {
        return try {
            val coresPath = getCoresPath(context)
            // Try all known known filename variants
            val variants = listOf(
                "${coreInfo.id}_libretro_android.so",
                "${coreInfo.id}_libretro.so",
                "${coreInfo.id}.so"
            )
            
            var deletedAny = false
            for (filename in variants) {
                val coreFile = File(coresPath, filename)
                if (coreFile.exists()) {
                    if (coreFile.delete()) {
                        Log.d(TAG, "Core deleted: $filename")
                        deletedAny = true
                        invalidateCache() // PHOENIX: Force refresh after delete
                    }
                }
            }
            
            if (!deletedAny) {
                 Log.w(TAG, "No core files found to delete for ID: ${coreInfo.id}")
            }
            
            deletedAny
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting core", e)
            false
        }
    }
    
    /**
     * Check if updates are available for installed cores
     */
    fun checkForUpdates(context: Context): Int {
        // This is a placeholder - in a real implementation, you would
        // compare local file timestamps with remote timestamps
        return 0
    }

    private fun getInstalledCoreIds(context: Context): Set<String> {
        val coresPath = getCoresPath(context)
        val coresDir = File(coresPath)
        
        if (!coresDir.exists()) {
            return emptySet()
        }
        
        return coresDir.listFiles()
            ?.filter { it.name.endsWith(".so") }
            ?.map { 
                var name = it.name.removeSuffix(".so")
                // Aggressive stripping order to handle all variants (e.g. mame2010_libretro.so)
                val stripped = when {
                    name.endsWith("_libretro_android") -> name.removeSuffix("_libretro_android")
                    name.endsWith("_libretro") -> name.removeSuffix("_libretro")
                    name.endsWith("_android") -> name.removeSuffix("_android")
                    else -> name
                }
                stripped.lowercase() // PHOENIX: Always lowercase for consistent mapping lookup
            }
            ?.toSet() ?: emptySet()
    }

    /**
     * Efficiently get all INSTALLED cores with detailed metadata from .info files.
     * Suitable for UI Spinners (Offline safe).
     */
    suspend fun getLocalDetailedCores(context: Context): List<CoreInfo> = withContext(Dispatchers.IO) {
        cacheMutex.withLock {
            val now = System.currentTimeMillis()
            if (cachedDetailedCores != null && (now - lastCoresCheckTime) < CACHE_TTL) {
                return@withLock cachedDetailedCores!!
            }

            val installedIds = getInstalledCoreIds(context)
            val coresPath = getCoresPath(context)
            
            val result = installedIds.map { id ->
                // Fix: Pass the expected .so name to CoreInfoHelper
                val simSoName = "${id}_libretro_android.so"
                val infoFile = CoreInfoHelper.getInfoFile(context, simSoName)
                val infoMap = if (infoFile != null) CoreInfoHelper.parseInfoFile(infoFile) else emptyMap()
                
                // Pretty Name Fallback
                val prettyId = id.replace("_", " ").split(" ").joinToString(" ") { it.replaceFirstChar { char -> char.uppercase() } }
                
                // Critical: System Mapping Logic (Shared with getAdvancedCores)
                val mappedConsole = CoreMapping.getConsoleForCore(id)
                val mappedName = if (CoreMapping.isCoreSupported(id)) CoreMapping.getCoreDisplayName(id) else null
                
                var systemName = infoMap["systemname"] ?: (if (mappedConsole?.contains("Arcade", ignoreCase = true) == true || mappedConsole == "MAME") "Arcade" else null) ?: "Unknown System"
                val manufacturer = infoMap["manufacturer"] ?: (if (systemName == "Arcade") "Various" else null) ?: "Various"
                val category = infoMap["categories"] ?: "Emulator"

                var displayName = mappedName ?: infoMap["display_name"] ?: prettyId
                
                // CLEAN DISPLAY NAME: Strip buildbot suffixes
                displayName = STRIP_BUILDBOT_SUFFIXES.replace(displayName, "").trim()
                
                val coreName = infoMap["corename"] ?: displayName
                
                val systemsList = mutableListOf<String>()
                val mappedConsoles = CoreMapping.getConsolesForCore(id)
                if (mappedConsoles.isNotEmpty()) {
                    systemsList.addAll(mappedConsoles)
                } else if (systemName != "Unknown System") {
                    // FALLBACK: Fuzzy Match against all known Console Keys
                    val bestMatch = CoreMapping.getConsoleNames().find { key -> 
                        key.endsWith(systemName, ignoreCase = true) || key.contains(systemName, ignoreCase = true)
                    }
                    if (bestMatch != null) {
                        systemsList.add(bestMatch)
                    }
                }
                
                if (systemName != "Unknown System" && !systemsList.contains(systemName)) systemsList.add(systemName)
                
                val coreFile = File(coresPath, "${id}_libretro_android.so")
                
                // Ensure we get the correct type even if metadata is missing
                val coreType = CoreMapping.getCoreType(id, systemName, category)
                
                CoreInfo(
                    id = id,
                    displayName = mappedName ?: displayName, 
                    description = systemName,
                    systems = systemsList,
                    fileName = "${id}_libretro_android.so.zip", // Conceptual filename
                    downloadUrl = "", // Installed, so no URL needed strictly
                    installed = true,
                    localVersion = coreFile.lastModified(),
                    systemName = systemName,
                    manufacturer = manufacturer,
                    category = category,
                    coreName = coreName,
                    type = coreType
                )
            }.sortedBy { it.displayName }
            
            cachedDetailedCores = result
            lastCoresCheckTime = now
            result
        }
    }

    /**
     * Resolves the absolute path of a core .so file given its Core ID.
     * Handles standard "_libretro_android.so", legacy "_libretro.so", and simple ".so" suffixes.
     * 
     * @param context Context to access data directory
     * @param coreId The core ID (e.g. "snes9x", "mgba")
     * @return The absolute path to the .so file, or null if not found.
     */
    fun findCorePath(context: Context, coreId: String): String? {
        val coresPath = getCoresPath(context)
        val normalizedId = coreId.lowercase()
        
        // 1. Standard Android Suffix
        val standard = File(coresPath, "${normalizedId}_libretro_android.so")
        if (standard.exists()) return standard.absolutePath
        
        // 2. Legacy/Desktop Suffix
        val legacy = File(coresPath, "${normalizedId}_libretro.so")
        if (legacy.exists()) return legacy.absolutePath
        
        // 3. Simple Suffix
        val simple = File(coresPath, "${normalizedId}.so")
        if (simple.exists()) return simple.absolutePath
        
        return null // Not found
    }
}
