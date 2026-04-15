package com.retroplayarch.browser.retroplay.scan

import android.content.Context
import android.util.Log
import java.io.File
import com.retroplayarch.browser.retroplay.db.RomMetadataEntity
import com.retroplayarch.browser.retroplay.db.RDBManager
import com.retroplayarch.browser.retroplay.db.OpenVGDBManager
import com.retroplayarch.browser.retroplay.db.ArcadeMappingManager
import com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager
import java.io.PrintWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Console Metadata Scraper
 * 
 * Enriches ROM entries with metadata from RDB (priority) and OpenVGDB (fallback).
 * Only processes entries with localStatus = DISCOVERED.
 * 
 * Part of PHOENIX V6 - Database Split
 */
object ConsoleMetadataScraper {
    
    private const val TAG = "MetadataScraper"
    
    data class EnrichmentResult(
        val enriched: Int,
        val failed: Int,
        val errors: List<String>,
        val duration: Long
    )
    
    private val enrichmentLog = mutableListOf<String>()
    
    /**
     * Enrich discovered ROMs with metadata
     * 
     * @param context Android context
     * @param systemFilter Optional system filter (null = all systems)
     * @param progressCallback Progress updates (current, total, currentGame, logMessage)
     * @return Enrichment result with statistics
     */
    suspend fun enrichGames(
        context: Context,
        systemFilter: String? = null,
        forceRefresh: Boolean = false,
        progressCallback: (current: Int, total: Int, currentGame: String, logMessage: String?) -> Unit = { _, _, _, _ -> }
    ): EnrichmentResult = withContext(Dispatchers.IO) {
        
        val startTime = System.currentTimeMillis()
        val errors = mutableListOf<String>()
        var enriched = 0
        var failed = 0
        
        enrichmentLog.clear()
        enrichmentLog.add("--- Metadata Enrichment Session: ${java.util.Date()} ---")
        enrichmentLog.add("Filter: ${systemFilter ?: "All Systems"}")
        enrichmentLog.add("Force Refresh: $forceRefresh")
        enrichmentLog.add("--------------------------------------------------")
        
        // PHOENIX V142: Clear global cache if forcing enrichment to ensure UI updates
        if (forceRefresh) {
            com.retroplayarch.browser.retroplay.GameDataManager.clearCache()
        }
        
        val gameDao = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context).gameDao()
        
        // 1. Query games: DISCOVERED by default, ALL if forceRefresh
        // 1. Query games: DISCOVERED by default, ALL if forceRefresh
        val allGames = if (forceRefresh) {
            gameDao.getAllGamesList()
        } else {
            gameDao.getByLocalStatus(com.retroplayarch.browser.retroplay.scan.LocalStatus.DISCOVERED.name)
        }

        val games = when (systemFilter) {
            null, "ALL_SYSTEMS" -> allGames
            "ALL_CONSOLES" -> allGames.filter { !isArcadeSystem(it.system) }
            "ALL_ARCADES" -> allGames.filter { isArcadeSystem(it.system) }
            else -> allGames.filter { it.system == systemFilter }
        }
        
        val totalGames = games.size
        // PHOENIX: Concurrent enrichment logic
        val enrichmentSemaphore = Semaphore(4) // PHOENIX V42 STABILITY: Limited to 4 slots to prevent OOM
        val sharedIndex = AtomicInteger(0)
        val enrichedCount = AtomicInteger(0)
        val failedCount = AtomicInteger(0)
        
        
        // 2. Session Cache
        val loadedSystems = java.util.Collections.synchronizedSet(mutableSetOf<String>())
        
