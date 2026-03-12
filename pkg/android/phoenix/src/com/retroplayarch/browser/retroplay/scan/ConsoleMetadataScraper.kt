package com.retroplayarch.browser.retroplay.scan

import android.content.Context
import android.util.Log
import java.io.File
import com.retroplayarch.browser.retroplay.db.RomMetadataEntity
import com.retroplayarch.browser.retroplay.db.RDBManager
import com.retroplayarch.browser.retroplay.db.OpenVGDBManager
import com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.PrintWriter

/**
 * Console Metadata Scraper
 * 
 * Enriches ROM entries with metadata from RDB (priority) and OpenVGDB (fallback).
 * Only processes entries with scanStatus = DISCOVERED.
 * 
 * Part of LPL Decoupling - Phase 43.1
 */
object ConsoleMetadataScraper {
    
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
        
        val gameDao = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context).gameDao()
        
        // 1. Query games: Unified pass for DISCOVERED and FAILED, or ALL if forceRefresh
        val games = if (systemFilter != null) {
            if (forceRefresh) {
                gameDao.getGamesBySystemList(systemFilter)
            } else {
                gameDao.getBySystemAndStatus(systemFilter, ScanStatus.DISCOVERED.name) +
                gameDao.getBySystemAndStatus(systemFilter, ScanStatus.FAILED.name)
            }
        } else {
            if (forceRefresh) {
                gameDao.getAllGamesList()
            } else {
                gameDao.getByStatus(ScanStatus.DISCOVERED.name) +
                gameDao.getByStatus(ScanStatus.FAILED.name)
            }
        }
        
        val totalGames = games.size
        
        // 2. Session Cache: We only need to track loaded RDBs for efficiency within the loop
        val loadedSystems = mutableSetOf<String>()
        
        var currentIndex = 0
        for (game in games) {
            currentIndex++
            progressCallback(currentIndex, totalGames, game.label, null)
            
            // 3. Skip internal files (content_*.lpl)
            if (game.path.contains("content_") || game.path.endsWith(".lpl", ignoreCase = true)) {
                progressCallback(currentIndex, totalGames, game.label, "[SKIP] Ignoré: ${game.path.substringAfterLast('/')}")
                enrichmentLog.add("[SKIP] Internal/Playlist: ${game.label} (${game.path})")
                gameDao.updateGame(game.copy(
                    scanStatus = ScanStatus.FAILED.name, // Mark as "failed" but essentially skipped
                    enrichedAt = System.currentTimeMillis()
                ))
                failed++
                continue
            }

            try {
                var metadataToUse: Map<String, *>? = null
                var source = ""

                // --- PHASE 118: PERSEVERANCE FLOW ---
                
                // 1. Ensure MD5 exists (Legacy entries might need recalculation)
                // PHOENIX: Skip MD5 calculation for Arcade (MAME/FBNeo) because it's slow and the filename/labels are better keys.
                val isArcade = game.system.contains("MAME", ignoreCase = true) || 
                               game.system.contains("FBNeo", ignoreCase = true) ||
                               game.system.contains("FinalBurn", ignoreCase = true) ||
                               game.system.contains("Arcade", ignoreCase = true)

                var currentMd5 = game.md5
                if (!isArcade && currentMd5.isEmpty()) {
                    progressCallback(currentIndex, totalGames, game.label, "[--] Hachage MD5: ${game.label}")
                    currentMd5 = RomDiscoveryScanner.calculateMd5(File(game.path))
                    if (currentMd5.isNotEmpty()) {
                        gameDao.updateGame(game.copy(md5 = currentMd5))
                    }
                }

                // 2. Local Perseverance Cache Check
                if (currentMd5.isNotEmpty()) {
                    val cached = gameDao.getRomByHash(currentMd5)
                    if (cached != null) {
                        metadataToUse = mapOf(
                            "name" to cached.titre,
                            "developer" to cached.developpeur,
                            "publisher" to cached.editeur,
                            "releaseDate" to cached.dateSortie,
                            "genre" to cached.genre,
                            "description" to cached.synopsis
                        )
                        source = "[OK/CACHE]"
                    }
                }

                // 3. ScreenScraper MD5 Lookup (if no cache)
                if (metadataToUse == null && currentMd5.isNotEmpty()) {
                    progressCallback(currentIndex, totalGames, game.label, "[--] Essai ScreenScraper (MD5): ${game.label}")
                    val ssMetadata = ScreenScraperManager.getMetadata(
                        context, game.path, game.label, game.crc, currentMd5, game.system
                    )
                    if (ssMetadata != null) {
                        metadataToUse = ssMetadata
                        source = "[OK/ScreenScraper]"
                        
                        // Save to Perseverance Cache
                        gameDao.insertRomMetadata(RomMetadataEntity(
                            md5 = currentMd5,
                            titre = ssMetadata["name"],
                            developpeur = ssMetadata["developer"],
                            editeur = ssMetadata["publisher"],
                            dateSortie = ssMetadata["releaseDate"],
                            genre = ssMetadata["genre"],
                            synopsis = ssMetadata["description"],
                            systemeId = 0 // Optional
                        ))
                    }
                }

                // 4. Legacy Fallbacks (RDB / Gamelist / VGDB)
                if (metadataToUse == null) {
                    val systemName = game.dbName.removeSuffix(".rdb")
                    if (!loadedSystems.contains(systemName)) {
                        RDBManager.loadSystem(context, systemName, forceReload = false) 
                        loadedSystems.add(systemName)
                    }
                    
                    val rdbMetadata = RDBManager.getMetadata(systemName, game.label, game.crc, hintPath = game.path)
                    if (rdbMetadata != null) {
                        metadataToUse = rdbMetadata
                        source = "[OK/RDB]"
                    }
                }

                if (metadataToUse == null) {
                    OpenVGDBManager.ensureLoaded(context)
                    metadataToUse = OpenVGDBManager.getMetadataByCrc(game.crc)
                        ?: OpenVGDBManager.getMetadataByName(game.label, game.path, strict = false)
                    source = "[OK/VGDB]"
                }
                
                val finalMetadata = metadataToUse
                if (finalMetadata != null) {
                    enrichFromMetadata(gameDao, game, finalMetadata)
                    progressCallback(currentIndex, totalGames, game.label, "$source Matched: ${game.label}")
                    enrichmentLog.add("$source Matched: ${game.label} -> ${finalMetadata["name"] ?: ""}")
                    enriched++
                } else {
                    progressCallback(currentIndex, totalGames, game.label, "[--] Non trouvé: ${game.label}")
                    enrichmentLog.add("[FAIL] No match: ${game.label} (CRC: ${game.crc})")
                    failed++
                }
                
            } catch (e: Exception) {
                val errorMsg = "Error: ${e.message}"
                errors.add("${game.label}: ${e.message}")
                progressCallback(currentIndex, totalGames, game.label, errorMsg)
                enrichmentLog.add("[ERROR] ${game.label}: ${e.message}")
                
                gameDao.updateGame(game.copy(
                    scanStatus = ScanStatus.FAILED.name,
                    enrichedAt = System.currentTimeMillis()
                ))
                failed++
            }
        }
        
        val result = EnrichmentResult(
            enriched = enriched,
            failed = failed,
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
        gameDao: com.retroplayarch.browser.retroplay.db.GameDao,
        game: com.retroplayarch.browser.retroplay.db.GameEntity,
        metadata: Map<String, *>
    ) {
        fun getValue(vararg keys: String): String {
            for (key in keys) {
                val value = metadata[key]
                if (value != null) return value.toString().trim()
            }
            return ""
        }

        val playersCount = getValue("Users", "users", "players", "Players")
        var releasedStr = getValue("Release", "release", "Year", "releaseyear", "releaseDate")
        // Handle VGDB date (YYYY-MM-DD or YYYY)
        if (releasedStr.length > 4) releasedStr = releasedStr.substring(0, 4)
        
        val developer = getValue("Developer", "developer")
        val publisher = getValue("Publisher", "publisher")
        var genre = getValue("Genre", "genre")
        val description = getValue("Description", "description")

        // PHOENIX: Tag Extraction Fallback
        if (genre.isEmpty()) {
            genre = extractTagsFromName(game.label) ?: extractTagsFromName(game.path) ?: ""
        }

        val enrichedGame = game.copy(
            // We NO LONGER overwrite the label with metadata["name"] to preserve Libretro Thumbnail matching!
            genre = genre.ifEmpty { game.genre },
            users = playersCount.ifEmpty { game.users },
            releaseyear = releasedStr.toIntOrNull() ?: game.releaseyear,
            developer = developer.ifEmpty { game.developer },
            publisher = publisher.ifEmpty { game.publisher },
            description = description.ifEmpty { game.description },
            scanStatus = ScanStatus.ENRICHED.name,
            enrichedAt = System.currentTimeMillis()
        )
        
        gameDao.updateGame(enrichedGame)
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
            gameDao.getBySystemAndStatus(systemFilter, ScanStatus.FAILED.name)
        } else {
            gameDao.getByStatus(ScanStatus.FAILED.name)
        }
        
        failedGames.forEach { game ->
            gameDao.updateGame(game.copy(scanStatus = ScanStatus.DISCOVERED.name))
        }
        
        // Re-run enrichment
        enrichGames(
            context = context,
            systemFilter = systemFilter,
            progressCallback = progressCallback
        )
    }
}
