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
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine

import com.retroplayarch.browser.retroplay.ui.common.SystemItem

/**
 * DashboardUiState - Represents the entire state of the Home Dashboard.
 */
data class DashboardUiState(
    val continuePlayingGames: List<GameItem> = emptyList(),
    val favoriteGames: List<GameItem> = emptyList(),
    val recentGames: List<GameItem> = emptyList(),
    val systems: List<SystemItem> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val searchQuery: String = "",
    val searchResults: List<GameItem> = emptyList(),
    val totalGames: Int = 0,
    val totalPlaytime: String = "0h 0m",
    val totalSessions: Int = 0,
    val mostPlayedSystem: String = "",
    val availableGenres: List<String> = emptyList(),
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
    
    // Persist selected game across process deaths via SavedStateHandle
    val selectedGame: StateFlow<GameItem?> = savedStateHandle.getStateFlow("selected_game", null)
    
    private var cachedAllGames: List<GameItem> = emptyList()

    fun setSelectedGame(game: GameItem?) {
        savedStateHandle["selected_game"] = game
    }

    fun clearSelectedGame() {
        savedStateHandle["selected_game"] = null
    }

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
            state.continuePlayingGames.isNotEmpty() -> state.continuePlayingGames.random()
            // 3. Fallback to Favorites
            state.favoriteGames.isNotEmpty() -> state.favoriteGames.random()
            else -> null
        }

        if (chosen != null) {
            setSelectedGame(chosen)
        }
        return chosen
    }

    init {
        // 1. Kick off background sync
        viewModelScope.launch {
            GameDataManager.syncDatabase(getApplication())
        }
        
        // 2. Observe global games flow to update stats and search cache
        viewModelScope.launch {
            GameDataManager.allGamesFlow.collectLatest { allGames ->
                cachedAllGames = allGames
                updateDashboardStats(allGames)
                
                // RE-ENRICH DASHBOARD CONTENT: If mapping was missing during loadDashboardData, 
                // it might be available now.
                val context = getApplication<Application>().applicationContext
                val enrichedContinue = async { GameDataManager.enrichGames(context, _uiState.value.continuePlayingGames) }
                val enrichedFavs = async { GameDataManager.enrichGames(context, _uiState.value.favoriteGames) }
                
                val cont = enrichedContinue.await()
                val favs = enrichedFavs.await()
                
                _uiState.update { state ->
                    state.copy(
                        continuePlayingGames = cont,
                        favoriteGames = favs
                    )
                }
            }
        }

        loadDashboardData()
    }
    
    private fun loadDashboardData() {
        val context = getApplication<Application>().applicationContext
        viewModelScope.launch {
            // Ensure system mapping is loaded from DB first (Critical for History/Favorites images)
            GameDataManager.ensureInitialized(context)

            // SOFT LOADING: Only show spinner if we have NO data. 
            // If returning from game, we already have cached systems/games.
            if (_uiState.value.systems.isEmpty() || _uiState.value.continuePlayingGames.isEmpty()) {
                _uiState.update { it.copy(isLoading = true) }
            }
            
            try {
                // 1. Parallel Load: Systems (Fast), Favorites, History
                val systemsDeferred = async { GameDataManager.loadFastSystems(context) }
                val favoritesDeferred = async { GameDataManager.loadGamesByPlaylist(context, "content_favorites") }
                val historyDeferred = async { GameDataManager.loadContinuePlaying(context) }
                
                // Wait for Fast UI Elements (Systems, Favs, Recents)
                val fastSystems = systemsDeferred.await()
                val favorites = favoritesDeferred.await()
                val history = historyDeferred.await()

                // Extract Dynamic Theme from Latest Played Game
                val latestGame = history.firstOrNull()
                val themeResult = if (latestGame != null) {
                    val path = if (latestGame.screenshotPath.isNotEmpty()) latestGame.screenshotPath else latestGame.imagePath
                    if (path.isNotEmpty()) com.retroplayarch.browser.retroplay.util.ThemeManager.extractPaletteFromArtwork(path) else null
                } else null

                // Emit STATE 1: Fast Content (Show Systems Immediately)
                val enrichedHistory = GameDataManager.enrichGames(context, history)
                val enrichedFavorites = GameDataManager.enrichGames(context, favorites)

                _uiState.update { it.copy(
                    systems = fastSystems,
                    continuePlayingGames = enrichedHistory,
                    favoriteGames = enrichedFavorites,
                    dynamicTheme = themeResult,
                    isLoading = history.isEmpty() && favorites.isEmpty() && fastSystems.isEmpty()
                ) }

                // The heavy stats calculation happens in the collectLatest block above 
                // when GameDataManager.allGamesFlow emits.
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    private fun updateDashboardStats(allGames: List<GameItem>) {
        if (allGames.isEmpty()) return
        
        viewModelScope.launch(Dispatchers.Default) {
             val totalSec = allGames.sumOf { it.runtimeSeconds + it.runtimeMinutes * 60 + it.runtimeHours * 3600L }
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
                 .filter { it.runtimeHours > 0 || it.runtimeMinutes > 0 || it.runtimeSeconds > 0 }
                 .groupBy { it.system }
                 .maxByOrNull { group -> group.value.sumOf { it.runtimeHours * 3600L + it.runtimeMinutes * 60 + it.runtimeSeconds } }
                 ?.key ?: ""

             _uiState.update { 
                 it.copy(
                     totalGames = allGames.size,
                     totalPlaytime = formattedPlaytime,
                     totalSessions = totalSessions,
                     mostPlayedSystem = mostPlayedSys,
                     availableGenres = genres,
                     recentGames = allGames.reversed().take(10)
                 )
             }
        }
    }
    
    fun refresh() {
        loadDashboardData()
    }
}
