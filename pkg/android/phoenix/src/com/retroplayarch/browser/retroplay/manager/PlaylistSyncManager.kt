package com.retroplayarch.browser.retroplay.manager

import android.content.Context
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.PlaylistManager
import com.retroplayarch.browser.retroplay.repository.GameRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import android.os.Environment
import com.retroplayarch.browser.retroplay.ConfigFileHelper
import java.text.SimpleDateFormat
import java.util.*

/**
 * PlaylistSyncManager - Handles bi-directional sync between Room DB and RetroArch LPL files.
 * Extracted from GameDataManager (Phase 1 Refactor).
 */
class PlaylistSyncManager(private val context: Context, private val repository: GameRepository) {

    /**
     * Toggles favorite status in both DB and LPL.
     */
    suspend fun toggleFavorite(game: GameItem): Boolean = withContext(Dispatchers.IO) {
        val newStatus = !game.isFavorite
        
        // 1. Update DB
        repository.updateFavoriteStatus(game.path, newStatus)
        
        // 2. Update LPL for RetroArch compatibility
        PlaylistManager.toggleFavorite(
            context, game.path, game.label, game.corePath, 
            game.coreName, game.crc, game.dbName
        )
        
        newStatus
    }

    /**
     * Removes a game from history in both DB and LPL.
     */
    suspend fun removeFromHistory(gamePath: String) = withContext(Dispatchers.IO) {
        // 1. Update DB
        repository.clearHistory(gamePath)
        
        // 2. Update LPL for RetroArch compatibility
        PlaylistManager.removeFromHistory(context, gamePath)
    }

    /**
     * Batch sync all favorites from DB to content_favorites.lpl
     */
    suspend fun syncFavoritesToLpl() = withContext(Dispatchers.IO) {
        // Implementation logic from GameDataManager.syncFavorites
        // (Similar to the Toggle but for the whole list)
        // ...
    }

    /**
     * Export all games from DB to RetroArch-compatible .lpl files.
     */
    suspend fun syncAllPlaylistsToLpl() = withContext(Dispatchers.IO) {
        // Implementation logic from GameDataManager.syncAllPlaylistsToLpl
        // ...
    }
}
