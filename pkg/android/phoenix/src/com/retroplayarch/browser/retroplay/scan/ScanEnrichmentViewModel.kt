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

    fun setInitialSystem(system: String?) {
        _uiState.update { it.copy(result = null) } // Clear previous results if any
    }

    init {
        // Observe background progress
        viewModelScope.launch {
            ScanStatusProvider.progress.collect { prog ->
                _uiState.update { state ->
                    val newLogs = if (prog.lastLog != null && prog.lastLog != state.logs.lastOrNull()) {
                        (state.logs + prog.lastLog).takeLast(200)
                    } else {
                        state.logs
                    }
                    
                    state.copy(
                        isScanning = prog.isRunning,
                        progress = prog.current,
                        total = prog.total,
                        currentFile = prog.currentItem,
                        logs = newLogs,
                        result = prog.result
                    )
                }
            }
        }
    }

    fun loadSystems(context: Context) {
        viewModelScope.launch {
            val gameDao = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context).gameDao()
            val distinctSystems = gameDao.getDistinctSystems()
            
            val mappedSystems = distinctSystems.map { sys ->
                sys to sys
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

        // PHOENIX: Start the Background Service instead of a local coroutine
        com.retroplayarch.browser.retroplay.service.ScanService.startEnrich(
            context = context,
            systemFilter = systemFilter,
            forceRefresh = force
        )
        
        _uiState.update { 
            it.copy(
                isScanning = true, 
                progress = 0, 
                total = 0, 
                currentFile = "Starting Service...", 
                logs = listOf("Service: Démarrage de l'enrichissement..."), 
                result = null
            ) 
        }
    }

    fun dismiss() {
        // Reset state only if not scanning
        if (!_uiState.value.isScanning) {
            _uiState.update { ScanEnrichmentUiState() }
        }
    }
}