        coroutineScope {
            games.map { game ->
                async {
                    enrichmentSemaphore.withPermit {
                        val currentIndex = sharedIndex.incrementAndGet()
                        progressCallback(currentIndex, totalGames, game.label, null)
                        
                        // 3. Skip internal files
                        if (game.path.contains("content_") || game.path.endsWith(".lpl", ignoreCase = true)) {
                            gameDao.updateGame(game.copy(
                                localStatus = com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED.name,
                                enrichedAt = System.currentTimeMillis()
                            ))
                            failedCount.incrementAndGet()
                            return@withPermit
                        }

                            try {
                                val mergedMetadata = mutableMapOf<String, Any>()
                                var sourceFound = false
                                var source = ""

                                // 1. Validation
                                val romFile = File(game.path)
                                if (!romFile.exists()) {
                                    failedCount.incrementAndGet()
                                    return@withPermit
                                }

                                val isArcade = isArcadeSystem(game.system)
                                
                                // 2. MD5 (CRITICAL: Identification source for EVERYTHING in libretrodb.sqlite)
                                var currentMd5 = game.md5
                                if (currentMd5.isEmpty() || forceRefresh) {
                                    currentMd5 = PhoenixScannerUtils.calculateMd5(romFile)
                                    if (currentMd5.isNotEmpty() && currentMd5 != game.md5) {
                                        gameDao.updateGame(game.copy(md5 = currentMd5))
                                    }
                                }

                                // 3. PHOENIX: Local Cache Check
                                if (currentMd5.isNotEmpty() && !forceRefresh) {
                                    val cached = gameDao.getRomByHash(currentMd5)
                                    if (cached != null) {
                                        mergedMetadata["name"] = cached.titre ?: ""
                                        mergedMetadata["developer"] = cached.developpeur ?: ""
                                        mergedMetadata["genre"] = cached.genre ?: ""
                                        mergedMetadata["description"] = cached.synopsis ?: ""
                                        sourceFound = true
                                    }
                                }

                                // 4. PHOENIX V4.2: Multi-Source Fusion Pipeline
                                
                                // A. RDB/SQLite Lookup (Priority #1 for Official Title)
                                val systemName = game.dbName.removeSuffix(".rdb")
                                if (!loadedSystems.contains(systemName)) {
                                    RDBManager.loadSystem(context, systemName, forceReload = false) 
                                    loadedSystems.add(systemName)
                                }
                                
                                var rdbMetadata = RDBManager.getMetadata(context, systemName, game.label, md5 = currentMd5, hintPath = game.path)
                                 
                                 // PHOENIX: System Recovery Safety Net
                                 // If lookup fails using the playlist name (e.g. "Favorites"), try identifying from path!
                                 if (rdbMetadata == null && game.path.isNotEmpty()) {
                                     val identified = com.retroplayarch.browser.retroplay.PlaylistManager.identifySystemFromPath(game.path)
                                     if (identified != null && identified.name != systemName) {
                                         RDBManager.loadSystem(context, identified.name, forceReload = false)
                                         rdbMetadata = RDBManager.getMetadata(context, identified.name, game.label, md5 = currentMd5, hintPath = game.path)
                                     }
                                 }

                                 if (rdbMetadata != null) {
                                    mergedMetadata.putAll(rdbMetadata)
                                    // PHOENIX V4.4: If RDB has baked 'users' (players), use it
                                    if (rdbMetadata.containsKey("users")) {
                                        mergedMetadata["players"] = rdbMetadata["users"]?.toString() ?: ""
                                    }
                                    source = if (systemName.contains("HBMAME", ignoreCase = true)) "[OK/HACK]" else "[OK/RDB]"
                                    sourceFound = true
                                } else if (isArcade) {
                                    // Parent-Matching Fallback for Arcade Clones
                                    val parentName = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getParentRomName(game.path)
                                    if (parentName != null) {
                                        val parentMetadata = RDBManager.getMetadata(context, systemName, parentName, md5 = "", hintPath = "$parentName.zip")
                                        if (parentMetadata != null) {
                                            mergedMetadata.putAll(parentMetadata)
                                            source = "[OK/PARENT]"
                                            sourceFound = true
                                        }
                                    }
                                }

                                // B. Arcade Mapping (Source of Truth for Player Count & Hardware)
                                if (isArcade) {
                                    val romName = java.io.File(game.path).nameWithoutExtension
                                    com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.ensureLoaded(context)
                                    val arcadeEntry = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(romName)
                                    if (arcadeEntry != null) {
                                        // Merge into metadata (overwriting generic RDB devs with specific hardware)
                                        // Priority: Use baked RDB users if available, otherwise ArcadeMapping
                                        if (mergedMetadata["players"] == null || (mergedMetadata["players"] as? String).isNullOrEmpty()) {
                                            mergedMetadata["players"] = arcadeEntry.players.toString()
                                        }
                                        mergedMetadata["arcadeButtons"] = arcadeEntry.count.toString()
                                        mergedMetadata["orientation"] = arcadeEntry.orientation ?: ""
                                        if (mergedMetadata["name"] == null) mergedMetadata["name"] = arcadeEntry.name ?: ""
                                        
                                        // PHOENIX: Hardware Resolution (Injecting into Developer field)
                                        val hardware = com.retroplayarch.browser.retroplay.util.ArcadeHardwareResolver.resolve(romName, arcadeEntry.manufacturer)
                                        if (hardware != null) mergedMetadata["developer"] = hardware
                                        
                                        // PHOENIX V42: Missing Arcade Mappings
                                        if (mergedMetadata["publisher"] == null || (mergedMetadata["publisher"] as? String).isNullOrEmpty()) {
                                            mergedMetadata["publisher"] = arcadeEntry.manufacturer ?: ""
                                        }
                                        if (mergedMetadata["year"] == null || (mergedMetadata["year"] as? String).isNullOrEmpty()) {
                                            mergedMetadata["year"] = arcadeEntry.year ?: ""
                                        }
                                        
                                        source = if (source.isEmpty()) "[OK/ARCADE]" else "$source+ARC"
                                        sourceFound = true
                                    }
                                }

                                // C. OpenVGDB (Source of Truth for Console Players & Description)
                                if (!isArcade || mergedMetadata["description"] == null) {
                                    OpenVGDBManager.ensureLoaded(context)
                                    val vgdbMetadata = OpenVGDBManager.getMetadataByCrc(game.crc) 
                                        ?: OpenVGDBManager.getMetadataByMd5(currentMd5)
                                        ?: OpenVGDBManager.getMetadataByName(game.label, game.path)
                                    
                                    if (vgdbMetadata != null) {
                                        // Merge only missing or richer fields (don't overwrite RDB title)
                                        if (mergedMetadata["users"] == null) mergedMetadata["users"] = vgdbMetadata["users"] ?: ""
                                        if (mergedMetadata["description"] == null) mergedMetadata["description"] = vgdbMetadata["description"] ?: ""
                                        if (mergedMetadata["genre"] == null) mergedMetadata["genre"] = vgdbMetadata["genre"] ?: ""
                                        if (mergedMetadata["name"] == null) mergedMetadata["name"] = vgdbMetadata["name"] ?: ""
                                        
                                        // PHOENIX V42: Fix OpenVGDB Fallback gaps
                                        if (mergedMetadata["developer"] == null) mergedMetadata["developer"] = vgdbMetadata["developer"] ?: ""
                                        if (mergedMetadata["publisher"] == null) mergedMetadata["publisher"] = vgdbMetadata["publisher"] ?: ""
                                        if (mergedMetadata["releaseDate"] == null) mergedMetadata["releaseDate"] = vgdbMetadata["releaseDate"] ?: ""
                                        
                                        source = if (source.isEmpty()) "[OK/VGDB]" else "$source+VGDB"
                                        sourceFound = true
                                    }
                                }

                                 if (sourceFound) {
                                    enrichFromMetadata(context, gameDao, game, mergedMetadata)
                                    val msg = "$source Matched: ${game.label} -> ${mergedMetadata["name"] ?: ""}"
                                    enrichmentLog.add(msg)
                                    progressCallback(currentIndex, totalGames, game.label, msg)
                                    enrichedCount.incrementAndGet()
                                } else {
                                    val msg = "[FAIL] No match found: ${game.label}"
                                    enrichmentLog.add(msg)
                                    progressCallback(currentIndex, totalGames, game.label, msg)
                                    gameDao.updateGame(game.copy(
                                        localStatus = com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED.name,
                                        enrichedAt = System.currentTimeMillis()
                                    ))
                                    failedCount.incrementAndGet()
                                }
                            
                            } catch (e: Exception) {
                            errors.add("${game.label}: ${e.message}")
                            val msg = "[ERROR] ${game.label}: ${e.message}"
                            enrichmentLog.add(msg)
                            progressCallback(currentIndex, totalGames, game.label, msg)
                            gameDao.updateGame(game.copy(
                                localStatus = com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED.name,
                                enrichedAt = System.currentTimeMillis()
                            ))
                            failedCount.incrementAndGet()
                        }
                    }
                }
            }
        }.forEach { it.await() }
        
