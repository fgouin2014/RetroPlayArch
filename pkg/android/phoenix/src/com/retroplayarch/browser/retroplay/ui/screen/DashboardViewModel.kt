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
    val totalPlaytime: String = "0h"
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

    fun shuffleAndLaunch() {
        val state = _uiState.value
        val currentAllGames = cachedAllGames
        
        // 1. Try full library
        if (currentAllGames.isNotEmpty()) {
            setSelectedGame(currentAllGames.random())
            return
        }
        
        // 2. Fallback to History
        if (state.continuePlayingGames.isNotEmpty()) {
            setSelectedGame(state.continuePlayingGames.random())
            return
        }
        
        // 3. Fallback to Favorites
        if (state.favoriteGames.isNotEmpty()) {
            setSelectedGame(state.favoriteGames.random())
            return
        }
    }

    init {
        loadDashboardData()
    }
    
    private fun loadDashboardData() {
        val context = getApplication<Application>().applicationContext
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            try {
                // 1. Parallel Load: Favorites, History and the full AllGames index
                val favoritesDeferred = async { GameDataManager.loadGamesByPlaylist(context, "content_favorites") }
                val historyDeferred = async { GameDataManager.loadContinuePlaying(context) }
                val allGamesDeferred = async { GameDataManager.loadAllGames(context) }

                // Wait for Priority Lists (Favorites/History) to show something fast
                val favorites = favoritesDeferred.await()
                val history = historyDeferred.await()

                // Emit partial state to show favorites/history immediately
                _uiState.update { it.copy(
                    continuePlayingGames = history,
                    favoriteGames = favorites,
                    isLoading = history.isEmpty() && favorites.isEmpty() // Only stay loading if everything is empty
                ) }

                // Now wait for the heavy full index
                val allGames = allGamesDeferred.await()
                cachedAllGames = allGames
                
                // Offload heavy computations to Default dispatcher
                val result = withContext(Dispatchers.Default) {
                    val systems = GameDataManager.extractSystems(allGames)
                    
                    // RE-ENRICH Special Lists now that we have the full map from loadAllGames
                    val enrichedFavorites = GameDataManager.enrichGames(favorites)
                    val enrichedHistory = GameDataManager.enrichGames(history)
                    
                    val totalSec = allGames.sumOf { it.runtimeSeconds + it.runtimeMinutes * 60 + it.runtimeHours * 3600L }
                    val totalHours = totalSec / 3600
                    
                    Triple(systems, enrichedFavorites to enrichedHistory, totalHours)
                }

                val systems = result.first
                val enrichedLists = result.second
                val totalHours = result.third

                _uiState.update { 
                    it.copy(
                        isLoading = false,
                        continuePlayingGames = enrichedLists.second,
                        favoriteGames = enrichedLists.first,
                        recentGames = allGames.reversed().take(10),
                        systems = systems,
                        totalGames = allGames.size,
                        totalPlaytime = "${totalHours}h"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }
    
    fun refresh() {
        loadDashboardData()
    }
}
