package com.retroplayarch.browser.retroplay.ui.screen

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.SavedStateHandle
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.GameItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine

import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import com.retroplayarch.browser.retroplay.ui.common.SystemProvider
import com.retroplayarch.browser.retroplay.db.GameDatabase
import com.retroplayarch.browser.retroplay.db.SystemConfigEntity

/**
 * DashboardUiState - Represents the entire state of the Home Dashboard.
 */
data class DashboardUiState(
    val heroGame: GameItem? = null,
    val continueConsoles: List<GameItem> = emptyList(),
    val continueMame: List<GameItem> = emptyList(),
    val continueFbNeo: List<GameItem> = emptyList(),
    val favoriteGames: List<GameItem> = emptyList(),
    val recentGames: List<GameItem> = emptyList(),
    val systems: List<SystemItem> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    val searchResults: List<GameItem> = emptyList(),
    val totalGames: Int = 0,
    val totalPlaytime: String = "0h 0m",
    val totalSessions: Int = 0,
    val mostPlayedSystem: String = "",
    val availableGenres: List<String> = emptyList(),
    val topPlayedGames: List<GameItem> = emptyList(),
    val dynamicTheme: com.retroplayarch.browser.retroplay.util.ThemeManager.DynamicColorScheme? = null
)

/**
 * DashboardViewModel - Manages real data for the Home Dashboard.
 * 
 * Uses GameDataManager to fetch playlists, favorites, and history.
 */
class DashboardViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {
    
    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()
    
    private var cachedAllGames: List<GameItem> = emptyList()

    fun updateSearchQuery(query: String) {
        val currentAllGames = cachedAllGames
        _uiState.update { state ->
            val results = if (query.length < 2) {
                emptyList()
            } else if (currentAllGames.isEmpty()) {
                // If main cache is empty, we can't search yet
                emptyList()
            } else {
                currentAllGames.filter { 
                    it.title.contains(query, ignoreCase = true) || 
                    it.system.contains(query, ignoreCase = true)
                }.take(20)
            }
            state.copy(searchQuery = query, searchResults = results)
        }
    }

    fun shuffleAndLaunch(): GameItem? {
        val state = _uiState.value
        val currentAllGames = cachedAllGames
        
        val chosen = when {
            // 1. Try full library
            currentAllGames.isNotEmpty() -> currentAllGames.random()
            // 2. Fallback to History
            state.continueConsoles.isNotEmpty() -> state.continueConsoles.random()
            state.heroGame != null -> state.heroGame
            // 3. Fallback to Favorites
            state.favoriteGames.isNotEmpty() -> state.favoriteGames.random()
            else -> null
        }

        return chosen
    }

    init {
        // 1. Observe global games flow to update stats and search cache
        viewModelScope.launch {
            GameDataManager.allGamesFlow.collectLatest { allGames ->
                cachedAllGames = allGames
                updateDashboardStats(allGames)
                
                // RE-ENRICH DASHBOARD CONTENT
                val context = getApplication<Application>().applicationContext
                val favs = GameDataManager.enrichGames(context, _uiState.value.favoriteGames)
                
                _uiState.update { it.copy(favoriteGames = favs) }
            }
        }

        loadDashboardData()
    }

    fun manualSync() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                withContext(Dispatchers.IO) {
                    GameDataManager.syncDatabase(getApplication(), forceRefresh = true)
                }
                loadDashboardDataInternal()
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Sync Failed: ${e.message}") }
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }
    
    private fun loadDashboardData() {
        viewModelScope.launch {
            loadDashboardDataInternal()
        }
    }

    private suspend fun loadDashboardDataInternal() = coroutineScope {
        val context = getApplication<Application>().applicationContext
        if (_uiState.value.systems.isEmpty() || (_uiState.value.continueConsoles.isEmpty() && _uiState.value.heroGame == null)) {
            _uiState.update { it.copy(isLoading = true) }
        }
        
        try {
                // 1. Parallel Load: Systems (Fast via provider), Favorites, History
                val systemsDeferred = async { SystemProvider.getSystems(context) }
                val favoritesDeferred = async { GameDataManager.loadGamesByPlaylist(context, "content_favorites") }
                val historyDeferred = async { GameDataManager.loadContinuePlaying(context) }
                
                // Wait for Fast UI Elements (Systems, Favs, Recents)
                val fastSystems = systemsDeferred.await()
                val favorites = favoritesDeferred.await()
                val history = historyDeferred.await()

                // Extract Dynamic Theme from Absolute Last Game
                val latestGame = history.absoluteLast
                val themeResult = if (latestGame != null) {
                    val path = if (latestGame.screenshotPath.isNotEmpty()) latestGame.screenshotPath else latestGame.imagePath
                    if (path.isNotEmpty()) com.retroplayarch.browser.retroplay.util.ThemeManager.extractPaletteFromArtwork(path) else null
                } else null

                _uiState.update { it.copy(
                    systems = fastSystems,
                    heroGame = latestGame,
                    continueConsoles = history.consoles,
                    continueMame = history.mame,
                    continueFbNeo = history.fbneo,
                    favoriteGames = GameDataManager.enrichGames(context, favorites),
                    dynamicTheme = themeResult,
                    isLoading = false
                ) }

                // The heavy stats calculation happens in the collectLatest block above 
                // when GameDataManager.allGamesFlow emits.
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
    }

    private fun updateDashboardStats(allGames: List<GameItem>) {
        if (allGames.isEmpty()) return
        
        viewModelScope.launch(Dispatchers.Default) {
             val totalSec = allGames.sumOf { it.runtimeTotalSeconds }
             val totalHours = totalSec / 3600
             val totalMins = (totalSec % 3600) / 60
             val formattedPlaytime = if (totalHours > 0) "${totalHours}h ${totalMins}m" else "${totalMins}m"
             
             val totalSessions = allGames.sumOf { it.playCount }
             
             val genres = allGames.mapNotNull { it.genre.takeIf { it.isNotEmpty() } }
                 .groupBy { it }
                 .mapValues { it.value.size }
                 .toList()
                 .sortedByDescending { it.second }
                 .take(10)
                 .map { it.first }

             val mostPlayedSys = allGames
                 .filter { it.runtimeTotalSeconds > 0 }
                 .groupBy { it.system }
                 .maxByOrNull { group -> group.value.sumOf { it.runtimeTotalSeconds } }
                 ?.key ?: ""

             _uiState.update { 
                 it.copy(
                     totalGames = allGames.size,
                     totalPlaytime = formattedPlaytime,
                     totalSessions = totalSessions,
                     mostPlayedSystem = mostPlayedSys,
                     availableGenres = genres,
                     topPlayedGames = allGames.filter { it.runtimeTotalSeconds > 0 }.sortedByDescending { it.runtimeTotalSeconds }.take(5),
                     recentGames = allGames.reversed().take(10)
                 )
             }
        }
    }
    
    fun refresh() {
        loadDashboardData()
    }

    fun updateSystemLogo(systemName: String, logoPath: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val db = GameDatabase.getDatabase(getApplication())
                val config = db.gameDao().getSystemConfig(systemName) ?: SystemConfigEntity(systemName)
                db.gameDao().insertSystemConfig(config.copy(customLogoPath = logoPath))
                
                // Refresh Systems list immediately
                val context = getApplication<Application>().applicationContext
                val updatedSystems = SystemProvider.getSystems(context)
                _uiState.update { it.copy(systems = updatedSystems) }
            }
        }
    }
}
