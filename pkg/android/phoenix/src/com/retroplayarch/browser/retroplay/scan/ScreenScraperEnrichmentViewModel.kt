package com.retroplayarch.browser.retroplay.scan

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ScreenScraperEnrichmentViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(ScanEnrichmentUiState())
    val uiState: StateFlow<ScanEnrichmentUiState> = _uiState.asStateFlow()

    fun setInitialSystem(system: String?) {
        _uiState.update { it.copy(result = null) }
    }

    init {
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

    fun startScraping(context: Context, systemFilter: String? = null) {
        if (_uiState.value.isScanning) return
        
        val force = _uiState.value.forceRefresh

        // Start Online Scrape (ScreenScraper)
        val intent = android.content.Intent(context, com.retroplayarch.browser.retroplay.service.ScanService::class.java).apply {
            action = com.retroplayarch.browser.retroplay.service.ScanService.ACTION_START_ONLINE_SCRAPE
            putExtra(com.retroplayarch.browser.retroplay.service.ScanService.EXTRA_SYSTEM_FILTER, systemFilter)
            putExtra(com.retroplayarch.browser.retroplay.service.ScanService.EXTRA_FORCE_REFRESH, force)
        }
        
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
        
        _uiState.update { 
            it.copy(
                isScanning = true, 
                progress = 0, 
                total = 0, 
                currentFile = "Connexion ScreenScraper...", 
                logs = listOf("Service: Démarrage du scraping en ligne..."), 
                result = null
            ) 
        }
    }

    fun dismiss() {
        if (!_uiState.value.isScanning) {
            _uiState.update { ScanEnrichmentUiState() }
        }
    }
}