        val result = EnrichmentResult(
            enriched = enrichedCount.get(),
            failed = failedCount.get(),
            errors = errors,
            duration = System.currentTimeMillis() - startTime
        )

        enrichmentLog.add("--------------------------------------------------")
        enrichmentLog.add("Session Summary:")
        enrichmentLog.add("Total Processed: $totalGames")
        enrichmentLog.add("Enriched: $enriched")
        enrichmentLog.add("Failed/No Match: $failed")
        enrichmentLog.add("Duration: ${result.duration / 1000}s")
        
        saveEnrichmentLog(result)
        
        result
    }

    private fun saveEnrichmentLog(result: EnrichmentResult) {
        try {
            val logFile = File("/sdcard/retroplayarch/logs/last_enrichment.txt")
            logFile.parentFile?.mkdirs()
            
            PrintWriter(logFile.outputStream()).use { out ->
                enrichmentLog.forEach { out.println(it) }
                
                // PHOENIX: Added summary to the end of the log using the 'result' parameter
                out.println("\n--- FINAL SUMMARY ---")
                out.println("Enriched: ${result.enriched}")
                out.println("Failed: ${result.failed}")
                out.println("Errors: ${result.errors.size}")
                out.println("Duration: ${result.duration / 1000}s")
            }
            Log.i("MetadataScraper", "Saved enrichment log to: ${logFile.absolutePath}")
        } catch (e: Exception) {
            Log.e("MetadataScraper", "Failed to save enrichment log", e)
        }
    }

    private fun extractTagsFromName(name: String): String? {
        val n = name.uppercase()
        return when {
            n.contains("(UNL)") || n.contains("UNLICENSED") -> "Unlicensed"
            n.contains("(HACK)") || n.contains("[HACK]") || n.contains("(PD)") -> "Hack"
            n.contains("(DEMO)") || n.contains("(BETA)") || n.contains("(SAMPLE)") -> "Demo/Beta"
            n.contains("(PROTO)") || n.contains("PROTOTYPE") -> "Prototype"
            n.contains("(HOMEBREW)") || n.contains("[HOMEBREW]") -> "Homebrew"
            n.contains("(TRANSLATED)") || n.contains("[T-") -> "Translation"
            else -> null
        }
    }

    private suspend fun enrichFromMetadata(
        context: Context,
        gameDao: com.retroplayarch.browser.retroplay.db.GameDao,
        game: com.retroplayarch.browser.retroplay.db.GameEntity,
        metadata: Map<String, *>
    ) {
        fun getValue(vararg keys: String): String {
            for (key in keys) {
                val value = metadata[key]
                if (value != null && value.toString().isNotEmpty()) return value.toString().trim()
            }
            return ""
        }

        // PHOENIX V4.2: Intelligent Merge
        // 1. RDB Title is the source of truth if provided
        val newName = getValue("name", "releaseTitleName").takeIf { it.isNotEmpty() } ?: game.name
        
        // 2. Year handling
        var releasedStr = getValue("Release", "release", "Year", "releaseyear", "releaseDate")
        releasedStr = Regex("\\d{4}").find(releasedStr)?.value ?: releasedStr
        if (releasedStr.length > 4) releasedStr = releasedStr.substring(0, 4)
        
        // 3. Developer/Publisher handling
        val rawDeveloper = getValue("Developer", "developer")
        val rawPublisher = getValue("Publisher", "publisher")
        
        // 4. Arcade Hardware Override
        val isArcade = isArcadeSystem(game.system)
        val romBaseName = java.io.File(game.path).nameWithoutExtension
        val hardware = com.retroplayarch.browser.retroplay.util.ArcadeHardwareResolver.resolve(romBaseName, rawPublisher)
        
        val developer = if (isArcade && hardware != null) hardware else rawDeveloper.takeIf { it.isNotEmpty() } ?: game.developer
        val publisher = if (isArcade && hardware != null) hardware else rawPublisher.takeIf { it.isNotEmpty() } ?: game.publisher

        // 5. Genre & Description (Merged from multiple sources)
        val genre = getValue("Genre", "genre").takeIf { it.isNotEmpty() } ?: game.genre
        val description = getValue("Description", "description").takeIf { it.isNotEmpty() } ?: game.description
        
        // 6. Players (CRITICAL FIX: Merged from ArcadeMapping or OpenVGDB)
        val playersSource = getValue("players", "users", "romUsers")
        val usersCount = playersSource.takeIf { it.isNotEmpty() } ?: game.users

        val enrichedGame = game.copy(
            name = newName,
            developer = developer,
            publisher = publisher,
            genre = genre,
            description = description,
            users = usersCount,
            releaseyear = releasedStr.toIntOrNull() ?: game.releaseyear.takeIf { it > 0 } ?: 0,
            localStatus = com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED.name,
            enrichedAt = System.currentTimeMillis()
        )

        // PHOENIX V16: Re-resolve media after enrichment
        val thumbnailsDir = com.retroplayarch.browser.retroplay.GameDataManager.getThumbnailsDirectory(context)
        val finalGame = com.retroplayarch.browser.retroplay.GameDataManager.resolveMediaPathsForEntity(enrichedGame, thumbnailsDir)
        
        gameDao.updateGame(finalGame)
    }
    
    /**
     * Retry enrichment for failed games
     * 
     * @param context Android context
     * @param systemFilter Optional system filter
     * @param progressCallback Progress updates
     * @return Enrichment result
     */
    suspend fun retryFailedGames(
        context: Context,
        systemFilter: String? = null,
        progressCallback: (current: Int, total: Int, currentGame: String, logMessage: String?) -> Unit = { _, _, _, _ -> }
    ): EnrichmentResult = withContext(Dispatchers.IO) {
        
        val gameDao = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context).gameDao()
        
        // Reset FAILED games to DISCOVERED
        val failedGames = if (systemFilter != null) {
            gameDao.getBySystemAndLocalStatus(systemFilter, com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED.name)
        } else {
            gameDao.getByLocalStatus(com.retroplayarch.browser.retroplay.scan.LocalStatus.FAILED.name)
        }
        
        failedGames.forEach { game ->
            gameDao.updateGame(game.copy(localStatus = com.retroplayarch.browser.retroplay.scan.LocalStatus.DISCOVERED.name))
        }
        
        // Re-run local enrichment
        enrichGames(
            context = context,
            systemFilter = systemFilter,
            progressCallback = progressCallback
        )
    }

    /**
     * PHOENIX V6: Phase 2 - Online Scrape via ScreenScraper
     */
    suspend fun scrapeOnline(
        context: Context,
        systemFilter: String? = null,
        forceAll: Boolean = false,
        progressCallback: (current: Int, total: Int, currentGame: String, logMessage: String?) -> Unit = { _, _, _, _ -> }
    ): EnrichmentResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val errors = mutableListOf<String>()
        val gameDao = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context).gameDao()
        
        // PHOENIX V142: Clear global cache if forcing online scraping to ensure UI updates
        if (forceAll) {
            com.retroplayarch.browser.retroplay.GameDataManager.clearCache()
        }
        
        val allGames = if (forceAll) {
            gameDao.getAllGamesList()
        } else {
            gameDao.getByRemoteStatus(com.retroplayarch.browser.retroplay.scan.RemoteStatus.NONE.name)
        }

        val games = when (systemFilter) {
            null, "ALL_SYSTEMS" -> allGames
            "ALL_CONSOLES" -> allGames.filter { !isArcadeSystem(it.system) }
            "ALL_ARCADES" -> allGames.filter { isArcadeSystem(it.system) }
            else -> allGames.filter { it.system == systemFilter }
        }.also { rawList ->
            Log.d("DEBUG_SCAN", "[PHOENIX] Starting Bulk ScreenScraper Task")
            Log.d("DEBUG_SCAN", "[PHOENIX] Query result size: ${rawList.size}")
        }.filter { 
            val file = java.io.File(it.path)
            val isRom = com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils.isRomFile(file)
            val exists = file.exists()
            Log.d("DEBUG_SCAN", "[PHOENIX] Filter check: ${it.path} -> isRom=$isRom, exists=$exists")
            isRom && exists
        }
        
        val totalGames = games.size
        Log.d("DEBUG_SCAN", "[PHOENIX] Final Scrape List: $totalGames games (was ${allGames.size})")
        val enrichmentSemaphore = Semaphore(1) // STRICT LIMIT: 1 thread for ScreenScraper
        val sharedIndex = AtomicInteger(0)
        val enrichedCount = AtomicInteger(0)
        val failedCount = AtomicInteger(0)
        
        coroutineScope {
            games.map { game ->
                async {
                    enrichmentSemaphore.withPermit {
                        val currentIndex = sharedIndex.incrementAndGet()
                        progressCallback(currentIndex, totalGames, game.label, null)
                        
                        try {
                            val romFile = File(game.path)
                            if (!romFile.exists()) {
                                failedCount.incrementAndGet()
                                return@withPermit
                            }

                            val result = com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getMetadata(
                                context = context,
                                romPath = game.path,
                                md5 = game.md5,
                                crc = game.crc,
                                systemName = game.system,
                                romLabel = game.label
                            )


                            if (result != null) {
                                // Update game with SS info
                                val updated = game.copy(
                                    name = (result["name"] ?: game.name) as String,
                                    description = (result["description"] ?: game.description) as String,
                                    genre = (result["genre"] ?: game.genre) as String,
                                    releaseyear = com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils.extractYear(result["releaseDate"] as? String).takeIf { it > 0 } ?: game.releaseyear,
                                    developer = (result["developer"] ?: game.developer) as String,
                                    publisher = (result["publisher"] ?: game.publisher) as String,
                                    users = (result["users"] ?: result["players"] ?: game.users) as String, // PHOENIX: Save Player Count (CONSISTENCY FIX)
                                    remoteStatus = com.retroplayarch.browser.retroplay.scan.RemoteStatus.SCRAPED.name,
                                    enrichedAt = System.currentTimeMillis()
                                )
                                gameDao.updateGame(updated)
                                enrichedCount.incrementAndGet()
                                
                                val msg = "[OK] ScreenScraper: ${game.label} -> ${result["name"] ?: "Match"}"
                                progressCallback(currentIndex, totalGames, game.label, msg)

                                // Cache for other variants
                                if (game.md5.isNotEmpty()) {
                                    gameDao.insertRomMetadata(RomMetadataEntity(
                                        md5 = game.md5,
                                        titre = result["name"] as? String,
                                        developpeur = result["developer"] as? String,
                                        editeur = result["publisher"] as? String,
                                        dateSortie = result["releaseDate"] as? String,
                                        genre = result["genre"] as? String,
                                        synopsis = result["description"] as? String,
                                        systemeId = (result["systemeId"] as? Int) ?: 0
                                    ))
                                }
                            } else {
                                val msg = "[FAIL] ScreenScraper: No match for ${game.label}"
                                progressCallback(currentIndex, totalGames, game.label, msg)
                                gameDao.updateGame(game.copy(remoteStatus = com.retroplayarch.browser.retroplay.scan.RemoteStatus.MISSING.name))
                                failedCount.incrementAndGet()
                            }
                        } catch (e: Exception) {
                            val msg = "[ERROR] ScreenScraper: ${game.label} : ${e.message}"
                            progressCallback(currentIndex, totalGames, game.label, msg)
                            gameDao.updateGame(game.copy(remoteStatus = com.retroplayarch.browser.retroplay.scan.RemoteStatus.FAILED.name))
                            failedCount.incrementAndGet()
                        }
                    }
                }
            }
        }.forEach { it.await() }

        EnrichmentResult(enrichedCount.get(), failedCount.get(), errors, System.currentTimeMillis() - startTime)
    }

    private fun isArcadeSystem(system: String): Boolean {
        // PHOENIX: Use official PlaylistManager for reliable identification of CPS-1, Neo Geo, etc.
        return com.retroplayarch.browser.retroplay.PlaylistManager.identifySystemFromPath(system)?.isArcade == true
    }
}
