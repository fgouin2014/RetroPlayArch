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

/**
 * SystemItem - Represents a gaming system with its name and a hint for logo resolution.
 */
data class SystemItem(
    val name: String,
    val logoHint: String? = null
)

/**
 * DashboardUiState - Represents the entire state of the Home Dashboard.
 */
data class DashboardUiState(
    val continuePlayingGames: List<GameItem> = emptyList(),
    val favoriteGames: List<GameItem> = emptyList(),
    val recentGames: List<GameItem> = emptyList(),
    val systems: List<SystemItem> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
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
    
    fun setSelectedGame(game: GameItem) {
        _selectedGame.value = game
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
                
                // Group by system to extract logo hint (parent directory of the ROM)
                val systems = allGames.groupBy { it.system }.map { (systemName, games) ->
                    val firstGame = games.firstOrNull()
                    val logoHint = if (firstGame != null && firstGame.path.contains("/")) {
                        java.io.File(firstGame.path).parentFile?.name
                    } else null
                    
                    SystemItem(name = systemName, logoHint = logoHint)
                }.sortedBy { it.name }
                
                // 4. RE-ENRICH Special Lists now that we have the full map from loadAllGames
                val enrichedFavorites = GameDataManager.enrichGames(favorites)
                val enrichedHistory = GameDataManager.enrichGames(history)
                
                _uiState.update { 
                    it.copy(
                        isLoading = false,
                        continuePlayingGames = enrichedHistory,
                        favoriteGames = enrichedFavorites,
                        recentGames = allGames.takeLast(10).asReversed(),
                        systems = systems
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
