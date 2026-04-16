package com.retroplayarch.browser.retroplay

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import com.retroplayarch.browser.retroplay.ui.common.MediaStatus
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Modern Thumbnail Downloader for RetroArch assets
 * Downloads boxarts and screenshots from buildbot.libretro.com
 */
object ThumbnailDownloader {
    
    private const val TAG = "ThumbnailDownloader"
    
    // Official LibRetro thumbnail servers (matching RetroArch)
    private const val PRIMARY_URL = "https://thumbnails.libretro.com/"
    private const val FALLBACK_URL = "https://buildbot.libretro.com/assets/thumbnails/"
    
    // Memory cache for existing files to speed up verification (Phase 11.6)
    private val existingFilesCache = mutableMapOf<String, Set<String>>() 
    
    /**
     * Preloads all filenames for a system to avoid disk IO during batch sync
     */
    fun preloadSystemCache(baseDir: String, system: String) {
        val resolved = resolveLibretroSystemName(system)
        ThumbnailType.values().forEach { type ->
            val dir = File(baseDir, "$resolved/${type.folder}")
            val files = if (dir.exists()) {
                dir.list()?.map { it.removeSuffix(".png") }?.toSet() ?: emptySet()
            } else {
                emptySet()
            }
            existingFilesCache["$resolved/${type.folder}"] = files
        }
    }

    fun clearCache() {
        existingFilesCache.clear()
    }
    enum class ThumbnailType(val folder: String) {
        BOXART("Named_Boxarts"),
        SCREENSHOT("Named_Snaps"),
        TITLE("Named_Titles")
    }
    
    /**
     * Internal status for a specific file download attempt
     */
    private enum class InternalDownloadStatus {
        DOWNLOADED, // New file saved to disk
        SKIPPED,    // File already exists and overwrite is off
        FAILED      // Network error or file not found on server
    }
    
    /**
     * Result of a download operation
     */
    data class DownloadResult(
        val boxartDownloaded: Boolean = false,
        val screenshotDownloaded: Boolean = false,
        val titleDownloaded: Boolean = false,
        val error: String? = null,
        val newlyDownloaded: Boolean = false // Track if anything was actually downloaded from net
    ) {
        val hasAnyDownload: Boolean
            get() = boxartDownloaded || screenshotDownloaded || titleDownloaded

        fun isTypeDownloaded(type: ThumbnailType): Boolean = when(type) {
            ThumbnailType.BOXART -> boxartDownloaded
            ThumbnailType.SCREENSHOT -> screenshotDownloaded
            ThumbnailType.TITLE -> titleDownloaded
        }
    }
    
