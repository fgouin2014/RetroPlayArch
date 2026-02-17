package com.retroplayarch.browser.retroplay.scan

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// UiState
data class ScanEnrichmentUiState(
    val isScanning: Boolean = false,
    val progress: Int = 0,
    val total: Int = 0,
    val currentFile: String = "",
    val logs: List<String> = emptyList(),
    val result: ConsoleMetadataScraper.EnrichmentResult? = null,
    val systems: List<Pair<String?, String>> = listOf(null to "Tout (All Systems)"),
    val forceRefresh: Boolean = false
)

class ScanEnrichmentViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(ScanEnrichmentUiState())
    val uiState: StateFlow<ScanEnrichmentUiState> = _uiState.asStateFlow()

    // Prettify map
    private val friendlyNames = mapOf(
        "Nintendo - Nintendo Entertainment System" to "NES",
        "Nintendo - Super Nintendo Entertainment System" to "SNES",
        "Nintendo - Game Boy" to "Game Boy",
        "Nintendo - Game Boy Color" to "Game Boy Color",
        "Nintendo - Game Boy Advance" to "Game Boy Advance",
        "Nintendo - Nintendo 64" to "Nintendo 64",
        "Sega - Mega Drive - Genesis" to "Genesis/Mega Drive",
        "Sega - Master System - Mark III" to "Master System",
        "Sony - PlayStation" to "PlayStation",
        "Arcade" to "Arcade",
        "FBNeo - Arcade Games" to "Arcade (FBNeo)",
        "MAME" to "Arcade (MAME)"
    )

    fun setInitialSystem(system: String?) {
        _uiState.update { it.copy(result = null) } // Clear previous results if any
        // Note: The actual selection logic in UI will use the system ID
    }

    fun loadSystems(context: Context) {
        viewModelScope.launch {
            val gameDao = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context).gameDao()
            val distinctSystems = gameDao.getDistinctSystems()
            
            val mappedSystems = distinctSystems.map { sys ->
                sys to (friendlyNames[sys] ?: sys)
            }.sortedBy { it.second.lowercase() }
            
            val allSystems = listOf(null to "Tout (All Systems)") + mappedSystems
            
            _uiState.update { it.copy(systems = allSystems) }
        }
    }

    fun toggleForceRefresh() {
        _uiState.update { it.copy(forceRefresh = !it.forceRefresh) }
    }

    fun startEnrichment(context: Context, systemFilter: String? = null) {
        if (_uiState.value.isScanning) return
        
        val force = _uiState.value.forceRefresh

        _uiState.update { 
            it.copy(
                isScanning = true, 
                progress = 0, 
                total = 0, 
                currentFile = "Initializing...", 
                logs = listOf("Mode: ${if (force) "Full Refresh" else "New/Failed Only"}"), 
                result = null
            ) 
        }

        viewModelScope.launch {
            try {
                val result = ConsoleMetadataScraper.enrichGames(
                    context = context,
                    systemFilter = systemFilter,
                    forceRefresh = force,
                    progressCallback = { current, total, currentFile, logMsg ->
                        _uiState.update { state ->
                            val newLogs = if (logMsg != null) {
                                (state.logs + logMsg).takeLast(200) // Keep increased buffer
                            } else {
                                state.logs
                            }
                            
                            state.copy(
                                progress = current,
                                total = total,
                                currentFile = currentFile,
                                logs = newLogs
                            )
                        }
                    }
                )

                _uiState.update { 
                    it.copy(
                        isScanning = false, 
                        result = result,
                        currentFile = "Completed"
                    ) 
                }
            } catch (e: Exception) {
                _uiState.update { 
                    it.copy(
                        isScanning = false, 
                        logs = (it.logs + "CRITICAL ERROR: ${e.message}").takeLast(50),
                        currentFile = "Error"
                    ) 
                }
            }
        }
    }

    fun dismiss() {
        // Reset state only if not scanning
        if (!_uiState.value.isScanning) {
            _uiState.update { ScanEnrichmentUiState() }
        }
    }
}
