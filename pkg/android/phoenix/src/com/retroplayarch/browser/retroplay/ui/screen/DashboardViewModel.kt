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
 * DashboardUiState - Represents the entire state of the Home Dashboard.
 */
data class DashboardUiState(
    val continuePlayingGames: List<GameItem> = emptyList(),
    val favoriteGames: List<GameItem> = emptyList(),
    val recentGames: List<GameItem> = emptyList(),
    val systems: List<String> = emptyList(),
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
    
    init {
        loadDashboardData()
    }
    
    private fun loadDashboardData() {
        val context = getApplication<Application>().applicationContext
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            try {
                // Load real systems (playlists)
                val allGames = GameDataManager.loadAllGames(context)
                val systems = allGames.map { it.system }.distinct().sorted()
                
                // Load real favorites
                val favorites = GameDataManager.loadGamesByPlaylist(context, "content_favorites")
                
                // Load real history (Continue Playing)
                val history = GameDataManager.loadContinuePlaying(context)
                
                _uiState.update { 
                    it.copy(
                        isLoading = false,
                        continuePlayingGames = history,
                        favoriteGames = favorites,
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