    /**
     * Console name to LibRetro playlist mapping
     */
    private val PLAYLIST_MAPPING = mapOf(
        // Nintendo
        "Nintendo - Game Boy" to "Nintendo - Game Boy",
        "Nintendo - Game Boy Color" to "Nintendo - Game Boy Color",
        "Nintendo - Game Boy Advance" to "Nintendo - Game Boy Advance",
        "Nintendo - Nintendo Entertainment System" to "Nintendo - Nintendo Entertainment System",
        "Nintendo - Super Nintendo Entertainment System" to "Nintendo - Super Nintendo Entertainment System",
        "Nintendo - Nintendo 64" to "Nintendo - Nintendo 64",
        "Nintendo - Nintendo DS" to "Nintendo - Nintendo DS",
        
        // Sega
        "Sega - Master System - Mark III" to "Sega - Master System - Mark III",
        "Sega - Mega Drive - Genesis" to "Sega - Mega Drive - Genesis",
        "Sega - Game Gear" to "Sega - Game Gear",
        "Sega - Saturn" to "Sega - Saturn",
        "Sega - Dreamcast" to "Sega - Dreamcast",
        
        // Sony
        "Sony - PlayStation" to "Sony - PlayStation",
        "PSX" to "Sony - PlayStation",
        "PS1" to "Sony - PlayStation",
        "Sony - PlayStation Portable" to "Sony - PlayStation Portable",
        "PSP" to "Sony - PlayStation Portable",
        
        // Atari
        "Atari - 2600" to "Atari - 2600",
        "Atari - 7800" to "Atari - 7800",
        "Atari - Lynx" to "Atari - Lynx",
        
        // Others
        "NEC - PC Engine - TurboGrafx 16" to "NEC - PC Engine - TurboGrafx 16",
        "NEC - PC Engine SuperGrafx" to "NEC - PC Engine SuperGrafx",
        "SNK - Neo Geo Pocket" to "SNK - Neo Geo Pocket",
        "SNK - Neo Geo Pocket Color" to "SNK - Neo Geo Pocket Color",
        "SNK - Neo Geo" to "SNK - Neo Geo",
        "Panasonic - 3DO" to "Panasonic - 3DO",
        "Sega - Mega-CD - Sega CD" to "Sega - Mega-CD - Sega CD",
        "Nintendo - Family Computer Disk System" to "Nintendo - Family Computer Disk System",
        "MAME" to "MAME",
        "MAME 2003" to "MAME",
        "MAME 2003 (0.78)" to "MAME",
        "MAME 2003-Plus" to "MAME",
        "MAME 2010" to "MAME",
        "Arcade" to "MAME",
        "FinalBurn Neo" to "FBNeo - Arcade Games",
        "FBNeo - Arcade Games" to "FBNeo - Arcade Games",
        "Neo Geo" to "SNK - Neo Geo",
        "Capcom - CPS1" to "Capcom - CP System I",
        "Capcom - CPS2" to "Capcom - CP System II",
        "Capcom - CPS3" to "Capcom - CP System III",
        "MAME Arcade (Current)" to "MAME",
        "Arcade (MAME/Arcade)" to "MAME",
        "Arcade (MAME)" to "MAME"
    )

    /**
     * Resolves a custom playlist/console name to a known LibRetro system name.
     * Uses fuzzy matching and regex to handle user-customized names.
     */
    fun resolveLibretroSystemName(input: String): String {
        // 1. Direct Mapping (highest priority)
        PLAYLIST_MAPPING[input]?.let { return it }

        val normalized = input.lowercase()

        // 2. MAME specific (PHOENIX: High Priority over generic 'Arcade')
        if (normalized.contains("mame") || normalized.contains("(mame/")) {
            return "MAME"
        }

        // 3. Arcade / FBNeo specific (FLAT STRUCTURE)
        val fbneoKeywords = listOf(
            "cps", "capcom", "konami", "cave", "irem", "data east", "technos", 
            "toaplan", "williams", "midway", "namco", "taito", 
            "nintendo vs", "nintendo playchoice", "pce", "pgm", "sega arcade", "sammy",
            "snk", "fbneo", "finalburn", "arcade", "various", "neo"
        )
        if (fbneoKeywords.any { normalized.contains(it) }) {
            return "FBNeo - Arcade Games"
        }

        // 4. Console prefixes
        if (normalized == "nes" || normalized == "nintendo" || (normalized.contains("nintendo") && normalized.contains("nes"))) return "Nintendo - Nintendo Entertainment System"
        if (normalized == "snes" || (normalized.contains("nintendo") && (normalized.contains("snes") || normalized.contains("super")))) return "Nintendo - Super Nintendo Entertainment System"
        if (normalized == "genesis" || normalized == "megadrive" || (normalized.contains("sega") && (normalized.contains("genesis") || normalized.contains("mega drive")))) return "Sega - Mega Drive - Genesis"
        if (normalized == "mastersystem" || (normalized.contains("sega") && normalized.contains("master system"))) return "Sega - Master System - Mark III"
        
        // 5. If no specific rule found, return input (might be a direct match on server)
        return input
    }
    
