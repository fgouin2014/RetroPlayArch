package com.retroplayarch.browser.retroplay.ui.screen

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.CoreDownloader
import com.retroplayarch.browser.retroplay.CoreInfo
import com.retroplayarch.browser.retroplay.CoreType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.retroplayarch.R
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * ViewModel for the Core Manager Screen.
 * Handles fetching, filtering, and installing LibRetro cores.
 */
class CoreManagerViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(CoreManagerUiState())
    val uiState: StateFlow<CoreManagerUiState> = _uiState.asStateFlow()

    private var allRecommendedCores = listOf<CoreInfo>()
    private var allAdvancedCores = listOf<CoreInfo>()

    init {
        loadCores()
    }

    /**
     * Loads cores from both curated list and extended index.
     */
    fun loadCores() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            try {
                val recommended = withContext(Dispatchers.IO) {
                    CoreDownloader.getAvailableCores(getApplication())
                }
                val advanced = withContext(Dispatchers.IO) {
                    CoreDownloader.getAdvancedCores(getApplication())
                }
                
                allRecommendedCores = recommended
                allAdvancedCores = advanced
                
                _uiState.update { 
                    it.copy(
                        isLoading = false,
                        recommendedCores = filterList(recommended, it.searchQuery, it.filterStatus, it.showLegacy, it.systemFilter),
                        consoleCores = filterList(advanced.filter { c -> c.type == CoreType.CONSOLE }, it.searchQuery, it.filterStatus, it.showLegacy, it.systemFilter),
                        handheldCores = filterList(advanced.filter { c -> c.type == CoreType.HANDHELD }, it.searchQuery, it.filterStatus, it.showLegacy, it.systemFilter),
                        arcadeCores = filterList(advanced.filter { c -> c.type == CoreType.ARCADE }, it.searchQuery, it.filterStatus, it.showLegacy, it.systemFilter),
                        engineCores = filterList(advanced.filter { c -> c.type == CoreType.ENGINE }, it.searchQuery, it.filterStatus, it.showLegacy, it.systemFilter),
                        utilityCores = filterList(advanced.filter { c -> c.type == CoreType.UTILITY }, it.searchQuery, it.filterStatus, it.showLegacy, it.systemFilter)
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = getApplication<Application>().getString(R.string.msg_load_cores_failed, e.message ?: "Unknown")) }
            }
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        applyFilters()
    }

    fun setFilterStatus(status: FilterStatus) {
        _uiState.update { it.copy(filterStatus = status) }
        applyFilters()
    }

    fun toggleLegacy(show: Boolean) {
        _uiState.update { it.copy(showLegacy = show) }
        applyFilters()
    }

    fun selectCore(coreId: String?) {
        _uiState.update { it.copy(selectedCoreId = coreId) }
    }

    private fun applyFilters() {
        val state = _uiState.value
        _uiState.update { 
            it.copy(
                recommendedCores = filterList(allRecommendedCores, state.searchQuery, state.filterStatus, state.showLegacy, state.systemFilter),
                consoleCores = filterList(allAdvancedCores.filter { c -> c.type == CoreType.CONSOLE }, state.searchQuery, state.filterStatus, state.showLegacy, state.systemFilter),
                handheldCores = filterList(allAdvancedCores.filter { c -> c.type == CoreType.HANDHELD }, state.searchQuery, state.filterStatus, state.showLegacy, state.systemFilter),
                arcadeCores = filterList(allAdvancedCores.filter { c -> c.type == CoreType.ARCADE }, state.searchQuery, state.filterStatus, state.showLegacy, state.systemFilter),
                engineCores = filterList(allAdvancedCores.filter { c -> c.type == CoreType.ENGINE }, state.searchQuery, state.filterStatus, state.showLegacy, state.systemFilter),
                utilityCores = filterList(allAdvancedCores.filter { c -> c.type == CoreType.UTILITY }, state.searchQuery, state.filterStatus, state.showLegacy, state.systemFilter)
            )
        }
    }

    private fun filterList(list: List<CoreInfo>, query: String, status: FilterStatus, showLegacy: Boolean, systemFilter: String?): List<CoreInfo> {
        return list.filter { core ->
            val matchesSearch = if (query.isEmpty()) true else {
                core.displayName.contains(query, ignoreCase = true) || 
                core.id.contains(query, ignoreCase = true) ||
                core.systemName.contains(query, ignoreCase = true) ||
                core.coreName.contains(query, ignoreCase = true)
            }
            
            val matchesStatus = when (status) {
                FilterStatus.ALL -> true
                FilterStatus.INSTALLED -> core.installed
                FilterStatus.NOT_INSTALLED -> !core.installed
            }
            
            val matchesLegacy = showLegacy || !core.isLegacy || core.installed

            val matchesSystem = if (systemFilter == null || systemFilter.isEmpty()) true else {
                core.systems.any { it.contains(systemFilter, ignoreCase = true) || systemFilter.contains(it, ignoreCase = true) }
            }
            
            matchesSearch && matchesStatus && matchesLegacy && matchesSystem
        }
    }

    fun setSystemFilter(system: String?) {
        _uiState.update { it.copy(systemFilter = system) }
        applyFilters()
    }

    /**
     * Installs or updates a core.
     */
    fun downloadCore(core: CoreInfo) {
        viewModelScope.launch {
            val connectingMsg = getApplication<Application>().getString(R.string.status_connecting)
            _uiState.update { it.copy(installingCoreId = core.id, installProgressMessage = connectingMsg) }
            
            val success = withContext(Dispatchers.IO) {
                CoreDownloader.downloadCore(getApplication(), core) { progress, status ->
                    _uiState.update { it.copy(installProgressMessage = status) }
                }
            }
            
            if (success) {
                // Refresh local state without full reload if possible, but simplest is full reload for now
                loadCores()
            }
            
            _uiState.update { it.copy(installingCoreId = null, installProgressMessage = "") }
        }
    }

    /**
     * Deletes a core.
     */
    /**
     * Deletes a core.
     */
    fun deleteCore(core: CoreInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            // Use robust delete from CoreDownloader (handles all filename variants)
            com.retroplayarch.browser.retroplay.CoreDownloader.deleteCore(getApplication(), core)
            
            withContext(Dispatchers.Main) {
                loadCores()
            }
        }
    }
}

data class CoreManagerUiState(
    val isLoading: Boolean = false,
    val recommendedCores: List<CoreInfo> = emptyList(),
    val consoleCores: List<CoreInfo> = emptyList(),
    val handheldCores: List<CoreInfo> = emptyList(),
    val arcadeCores: List<CoreInfo> = emptyList(),
    val engineCores: List<CoreInfo> = emptyList(),
    val utilityCores: List<CoreInfo> = emptyList(),
    val searchQuery: String = "",
    val systemFilter: String? = null,
    val filterStatus: FilterStatus = FilterStatus.ALL,
    // USER REQ: Show legacy by default
    val showLegacy: Boolean = true,
    val installingCoreId: String? = null,
    val selectedCoreId: String? = null,
    val installProgressMessage: String = "",
    val error: String? = null
)

enum class FilterStatus {
    ALL, INSTALLED, NOT_INSTALLED
}
