package com.retroplayarch.browser.retroplay.ui.screen

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.GameItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
class DashboardViewModel(application: Application) : AndroidViewModel(application) {
    
    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()
    
    private val _selectedGame = MutableStateFlow<GameItem?>(null)
    val selectedGame: StateFlow<GameItem?> = _selectedGame.asStateFlow()
    
    private var cachedAllGames: List<GameItem> = emptyList()

    fun setSelectedGame(game: GameItem) {
        _selectedGame.value = game
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { state ->
            val results = if (query.length < 2) {
                emptyList()
            } else {
                cachedAllGames.filter { 
                    it.title.contains(query, ignoreCase = true) || 
                    it.system.contains(query, ignoreCase = true)
                }.take(20) // Limit results for performance
            }
            state.copy(searchQuery = query, searchResults = results)
        }
    }

    fun shuffleAndLaunch() {
        if (cachedAllGames.isNotEmpty()) {
            val randomGame = cachedAllGames.random()
            _selectedGame.value = randomGame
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
                // 1. Load real favorites (PRIORITY)
                val favorites = GameDataManager.loadGamesByPlaylist(context, "content_favorites")
                
                // 2. Load real history (PRIORITY - Continue Playing)
                val history = GameDataManager.loadContinuePlaying(context)

                // Emit partial state to show favorites/history immediately if possible
                _uiState.update { it.copy(
                    continuePlayingGames = history,
                    favoriteGames = favorites,
                    isLoading = history.isEmpty() && favorites.isEmpty() // Only stay loading if everything is empty
                ) }

                // 3. Load real systems (playlists) and recent games
                val allGames = GameDataManager.loadAllGames(context)
                cachedAllGames = allGames
                val systems = GameDataManager.extractSystems(allGames)
                
                // 4. RE-ENRICH Special Lists now that we have the full map from loadAllGames
                val enrichedFavorites = GameDataManager.enrichGames(favorites)
                val enrichedHistory = GameDataManager.enrichGames(history)
                
                _uiState.update { 
                    val totalSec = allGames.sumOf { it.runtimeSeconds + it.runtimeMinutes * 60 + it.runtimeHours * 3600 }
                    val totalHours = totalSec / 3600
                    
                    it.copy(
                        isLoading = false,
                        continuePlayingGames = enrichedHistory,
                        favoriteGames = enrichedFavorites,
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