    /**
     * Downloads thumbnails for a single game
     * 
     * @param context Android context
     * @param consoleName Full console name (e.g., "Nintendo - Game Boy")
     * @param gameName Game name without extension
     * @param destinationDir Base directory for media files
     * @param types Set of thumbnail types to download
     * @param progressCallback Callback for progress updates
     * @return DownloadResult with success status
     */
    suspend fun downloadForGame(
        context: Context,
        consoleName: String,
        gameName: String,
        destinationDir: String,
        thumbnailsBaseDir: String, 
        types: Set<ThumbnailType> = setOf(ThumbnailType.BOXART, ThumbnailType.SCREENSHOT),
        fallbackGameName: String? = null,
        overrideName: String? = null, // PHOENIX V34
        overwrite: Boolean = false,
        progressCallback: (ThumbnailType, MediaStatus) -> Unit = { _, _ -> }
    ): DownloadResult = withContext(Dispatchers.IO) {
        
        // Use resolveLibretroSystemName as the primary resolver
        val playlist = resolveLibretroSystemName(consoleName)
        Log.i(TAG, "Syncing for Libretro System: $playlist")

        // PHOENIX: Bail early if no network — avoids silent timeouts and wasted retries
        if (!isNetworkAvailable(context)) {
            Log.w(TAG, "No network available — skipping download for $playlist")
            types.forEach { type -> progressCallback(type, MediaStatus.FAILED) }
            return@withContext DownloadResult(error = "Pas de connexion réseau")
        }
        
        // 1. Generate basic variants from ROM name and Label
        val variantsSet = mutableSetOf<String>()
        
        // HIGHEST PRIORITY: Explicit User Override (V34)
        if (!overrideName.isNullOrEmpty()) {
            variantsSet.add(overrideName)
        }


        variantsSet.add(gameName)
        if (fallbackGameName != null) variantsSet.add(fallbackGameName)
        
        val expandedVariants = variantsSet.flatMap { generateNameVariants(it, consoleName) }.toMutableSet()
        
        // 2. PHOENIX V7.9: Look up all official names in RDB as extra candidates
        // This solves the "Short Name -> Long Tagged Name" scraping issue by trying 
        // every variant existing in the official Libretro set.
        try {
            val baseName = fallbackGameName ?: gameName
            val isBios = baseName.contains("[BIOS]", ignoreCase = true) || baseName.contains("(BIOS)", ignoreCase = true)
            
            if (!isBios) {
                // Ensure RDB is loaded before lookup
                com.retroplayarch.browser.retroplay.db.RDBManager.loadSystem(context, consoleName)
                
                val officialCandidates = com.retroplayarch.browser.retroplay.db.RDBManager.getAllOfficialNames(consoleName, baseName)
                if (officialCandidates.isNotEmpty()) {
                    Log.i(TAG, "Added ${officialCandidates.size} official RDB variants for $gameName: ${officialCandidates.joinToString(", ")}")
                    expandedVariants.addAll(officialCandidates)
                }
            } else {
                Log.d(TAG, "Skipping RDB variants for BIOS file: $gameName")
            }
        } catch (e: Exception) {
            Log.w(TAG, "RDB variant lookup failed: ${e.message}")
        }
        
        val allVariants = expandedVariants.map { sanitizeGameName(it) }.distinct()
        
        var boxartDownloaded = false
        var screenshotDownloaded = false
        var titleDownloaded = false
        var anyNewDownload = false
        var lastError: String? = null
        
        suspend fun downloadType(type: ThumbnailType, typeName: String, variants: List<String>): Boolean {
            // 1. Memory-check in Destination Folder (O(1) Speed - Phase 11.6)
            if (!overwrite) {
                val cacheKey = "$playlist/${type.folder}"
                val cachedFiles = existingFilesCache[cacheKey]
                
                for (name in variants) {
                    val exists = if (cachedFiles != null) {
                        cachedFiles.contains(name)
                    } else {
                        File(destinationDir, "${type.folder}/$name.png").exists()
                    }
                    
                    if (exists) {
                        Log.i(TAG, "[SKIP] $playlist - Found local thumbnail: $name")
                        progressCallback(type, MediaStatus.PRESENT)
                        return true
                    }
                }
            }

            // 5. If we're here, we really need to try the network
            val baseFileName = sanitizeGameName(gameName)
            for (variant in variants) {
                val variantFile = File(destinationDir, "${type.folder}/$baseFileName.png")
                
                progressCallback(type, MediaStatus.DOWNLOADING)
                
                try {
                    val status = downloadThumbnail(playlist, variant, type, variantFile, overwrite)
                    if (status == InternalDownloadStatus.DOWNLOADED) {
                        Log.i(TAG, "Downloaded $typeName: $variant")
                        anyNewDownload = true
                        return true
                    } else if (status == InternalDownloadStatus.SKIPPED) {
                        return true
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Download failed for $typeName ($variant): ${e.message}")
                    lastError = e.message
                }
            }
            
            progressCallback(type, MediaStatus.FAILED)
            return false
        }
        
        // Download each requested type in parallel
        val boxartJob = if (ThumbnailType.BOXART in types) {
            async { downloadType(ThumbnailType.BOXART, "boxart", allVariants) }
        } else null
        
        val screenshotJob = if (ThumbnailType.SCREENSHOT in types) {
            async { downloadType(ThumbnailType.SCREENSHOT, "screenshot", allVariants) }
        } else null
        
        val titleJob = if (ThumbnailType.TITLE in types) {
             async { downloadType(ThumbnailType.TITLE, "title screen", allVariants) }
        } else null
        
        boxartDownloaded = boxartJob?.await() ?: false
        screenshotDownloaded = screenshotJob?.await() ?: false
        titleDownloaded = titleJob?.await() ?: false
        
        DownloadResult(
            boxartDownloaded = boxartDownloaded,
            screenshotDownloaded = screenshotDownloaded,
            titleDownloaded = titleDownloaded,
            error = if (!boxartDownloaded && !screenshotDownloaded && !titleDownloaded) lastError else null,
            newlyDownloaded = anyNewDownload
        )
    }

    fun generateNameVariants(name: String, consoleName: String? = null): List<String> {
        val variants = mutableSetOf<String>()
        variants.add(name) // 1. Original
        
        // 1.5 PHOENIX: Modern Normalization (Accents, Regions)
        val utils = com.retroplayarch.browser.retroplay.util.RomanNumeralUtils
        variants.add(utils.deAccent(name))

        // PHOENIX V7.9.6: Region Shorthands ((J) -> (Japan), (U) -> (USA), (E) -> (Europe))
        if (name.contains("(J)")) variants.add(name.replace("(J)", "(Japan)"))
        if (name.contains("(U)")) variants.add(name.replace("(U)", "(USA)"))
        if (name.contains("(E)")) variants.add(name.replace("(E)", "(Europe)"))
        
        // Vol. <-> Volume
        if (name.contains("Vol.", ignoreCase = true)) {
            variants.add(name.replace("Vol.", "Volume", ignoreCase = true))
        } else if (name.contains("Volume ", ignoreCase = true)) {
            variants.add(name.replace("Volume ", "Vol. ", ignoreCase = true))
        }

        // 1.8 PHOENIX: Aggressive Truncation (Short Name Matching)
        // We try variants truncated at the first '(' or '[' to broaden matches (RetroArch style)
        if (name.contains("(")) {
            variants.add(name.substringBefore("(").trim())
        }
        if (name.contains("[")) {
            variants.add(name.substringBefore("[").trim())
        }
        
        // PHOENIX V8.4: Combined Truncation for "Game (USA) [h]" -> "Game"
        if (name.contains("(") && name.contains("[")) {
            variants.add(name.substringBefore("(").substringBefore("[").trim())
        }

        // 1.9 PHOENIX: Handle Multi-Region tags before they are stripped by langRegex
        // e.g. "(USA, Australia)" -> "(USA)"
        val currentMulti = variants.toList()
        val regionRegex = Regex("\\((USA|Europe|Japan|World).*?,.*?\\)", RegexOption.IGNORE_CASE)
        currentMulti.forEach { v ->
            val match = regionRegex.find(v)
            if (match != null) {
                // Extract the first region, e.g., "USA"
                val firstRegion = match.groups[1]?.value ?: ""
                if (firstRegion.isNotEmpty()) {
                    variants.add(v.replace(match.value, "($firstRegion)"))
                }
            }
        }

        // 2. Regex-based Tag Stripping & Cleanup
        val revRegex = "\\s*\\(Rev\\s*\\d*\\)".toRegex(RegexOption.IGNORE_CASE)
        val betaRegex = "\\s*\\(Beta\\s*\\d*\\)".toRegex(RegexOption.IGNORE_CASE)
        val discRegex = "\\s*\\(Disc\\s*\\d*\\)".toRegex(RegexOption.IGNORE_CASE)
        val versionRegex = "\\s*\\(v[\\d\\.]+\\)".toRegex(RegexOption.IGNORE_CASE)
        val langRegex = "\\s*\\([^)]*,[^)]*\\)".toRegex()
        
        val currentList = variants.toList()
        currentList.forEach { v ->
            val clean = v.replace(revRegex, "")
                .replace(betaRegex, "")
                .replace(discRegex, "")
                .replace(versionRegex, "")
                .replace(langRegex, "")
                .trim()
            if (clean != v) variants.add(clean)
            
            // PHOENIX: Removed underscore-to-space transform (Libretro uses _ as primary delimiter)
            // val spaced = v.replace("_", " ")
            // if (spaced != v) variants.add(spaced)
        }

        // 4. PSP Specific: Try adding (Minis) suffix
        if (consoleName != null && (consoleName.contains("PlayStation Portable") || consoleName == "PSP")) {
             val cleanBase = name.replace(Regex("\\s*\\(.*?\\)"), "").trim()
             variants.add("$cleanBase (Minis)")
        }
        
        return variants.toList()
    }
    
    /**
     * Downloads thumbnails for all games in a console
     * 
     * @param context Android context
     * @param consoleName Full console name
     * @param games List of game names (without extension)
     * @param destinationDir Base directory for media files
     * @param types Set of thumbnail types to download
     * @param progressCallback Callback with (current, total, gameName)
     * @return Map of game names to their download results
     */
    suspend fun downloadForConsole(
        context: Context,
        consoleName: String,
        games: List<String>,
        destinationDir: String,
        thumbnailsBaseDir: String,
        types: Set<ThumbnailType> = setOf(ThumbnailType.BOXART, ThumbnailType.SCREENSHOT),
        overwrite: Boolean = false,
        progressCallback: (Int, Int, String) -> Unit = { _, _, _ -> }
    ): Map<String, DownloadResult> = withContext(Dispatchers.IO) {
        
        val results = mutableMapOf<String, DownloadResult>()
        val total = games.size
        
        games.forEachIndexed { index, gameName ->
            progressCallback(index + 1, total, gameName)
            
            val result = downloadForGame(
                context = context,
                consoleName = consoleName,
                gameName = gameName,
                destinationDir = destinationDir,
                thumbnailsBaseDir = thumbnailsBaseDir,
                types = types,
                overwrite = overwrite,
                progressCallback = { _, _ -> }
            )
            
            results[gameName] = result
        }
        
        results
    }
    
    /**
     * Downloads a single thumbnail file
     */
    private suspend fun downloadThumbnail(
        playlist: String,
        gameName: String,
        type: ThumbnailType,
        destinationFile: File,
        overwrite: Boolean = false
    ): InternalDownloadStatus = withContext(Dispatchers.IO) {
        
        // Create parent directory
        destinationFile.parentFile?.mkdirs()
        
        // If file already exists, check skipped upstream, but double check here just in case of race/direct calls
        if (!overwrite && destinationFile.exists()) {
            return@withContext InternalDownloadStatus.SKIPPED 
        }
        
        val sanitizedName = sanitizeGameName(gameName)
        val encodedName = URLEncoder.encode("$sanitizedName.png", "UTF-8").replace("+", "%20")
        val encodedPlaylist = URLEncoder.encode(playlist, "UTF-8").replace("+", "%20")
        
        // Try primary URL first
        val primaryUrl = "$PRIMARY_URL$encodedPlaylist/${type.folder}/$encodedName"
        if (tryDownload(primaryUrl, destinationFile)) {
            return@withContext InternalDownloadStatus.DOWNLOADED
        }
        
        // Fallback to alternative URL
        val fallbackUrl = "$FALLBACK_URL$encodedPlaylist/${type.folder}/$encodedName"
        if (tryDownload(fallbackUrl, destinationFile)) {
            return@withContext InternalDownloadStatus.DOWNLOADED
        }
        
        InternalDownloadStatus.FAILED
    }
    
    /**
     * Attempts to download from a URL
     */
    private fun tryDownload(url: String, destination: File): Boolean {
        var connection: HttpURLConnection? = null
        try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.requestMethod = "GET"
            
            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                Log.d(TAG, "Not found: $url ($responseCode)")
                return false
            }
            
            connection.inputStream.use { input ->
                FileOutputStream(destination).use { output ->
                    input.copyTo(output, bufferSize = 8192)
                }
            }
            
            Log.i(TAG, "Downloaded: ${destination.absolutePath}")
            
            
            return true
            
        } catch (e: Exception) {
            Log.w(TAG, "Download failed: $url - ${e.message}")
            destination.delete() // Clean up partial file
            return false
        } finally {
            connection?.disconnect()
        }
    }
    
    /**
     * Sanitizes a game name for URL usage
     * Matches RetroArch gfx_thumbnail_fill_content_img() line 120
     */
    private fun sanitizeGameName(name: String): String {
        // RetroArch sanitization: replace & * / : ` " < > ? \ | with _
        return name.replace("[&*/:`\"<>?\\\\|]".toRegex(), "_")
    }
    
    /**
     * Gets the playlist name for a console
     */
    fun getPlaylistName(consoleName: String): String? {
        return PLAYLIST_MAPPING[consoleName]
    }

    /**
     * Finds if any of the candidate paths actually exist on disk across custom and official folders.
     * PHOENIX V8.4: Improved with short-name matching (RetroArch style)
     */
    fun findExistingThumbnail(
        thumbnailsBaseDir: String,
        playlistName: String,
        gameName: String,
        label: String,
        type: ThumbnailType
    ): String? {
        val resolvedName = resolveLibretroSystemName(playlistName)
        val sysDir = "$thumbnailsBaseDir/$resolvedName"
        
        // Generate all variants (short name, de-accented, etc.)
        val sources = listOfNotNull(gameName.ifEmpty { null }, label.ifEmpty { null }).distinct()
        val allVariants = sources.flatMap { generateNameVariants(it, resolvedName) }.distinct()

        for (variant in allVariants) {
            val safeVariant = sanitizeGameName(variant)
            val path = "$sysDir/${type.folder}/$safeVariant.png"
            if (File(path).exists()) return path
        }
        
        return null
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        // PHOENIX: Absolute muzzle during startup to prevent Kumiho/ConnectivityManager Binder spam
        if (com.retroplayarch.playcore.RetroArchApplication.isStartupMuzzled()) {
            android.util.Log.d(TAG, "isNetworkAvailable: Muzzled (Startup Phase)")
            return false
        }

        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val activeNetwork = connectivityManager.getNetworkCapabilities(network) ?: return false
        return when {
            activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> true
            activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> true
            activeNetwork.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> true
            else -> false
        }
    }
}
