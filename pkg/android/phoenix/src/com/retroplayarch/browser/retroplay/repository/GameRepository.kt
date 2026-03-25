package com.retroplayarch.browser.retroplay.repository

import android.content.Context
import com.retroplayarch.browser.retroplay.db.GameDatabase
import com.retroplayarch.browser.retroplay.db.GameEntity
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.PlaylistManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce

/**
 * GameRepository - Handles all Room Database operations for Phoenix.
 * Extracted from GameDataManager (Phase 1 Refactor).
 */
class GameRepository(private val context: Context) {

    private val database = GameDatabase.getDatabase(context)
    private val dao = database.gameDao()

    companion object {
        const val ARCADE_THRESHOLD = 14
        val MAJOR_BRANDS = setOf(
            "Capcom", "Sega", "Konami", "Namco", "SNK", "Taito", "Data East", "Irem", 
            "Technos", "Atari", "Midway", "Cave", "Psikyo", "Banpresto", "Jaleco", "Visco",
            "Nintendo", "Sony", "Microsoft", "NEC", "Panasonic", "Bandai", "Williams",
            "Bally", "Gottlieb", "Exidy", "Universal", "Nichibutsu", "Toaplan", "Seibu",
            "Raizing", "Eighting", "Mitchell", "Tecmo", "Kaneko", "Sammy", "IGS", "Seta",
            "Epyx", "Nihon Bussan", "NMK", "UPL", "Valadon", "Stern", "Zaccaria", "Gaelco",
            "Comad", "Afega", "Aruze", "Video System", "Alpha Denshi"
        )
        val MANUFACTURER_NORM = mapOf(
            "Taito Corporation" to "Taito",
            "Taito Corporation Japan" to "Taito",
            "Taito America Corporation" to "Taito",
            "Data East Corporation" to "Data East",
            "Data East USA" to "Data East",
            "Technos Japan" to "Technos",
            "Atari Games" to "Atari",
            "Bally Midway" to "Midway",
            "Sega / Westone" to "Sega",
            "Sanritsu / Sega" to "Sega",
            "Coreland / Sega" to "Sega",
            "Alpha Denshi Co." to "Alpha Denshi",
            "Video System Co." to "Video System"
        )

        fun getNormalizedManufacturer(rawName: String): String {
            if (rawName.isEmpty()) return ""
            var normName = MANUFACTURER_NORM[rawName] ?: rawName
            MAJOR_BRANDS.find { brand -> 
                normName.equals(brand, ignoreCase = true) || normName.startsWith(brand, ignoreCase = true) 
            }?.let { foundBrand -> normName = foundBrand }
            return normName
        }
    }

    suspend fun getRandomGame(): GameEntity? = withContext(Dispatchers.IO) {
        dao.getRandomGame()
    }

    suspend fun getTotalGamesCount(): Int = withContext(Dispatchers.IO) {
        dao.getTotalGamesCount()
    }

    suspend fun getTotalRuntimeSeconds(): Long = withContext(Dispatchers.IO) {
        dao.getTotalRuntimeSeconds() ?: 0L
    }

    suspend fun getTotalPlayCount(): Int = withContext(Dispatchers.IO) {
        dao.getTotalPlayCount() ?: 0
    }

    suspend fun getDistinctGenres(playlist: String): List<String> = withContext(Dispatchers.IO) {
        dao.getDistinctGenresByPlaylist(playlist)
    }

    suspend fun getDistinctYears(playlist: String): List<Int> = withContext(Dispatchers.IO) {
        dao.getDistinctYearsByPlaylist(playlist)
    }

    fun getPlaylistFlow(playlistName: String): Flow<List<GameItem>> {
        return dao.getGamesByPlaylist(playlistName).map { entities ->
            entities.map { convertToGameItem(it) }
        }
    }

    @OptIn(FlowPreview::class)
    fun getCategoryFlow(category: String, isFavorite: Boolean = false, isHistory: Boolean = false): Flow<List<GameItem>> {
        return dao.getAllGames()
            .debounce(500L)
            .map { allEntries ->
                allEntries.filter { game ->
                    when {
                        isFavorite -> game.isFavorite && (if (category == "CONSOLE") game.systemCategory == "CONSOLE" else game.systemCategory.startsWith("ARCADE"))
                        isHistory -> game.lastPlayed.isNotEmpty() && (if (category == "CONSOLE") game.systemCategory == "CONSOLE" else game.systemCategory.startsWith("ARCADE"))
                        else -> game.systemCategory == category
                    }
                }.map { convertToGameItem(it) }
            }
    }

    suspend fun getGameByPath(path: String): GameEntity? = withContext(Dispatchers.IO) {
        dao.getGameByPath(path.replace("\\", "/"))
    }

    suspend fun updateGame(entity: GameEntity) = withContext(Dispatchers.IO) {
        dao.updateGame(entity)
    }

    suspend fun deleteGameByPath(path: String) = withContext(Dispatchers.IO) {
        dao.deleteGameByPath(path)
    }

    suspend fun trackGameLaunch(gamePath: String) = withContext(Dispatchers.IO) {
        val game = dao.getGameByPath(gamePath) ?: return@withContext
        val updatedGame = game.copy(
            lastPlayed = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()),
            playCount = game.playCount + 1
        )
        dao.updateGame(updatedGame)
    }

    suspend fun updateFavoriteStatus(gamePath: String, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        dao.updateFavoriteStatus(gamePath, isFavorite)
    }

    // Helper to bridge to GameItem if needed (legacy compatibility)
    private fun convertToGameItem(entity: GameEntity): GameItem {
        // Implementation of conversion logic (previously in GameDataManager)
        // Note: For now, I'm assuming GameDataManager.convertToGameItem is accessible or will be moved.
        // In a real refactor, we would move the Mapper logic to a dedicated class.
        return com.retroplayarch.browser.retroplay.GameDataManager.convertToGameItem(entity)
    }
}
