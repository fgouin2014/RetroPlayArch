package com.retroplayarch.browser.retroplay.scan

import android.content.Context
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.db.OpenVGDBManager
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
     * @param progressCallback Progress updates (current, total, currentGame)
     * @return Enrichment result with statistics
     */
    suspend fun enrichGames(
        context: Context,
        systemFilter: String? = null,
        progressCallback: (current: Int, total: Int, currentGame: String) -> Unit = { _, _, _ -> }
    ): EnrichmentResult = withContext(Dispatchers.IO) {
        
        val startTime = System.currentTimeMillis()
        val errors = mutableListOf<String>()
        var enriched = 0
        var failed = 0
        
        val gameDao = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context).gameDao()
        
        // 1. Query: DISCOVERED games only
        val games = if (systemFilter != null) {
            gameDao.getBySystemAndStatus(systemFilter, ScanStatus.DISCOVERED.name)
        } else {
            gameDao.getByStatus(ScanStatus.DISCOVERED.name)
        }
        
        val totalGames = games.size
        
        games.forEachIndexed { index, game ->
            progressCallback(index + 1, totalGames, game.label)
            
            try {
                // 2. Lookup RDB (priority)
                val rdbMetadata = RDBManager.getMetadata(
                    context, 
                    game.dbName.removeSuffix(".rdb"), // Extract system name from dbName
                    game.label,
                    game.crc32
                )
                
                // 3. Lookup OpenVGDB (fallback for description only)
                val description = (rdbMetadata?.get("description") as? String)
                    ?: (OpenVGDBManager.getMetadataByName(game.label, game.path)?.get("description") as? String)
                    ?: ""
                
                // 4. Update entity with enriched metadata
                val enrichedGame = game.copy(
                    genre = (rdbMetadata?.get("genre") as? String) ?: "",
                    players = (rdbMetadata?.get("users") as? String) ?: "",
                    released = (rdbMetadata?.get("releaseyear") as? String) ?: "",
                    developer = (rdbMetadata?.get("developer") as? String) ?: "",
                    publisher = (rdbMetadata?.get("publisher") as? String) ?: "",
                    description = description,
                    scanStatus = ScanStatus.ENRICHED.name,
                    enrichedAt = System.currentTimeMillis()
                )
                
                gameDao.updateGame(enrichedGame)
                enriched++
                
            } catch (e: Exception) {
                errors.add("${game.label}: ${e.message}")
                
                // Mark as FAILED but keep in DB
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
        progressCallback: (current: Int, total: Int, currentGame: String) -> Unit = { _, _, _ -> }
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
        enrichGames(context, systemFilter, progressCallback)
    }
}
