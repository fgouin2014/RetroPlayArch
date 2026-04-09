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
        const val ARCADE_THRESHOLD = 18
        val MAJOR_BRANDS = setOf(
            "Capcom", "Sega", "Konami", "Namco", "SNK", "Taito", "Midway", "Cave", 
            "Nintendo", "Sony", "Microsoft", "NEC", "Atari",
            "Irem", "Technos", "Toaplan", "Data East", "Technos Japan",
            "Incredible Technologies", "Casino", "Nintendo Arcade", "IGS PGM",
            "Visco", "Nichibutsu", "Dynax", "Yun Sung", "Home Data", "ADK", "Video System",
            "Puzzle", "Sega NAOMI", "Sega MODEL 2", "Sega MODEL 3", "Sega ST-V",
            "Capcom CPS-1", "Capcom CPS-2", "Capcom CPS-3", "SNK Neo-Geo MVS",
            "Namco System 11/12", "Namco System 22",
            "Psikyo", "Atlus", "Banpresto", "Sunsoft", "Mitchell", "SETA", "Universal", "Williams",
            "UPL", "Orca", "Gazelle", "Leland", "Metro", "SunA", "Allumer", "Dooyong", "Athena", "SemiCom"
        )
        val MANUFACTURER_NORM = mapOf(
            "Taito Corporation" to "Taito",
            "Taito Corporation Japan" to "Taito",
            "Taito America Corporation" to "Taito",
            "Data East Corporation" to "Data East",
            "Data East USA" to "Data East",
            "Technos Japan" to "Technos",
            "Atari Games" to "Atari",
            "SNK Corporation" to "SNK",
            "SNK Playmore" to "SNK",
            "Corp. SNK" to "SNK",
            "Alpha Denshi Co." to "Alpha Denshi",
            "Video System Co." to "Video System",
            "Kural Samno" to "ADK",
            "Kural Samno Electric" to "ADK",
            "Kural Electric" to "ADK"
        )

        /**
         * PHOENIX V38: Smart Normalization
         * Clusters 1200+ variations into clean brand categories.
         */
        fun getNormalizedManufacturer(rawName: String): String {
            if (rawName.isEmpty()) return ""
            
            // 1. Basic Cleaning & Delimiters Removal
            var name = rawName.trim()
            
            // 2. FORCE BALLY -> MIDWAY (As requested by USER)
            if (name.contains("Bally", ignoreCase = true) || name.contains("Sente", ignoreCase = true)) {
                return "Midway"
            }

            // 3. CASINO / GAMBLING CONSOLIDATION (Unified 929 games)
            val casinoKeywords = listOf(
                "Amcoe", "Merit", "BFM", "Igrosoft", "Aristocrat", "Barcrest", "Cal Omega", 
                "Poker", "Slot", "Bingo", "Gambling", "Dynax", "Skill", "Bonus", "Fruit", 
                "Medal", "JPM", "Bwb", "Greyhound Electronics", "GMS", "A.M.", "A.W.P.", 
                "TAB Austria", "Coinmaster", "Electronic Projects", "American Alpha"
            )
            if (casinoKeywords.any { name.contains(it, ignoreCase = true) }) {
                return "Casino"
            }

            // 4. Extract primary brand (before co-prod delimiters)
            val delimiters = listOf("/", "(", "&", "+", ",")
            var primary = name
            for (d in delimiters) {
                if (primary.contains(d)) {
                    primary = primary.substringBefore(d).trim()
                }
            }
            
            // 5. Strip legal and regional suffixes
            val suffixes = listOf(
                "Corporation", "Corp.", "Corp", "Limited", "Co., Ltd.", "Co.,Ltd.", "Co. Ltd.", "Co Ltd", 
                ", Ltd.", "Ltd.", "Ltd", "Inc.", "Inc", "Japan", "USA", "of America"
            )
            for (s in suffixes) {
                if (primary.endsWith(s, ignoreCase = true)) {
                    primary = primary.substring(0, primary.length - s.length).trim().removeSuffix(",").trim()
                }
            }

            // 6. PROTECT HARDWARE BOARDS (PHOENIX V42): Do not squash names containing known board identifier
            val boards = listOf("CPS-1", "CPS-2", "CPS-3", "Neo-Geo", "NAOMI", "ST-V", "PGM", "System 11", "System 12", "System 22")
            if (boards.any { primary.contains(it, ignoreCase = true) }) {
                return primary
            }

            // 7. Final check against Major Brands (Case Insensitive)
            val matchedBrand = MAJOR_BRANDS.find { brand -> 
                primary.equals(brand, ignoreCase = true) || primary.startsWith(brand, ignoreCase = true) 
            }
            
            return matchedBrand ?: primary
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

    suspend fun clearHistory(gamePath: String) = withContext(Dispatchers.IO) {
        dao.clearHistory(gamePath.replace("\\", "/"))
    }

    suspend fun forceRepairMetadata(gamePath: String) = withContext(Dispatchers.IO) {
        val path = gamePath.replace("\\", "/")
        dao.resetStatus(path)
    }

    // Helper to bridge to GameItem if needed (legacy compatibility)
    private fun convertToGameItem(entity: GameEntity): GameItem {
        return com.retroplayarch.browser.retroplay.GameDataManager.convertToGameItem(entity)
    }
}
