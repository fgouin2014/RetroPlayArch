package com.retroplayarch.browser.retroplay.ui.screen

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.OverlayManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class OverlayUiState(
    val availableOverlays: List<File> = emptyList(),
    val currentOverlayPath: String? = null,
    val isLoading: Boolean = true,
    val error: String? = null
)

class OverlayViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(OverlayUiState())
    val uiState: StateFlow<OverlayUiState> = _uiState.asStateFlow()

    fun initialize(context: Context) {
        _uiState.update { it.copy(isLoading = true) }
        
        viewModelScope.launch {
            try {
                // 1. List Flat Overlays
                val flatOverlays = OverlayManager.listFlatOverlays(context)
                
                // 2. Resolve Current Overlay from config
                val current = com.retroplayarch.browser.preferences.util.ConfigFile(
                    com.retroplayarch.browser.preferences.util.UserPreferences.getDefaultConfigPath(context)
                ).getString("input_overlay")?.replace("\"", "")

                _uiState.update { 
                    it.copy(
                        availableOverlays = flatOverlays,
                        currentOverlayPath = current,
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun applyOverlay(context: Context, file: File) {
        viewModelScope.launch {
            val success = OverlayManager.setOverlay(context, file)
            if (success) {
                _uiState.update { it.copy(currentOverlayPath = file.absolutePath) }
            } else {
                _uiState.update { it.copy(error = "Impossible d'appliquer l'overlay") }
            }
        }
    }
    
    fun resetToDefault(context: Context) {
        val defaultFile = OverlayManager.getDefaultOverlayPath(context)
        applyOverlay(context, defaultFile)
    }
}
