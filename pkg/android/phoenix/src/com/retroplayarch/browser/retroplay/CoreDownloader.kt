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

/**
 * Utility class for downloading and managing LibRetro cores
 */
object CoreDownloader {
    
    private const val TAG = "CoreDownloader"
    // private const val BUILDBOT_BASE = "https://buildbot.libretro.com/nightly/android/latest/arm64-v8a"
    
    private val BUILDBOT_BASE: String
        get() {
             val abi = android.os.Build.SUPPORTED_ABIS[0]
             val arch = when {
                 abi.contains("arm64") -> "arm64-v8a"
                 abi.contains("armeabi") -> "armeabi-v7a"
                 abi.contains("x86_64") -> "x86_64"
                 abi.contains("x86") -> "x86"
                 else -> "arm64-v8a"
             }
             return "http://buildbot.libretro.com/nightly/android/latest/$arch"
        }
    private const val INFO_ZIP_URL = "http://buildbot.libretro.com/assets/info.zip"
    private val EXTENDED_INDEX_URL: String
        get() = "$BUILDBOT_BASE/.index-extended"
    private const val CACHE_FILE_INDEX = "index-extended.cache"
    private const val ASSET_FILE_INDEX = "index-extended"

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
            systemName = "Game Boy / Game Boy Color"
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
            systemName = "Game Boy Advance"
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
            systemName = "NES"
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
            systemName = "NES"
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
            systemName = "SNES"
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
            systemName = "Nintendo 64"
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
            systemName = "Mega Drive"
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
            systemName = "Mega Drive"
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
            systemName = "PlayStation"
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
            systemName = "Dreamcast"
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
            systemName = "PSP"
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
            systemName = "2600"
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
            systemName = "7800"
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
            systemName = "Lynx"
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
            systemName = "PC Engine"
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
            systemName = "WonderSwan"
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
            systemName = "Neo Geo Pocket"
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
            systemName = "Arcade"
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
            systemName = "Arcade"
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
            systemName = "DS"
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
            systemName = "Arcade"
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
     * Get all available cores with their installation status
     */
    /**
     * Scrape the buildbot HTML to find all available core files
     */
    private suspend fun fetchRemoteCores(): List<String> = withContext(Dispatchers.IO) {
        val coreFiles = mutableListOf<String>()
        try {
            val url = URL(BUILDBOT_BASE)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val stream = connection.inputStream
                val content = stream.bufferedReader().use { it.readText() }
                stream.close()
                
                // Matches href="anything_libretro_android.so.zip" (handling single/double quotes)
                val regex = "href=[\"']?([^\"']+_libretro_android\\.so\\.zip)[\"']?".toRegex()
                
                regex.findAll(content).forEach { match ->
                    // Ensure we only get the filename, even if the link is absolute
                    val fullPath = match.groupValues[1]
                    val filename = fullPath.substringAfterLast('/')
                    coreFiles.add(filename)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch remote core list", e)
        }
        coreFiles
    }

    private data class IndexEntry(val date: String, val commit: String, val filename: String)

    /**
     * Fetch extended index with Offline-First caching strategy
     */
    private suspend fun fetchExtendedIndex(context: Context): List<IndexEntry> = withContext(Dispatchers.IO) {
        val cacheFile = File(context.filesDir, CACHE_FILE_INDEX)
        var content = ""

        // 1. Try Local Cache
        if (cacheFile.exists()) {
            content = cacheFile.readText()
        } 
        // 2. Try Assets (Seed)
        else {
            try {
                content = context.assets.open(ASSET_FILE_INDEX).bufferedReader().use { it.readText() }
                // Seed the cache for next time
                cacheFile.writeText(content)
            } catch (e: Exception) {
                // Assert missing is fine, will fetch from net
                Log.w(TAG, "No index-extended in assets")
            }
        }

        // 3. Parse what we have (if anything)
        val entries = parseIndexContent(content)

        // 4. Background Update (Fire and Forget / or allow caller to trigger)
        // For now, we return what we have (Offline First). 
        // The UI or Activity should trigger `updateExtendedIndex` separately to refresh.
        
        entries
    }

    suspend fun updateExtendedIndex(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            val url = URL(EXTENDED_INDEX_URL)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.connectTimeout = 10000
            connection.readTimeout = 10000

            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val content = connection.inputStream.bufferedReader().use { it.readText() }
                // Write to cache
                val cacheFile = File(context.filesDir, CACHE_FILE_INDEX)
                cacheFile.writeText(content)
                return@withContext true
            } else if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) {
                Log.w(TAG, ".index-extended not found, falling back to HTML scraping...")
                return@withContext generateIndexFromHtml(context)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update extended index", e)
        }
        false
    }

    /**
     * Fallback for missing .index-extended. 
     * Scrapes the HTML directory and generates a pseudo-index cache.
     */
    private suspend fun generateIndexFromHtml(context: Context): Boolean = withContext(Dispatchers.IO) {
        val coreFiles = fetchRemoteCores()
        if (coreFiles.isEmpty()) return@withContext false
        
        // Format: "Date Commit Filename"
        // We use dummy Date and Commit as HTML scraping doesn't provide them easily
        val builder = StringBuilder()
        val dummyDate = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date())
        
        coreFiles.forEach { filename ->
            builder.append("$dummyDate 0000000 $filename\n")
        }
        
        try {
            val cacheFile = File(context.filesDir, CACHE_FILE_INDEX)
            cacheFile.writeText(builder.toString())
            Log.i(TAG, "Generated pseudo-index from ${coreFiles.size} cores")
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun parseIndexContent(content: String): List<IndexEntry> {
        val entries = mutableListOf<IndexEntry>()
        content.lineSequence().forEach { line ->
            val parts = line.split(" ")
            if (parts.size >= 3) {
                 val filename = parts.last()
                 val commit = parts[parts.size - 2]
                 val date = parts.subList(0, parts.size - 2).joinToString(" ")
                 entries.add(IndexEntry(date, commit, filename))
            }
        }
        return entries
    }

    suspend fun ensureInfoFiles(context: Context) = withContext(Dispatchers.IO) {
        val infoDir = CoreInfoHelper.getInfoFile(context, "dummy")?.parentFile
        if (infoDir == null || !infoDir.exists() || infoDir.listFiles()?.isEmpty() == true) {
             Log.i(TAG, "Info files missing, downloading...")
             downloadInfoFiles(context)
        }
    }

    suspend fun downloadInfoFiles(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            val zipFile = File(context.cacheDir, "info.zip")
            if (downloadFile(INFO_ZIP_URL, zipFile) { _, _ -> }) {
                val infoPath = CoreInfoHelper.getInfoFile(context, "dummy")?.parentFile?.absolutePath 
                    ?: "${context.applicationInfo.dataDir}/info"
                
                File(infoPath).mkdirs()
                extractZip(zipFile, infoPath)
                zipFile.delete()
                true
            } else {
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
        val coresPath = getCoresPath(context)
        val installedCores = getInstalledCoreIds(context)
        
        // 1. Fetch remote list of all cores from buildbot
        val remoteCores = fetchRemoteCores()
        
        // 2. Merge with known definitions
        val baseList = if (remoteCores.isEmpty()) {
            coreDefinitions
        } else {
            // Filter remote cores: Show ALL except explicitly "experimental" or junk
            val filteredRemoteCores = remoteCores.filter { filename ->
                val id = filename.substringBefore("_libretro_android.so.zip")
                    .substringBefore(".so.zip")
                
                // User Request: "All Cores sans les experimentals"
                // We exclude test/experimental cores but allow everything else (even if not in CoreMapping)
                val isExperimental = id.contains("experimental", ignoreCase = true) || 
                                     id.contains("test", ignoreCase = true) || 
                                     id.contains("dummy", ignoreCase = true)
                                     
                !isExperimental
            }
            
            if (filteredRemoteCores.isEmpty()) {
                Log.w(TAG, "Filtered core list is empty! Falling back to curated definitions.")
                coreDefinitions
            } else {
                filteredRemoteCores.mapNotNull { filename ->
                    val id = filename.substringBefore("_libretro_android.so.zip")
                        .substringBefore(".so.zip")
                    
                    val knownCore = coreDefinitions.find { it.id == id }
                    
                    if (knownCore != null) {
                        knownCore.copy(
                            fileName = filename,
                            downloadUrl = "$BUILDBOT_BASE/$filename"
                        )
                    } else {
                        // Fallback creation for known supported cores not in static list
                        val prettyName = if (CoreMapping.isCoreSupported(id)) {
                             CoreMapping.getCoreDisplayName(id)
                        } else {
                             id.replace("_", " ")
                               .split(" ")
                               .joinToString(" ") { it.capitalize() }
                        }
                         
                        val associatedConsole = CoreMapping.getConsoleForCore(id)
                        val description = associatedConsole ?: "LibRetro Core"
                        val systems = if (associatedConsole != null) listOf(associatedConsole) else emptyList()
                         
                        CoreInfo(
                            id = id,
                            displayName = prettyName,
                            description = description,
                            systems = systems,
                            fileName = filename,
                            downloadUrl = "$BUILDBOT_BASE/$filename",
                            coreName = prettyName
                        )
                    }
                }
            }
        }

        // ENRICHMENT STEP: Try to load real metadata from .info files if available
        // This ensures "Recommended" tab matches "Advanced" tab details.
        ensureInfoFiles(context) // Try to download info if missing
        
        baseList.map { core ->
            val coreFile = File(coresPath, "${core.id}_libretro_android.so")
            val simpleFile = File(coresPath, "${core.id}.so")
            
            // Attempt to read .info file
            val simSoName = "${core.id}_libretro_android.so"
            val infoFile = CoreInfoHelper.getInfoFile(context, simSoName)
            val infoMap = if (infoFile != null) CoreInfoHelper.parseInfoFile(infoFile) else emptyMap()
            
            val newCore = if (infoMap.isNotEmpty()) {
                val displayName = infoMap["display_name"] ?: core.displayName
                val systemName = infoMap["systemname"] ?: core.systemName
                val manufacturer = infoMap["manufacturer"] ?: core.manufacturer
                val category = infoMap["categories"] ?: core.category
                val coreName = infoMap["corename"] ?: core.coreName
                
                // Merge systems: Start with hardcoded/mapped systems
                val systemsList = core.systems.toMutableList()
                
                // Add manufacturer/systemName if not present
                val associatedConsole = CoreMapping.getConsoleForCore(core.id)
                if (associatedConsole == null && systemName.isNotEmpty() && systemName != "Unknown System") {
                     // Try to match fuzzy
                     val bestMatch = CoreMapping.getConsoleNames().find { key -> 
                        key.endsWith(systemName, ignoreCase = true) || key.contains(systemName, ignoreCase = true)
                     }
                     if (bestMatch != null && !systemsList.contains(bestMatch)) {
                         systemsList.add(bestMatch)
                     }
                }
                
                // Check legacy
                val yearRegex = Regex(".*[ _](199\\d|20\\d\\d).*")
                val isLegacy = yearRegex.matches(displayName) || yearRegex.matches(core.id)
                
                core.copy(
                    displayName = displayName,
                    systemName = systemName,
                    manufacturer = manufacturer,
                    category = category,
                    coreName = coreName,
                    systems = systemsList,
                    isLegacy = isLegacy || core.isLegacy
                )
            } else {
                core
            }
            
            newCore.copy(
                installed = installedCores.contains(core.id),
                localVersion = if (coreFile.exists()) coreFile.lastModified() else if (simpleFile.exists()) simpleFile.lastModified() else 0L
            )
        }.sortedWith(compareByDescending<CoreInfo> { it.installed }.thenBy { it.displayName })
    }

    suspend fun getAdvancedCores(context: Context): List<CoreInfo> = withContext(Dispatchers.IO) {
        val installedCores = getInstalledCoreIds(context)
        val coresPath = getCoresPath(context)
        
        // Ensure we have info files for metadata
        ensureInfoFiles(context)

        // Fetch granular data from .index-extended (Offline First)
        val indexEntries = fetchExtendedIndex(context)
        
        indexEntries.map { entry ->
            // Fix: Strict ID generation to avoid double suffixes (e.g. snes9x_libretro_libretro_android.so)
            // Goal: "snes9x_libretro_android.so.zip" -> "snes9x"
            val id = entry.filename
                .replace(".so.zip", "")
                .replace("_android", "")
                .replace("_libretro", "") 
            
            // This ensures ID is just "snes9x", "gambatte", etc.
            // When downloadCore calls extractCore, it appends "_libretro_android.so"
            // RESULT: "snes9x_libretro_android.so" (Correct!)

            // Fix: Pass the expected .so name to CoreInfoHelper, not the .zip name
            val simSoName = "${id}_libretro_android.so"
            val infoFile = CoreInfoHelper.getInfoFile(context, simSoName)
            val infoMap = if (infoFile != null) CoreInfoHelper.parseInfoFile(infoFile) else emptyMap()
            
            // Fallback: If metadata fails, generate a pretty name from ID (e.g. "snes9x" -> "Snes9x")
            val prettyId = id.replace("_", " ").split(" ").joinToString(" ") { it.capitalize() }
            
            var displayName = infoMap["display_name"] ?: prettyId
            
            // MANUAL OVERRIDE: Mark Supafaust as Unstable
            if (id == "mednafen_supafaust") {
                displayName = "Supafaust (Unstable)"
            }
            val systemName = infoMap["systemname"] ?: "Unknown System"
            val manufacturer = infoMap["manufacturer"] ?: "Various"
            val category = infoMap["categories"] ?: "Emulator"
            
            // corename from info, or displayName, or fallback to prettyId
            var coreName = infoMap["corename"] ?: displayName
            
            // MANUAL OVERRIDE: Sync coreName with displayName for Unstable
            if (id == "mednafen_supafaust") {
                coreName = "Supafaust (Unstable)"
            }
            
            // Critical Functionality Fix:
            // Ensure we link this core to the internal Console ID defined in CoreMapping.
            // This ensures the generic "Advanced" core works with the App's existing launch/config logic.
            val mappedConsole = CoreMapping.getConsoleForCore(id)
            val mappedName = if (CoreMapping.isCoreSupported(id)) CoreMapping.getCoreDisplayName(id) else null
            
            // Build rigid system list for backend logic
            val systemsList = mutableListOf<String>()
            if (mappedConsole != null) {
                systemsList.add(mappedConsole)
            } else if (systemName != "Unknown System") {
                // FALLBACK: Fuzzy Match against all known Console Keys
                // e.g. Core says "Super Nintendo", Key is "Nintendo - Super Nintendo..." -> EndsWith Match!
                val bestMatch = CoreMapping.getConsoleNames().find { key -> 
                    key.endsWith(systemName, ignoreCase = true) || key.contains(systemName, ignoreCase = true)
                }
                if (bestMatch != null) {
                    systemsList.add(bestMatch)
                }
            }
            
            // Add raw info system name as fallback/auxiliary
            if (systemName != "Unknown System" && !systemsList.contains(systemName)) {
                systemsList.add(systemName)
            }
            
            // MANUAL OVERRIDE: Force Arcade Tag for MAME/FBNeo to ensure visibility in filtered lists
            if (id.contains("mame") || id.contains("fbneo")) {
                if (!systemsList.any { it.contains("Arcade", ignoreCase = true) }) {
                   systemsList.add("Arcade")
                }
            }
            
            val coreFile = File(coresPath, "${id}_libretro_android.so")
            
            // Check for Legacy (Year suffix) e.g. "Snes9x 2010" or "MAME 2003"
            // Regex matches 4 digits at end of string or separated by space/underscore
            val yearRegex = Regex(".*[ _](199\\d|20\\d\\d).*")
            val isLegacy = yearRegex.matches(displayName) || yearRegex.matches(id)
            
            CoreInfo(
                id = id,
                displayName = mappedName ?: displayName, // Prefer internal name if available for consistency
                description = systemName, // Clean description (System only) matching Recommended tab style
                systems = systemsList,    // Updated to include mappedConsole
                fileName = entry.filename,
                downloadUrl = "$BUILDBOT_BASE/${entry.filename}",
                installed = installedCores.contains(id),
                localVersion = if (coreFile.exists()) coreFile.lastModified() else 0L,
                systemName = systemName,
                manufacturer = manufacturer,
                category = category,
                isLegacy = isLegacy,
                coreName = coreName
            )
        }.sortedWith(compareBy({ it.manufacturer }, { it.systemName }, { it.displayName }))
    }
    
    /**
     * Get list of installed core IDs
     */
    private fun getInstalledCoreIds(context: Context): Set<String> {
        val coresPath = getCoresPath(context)
        val coresDir = File(coresPath)
        
        if (!coresDir.exists()) {
            return emptySet()
        }
        
        return coresDir.listFiles()
            ?.filter { it.name.endsWith(".so") }
            ?.map { 
                // Handle both "core_libretro_android.so" and just "core.so" or other variations
                var name = it.name.removeSuffix(".so")
                if (name.endsWith("_libretro_android")) {
                    name = name.removeSuffix("_libretro_android")
                }
                name
            }
            ?.toSet() ?: emptySet()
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
                    
                    Log.d(TAG, "Core extracted: ${outputFile.absolutePath}")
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
     */
    fun deleteCore(context: Context, coreInfo: CoreInfo): Boolean {
        return try {
            val coresPath = getCoresPath(context)
            val coreFile = File(coresPath, "${coreInfo.id}_libretro_android.so")
            
            if (coreFile.exists()) {
                val deleted = coreFile.delete()
                if (deleted) {
                    Log.d(TAG, "Core deleted: ${coreInfo.id}")
                }
                deleted
            } else {
                Log.w(TAG, "Core file not found: ${coreFile.absolutePath}")
                false
            }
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

    /**
     * Efficiently get all INSTALLED cores with detailed metadata from .info files.
     * Suitable for UI Spinners (Offline safe).
     */
    suspend fun getLocalDetailedCores(context: Context): List<CoreInfo> = withContext(Dispatchers.IO) {
        val installedIds = getInstalledCoreIds(context)
        val coresPath = getCoresPath(context)
        
        installedIds.map { id ->
            // Fix: Pass the expected .so name to CoreInfoHelper
            val simSoName = "${id}_libretro_android.so"
            val infoFile = CoreInfoHelper.getInfoFile(context, simSoName)
            val infoMap = if (infoFile != null) CoreInfoHelper.parseInfoFile(infoFile) else emptyMap()
            
            // Pretty Name Fallback
            val prettyId = id.replace("_", " ").split(" ").joinToString(" ") { it.replaceFirstChar { char -> char.uppercase() } }
            
            val displayName = infoMap["display_name"] ?: prettyId
            val systemName = infoMap["systemname"] ?: "Unknown System"
            val manufacturer = infoMap["manufacturer"] ?: "Various"
            val coreName = infoMap["corename"] ?: displayName
            
            // Critical: System Mapping Logic (Shared with getAdvancedCores)
            val mappedConsole = CoreMapping.getConsoleForCore(id)
            val mappedName = if (CoreMapping.isCoreSupported(id)) CoreMapping.getCoreDisplayName(id) else null
            
            val systemsList = mutableListOf<String>()
            if (mappedConsole != null) {
                systemsList.add(mappedConsole)
            } else if (systemName != "Unknown System") {
                // FALLBACK: Fuzzy Match against all known Console Keys
                // e.g. Core says "Super Nintendo", Key is "Nintendo - Super Nintendo..." -> EndsWith Match!
                val bestMatch = CoreMapping.getConsoleNames().find { key -> 
                    key.endsWith(systemName, ignoreCase = true) || key.contains(systemName, ignoreCase = true)
                }
                if (bestMatch != null) {
                    systemsList.add(bestMatch)
                }
            }
            
            if (systemName != "Unknown System" && !systemsList.contains(systemName)) systemsList.add(systemName)
            
            val coreFile = File(coresPath, "${id}_libretro_android.so")
            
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
                coreName = coreName
            )
        }.sortedBy { it.displayName }
    }
}
