package com.retroplayarch.browser.retroplay.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
 * DashboardViewModel - Manages data for the Home Dashboard.
 * 
 * Future implementation will fetch data from PlaylistManager and SaveHelper.
 */
class DashboardViewModel : ViewModel() {
    
    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()
    
    init {
        loadDashboardData()
    }
    
    private fun loadDashboardData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            try {
                // Provide realistic mock data for UI testing
                val mockGames = listOf(
                    GameItem(
                        title = "Super Mario Bros.",
                        description = "Platformer",
                        path = "Super Mario Bros. (USA).nes",
                        system = "NES",
                        screenshotPath = "/sdcard/RetroArch/screenshots/smb.png"
                    ),
                    GameItem(
                        title = "The Legend of Zelda",
                        description = "Action-Adventure",
                        path = "Legend of Zelda, The (USA).nes",
                        system = "NES",
                        screenshotPath = "/sdcard/RetroArch/screenshots/zelda.png"
                    ),
                    GameItem(
                        title = "Sonic the Hedgehog",
                        description = "Platformer",
                        path = "Sonic the Hedgehog (USA).md",
                        system = "Genesis",
                        screenshotPath = "/sdcard/RetroArch/screenshots/sonic.png"
                    ),
                    GameItem(
                        title = "Metroid Fusion",
                        description = "Action-Adventure",
                        path = "Metroid Fusion (USA).gba",
                        system = "GBA",
                        screenshotPath = "/sdcard/RetroArch/screenshots/metroid.png"
                    )
                )
                
                _uiState.update { 
                    it.copy(
                        isLoading = false,
                        continuePlayingGames = mockGames.take(3),
                        favoriteGames = mockGames,
                        recentGames = mockGames.asReversed(),
                        systems = listOf("NES", "SNES", "N64", "Genesis", "Arcade", "PS1", "GBA", "PSP")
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
