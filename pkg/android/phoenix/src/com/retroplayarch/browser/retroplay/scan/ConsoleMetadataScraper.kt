package com.retroplayarch.browser.retroplay.scan

import android.content.Context
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.db.RDBManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
                gameDao.updateGame(game.copy(
                    scanStatus = ScanStatus.FAILED.name, // Mark as "failed" but essentially skipped
                    enrichedAt = System.currentTimeMillis()
                ))
                failed++
                continue
            }

            try {
                // 4. Ensure RDB is loaded (O(1) after first load per system)
                val systemName = game.dbName.removeSuffix(".rdb")
                if (!loadedSystems.contains(systemName)) {
                    // forceReload=false ensures O(1) if already in RDBManager cache
                    RDBManager.loadSystem(context, systemName, forceReload = false) 
                    loadedSystems.add(systemName)
                }
                
                // 5. Lookup RDB with Path Hint for Region Scoring
                val rdbMetadata = RDBManager.getMetadata(
                    context, 
                    systemName,
                    game.label,
                    game.crc32,
                    hintPath = game.path
                )
                
                if (rdbMetadata == null) {
                    progressCallback(currentIndex, totalGames, game.label, "[--] Non trouvé: ${game.label}")
                    failed++
                    continue
                }
                
                // If we reach here, we have a match
                progressCallback(currentIndex, totalGames, game.label, "[OK] Matched: ${game.label}")
                
                // 6. Update entity with enriched metadata (Robust Mapping)
                fun getRdbValue(vararg keys: String): String {
                    for (key in keys) {
                        val value = rdbMetadata[key]
                        if (value != null) return value.toString().trim()
                    }
                    return ""
                }

                val playersCount = getRdbValue("Users", "users", "players", "Players")
                val released = getRdbValue("Release", "release", "Year", "releaseyear")
                val developer = getRdbValue("Developer", "developer")
                val publisher = getRdbValue("Publisher", "publisher")
                val genre = getRdbValue("Genre", "genre")
                val description = getRdbValue("Description", "description")

                val newLabel = rdbMetadata["name"]?.toString() ?: game.label
                
                // Audit Log: If fields are still empty, show what was available
                if (genre.isEmpty() || developer.isEmpty() || released.isEmpty()) {
                    val availableKeys = rdbMetadata.keys.joinToString(", ")
                    progressCallback(currentIndex, totalGames, newLabel, "[DEBUG] RDB Keys: $availableKeys")
                }
                
                val logMsg = if (newLabel != game.label) {
                    "Matched: $newLabel"
                } else if (genre.isNotEmpty() && game.genre.isEmpty()) {
                    "Enriched details for $newLabel"
                } else {
                    null
                }
                
                if (logMsg != null) {
                    progressCallback(currentIndex, totalGames, newLabel, logMsg)
                }

                val enrichedGame = game.copy(
                    label = newLabel,
                    genre = genre,
                    players = playersCount,
                    released = released,
                    developer = developer,
                    publisher = publisher,
                    description = description,
                    scanStatus = ScanStatus.ENRICHED.name,
                    enrichedAt = System.currentTimeMillis()
                )
                
                gameDao.updateGame(enrichedGame)
                enriched++
                
            } catch (e: Exception) {
                val errorMsg = "Error: ${e.message}"
                errors.add("${game.label}: ${e.message}")
                progressCallback(currentIndex, totalGames, game.label, errorMsg)
                
                gameDao.updateGame(game.copy(
                    scanStatus = ScanStatus.FAILED.name,
                    enrichedAt = System.currentTimeMillis()
                ))
                failed++
            }
        }
        
        EnrichmentResult(
            enriched = enriched,
            failed = failed,
            errors = errors,
            duration = System.currentTimeMillis() - startTime
        )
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
