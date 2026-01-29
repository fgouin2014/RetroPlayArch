package com.retroplayarch.browser.retroplay.ui.screen

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.cheat.CheatManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class CheatUiState(
    val referenceCheats: List<CheatManager.Cheat> = emptyList(),
    val userCheats: List<CheatManager.Cheat> = emptyList(),
    val availableVariants: List<File> = emptyList(),
    val filteredReference: List<CheatManager.Cheat> = emptyList(),
    val filteredUser: List<CheatManager.Cheat> = emptyList(),
    val filteredVariants: List<File> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val searchQuery: String = "",
    val browsingVariants: Boolean = true,
    
    // Selection State (Phase 53)
    val selectedIndices: Set<Int> = emptySet(),
    val isSelectionMode: Boolean = false
)

class CheatViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(CheatUiState())
    val uiState: StateFlow<CheatUiState> = _uiState.asStateFlow()

    private var currentSystemName: String = ""
    private var currentGameName: String = ""
    private var currentGamePath: String = ""

    fun initialize(context: Context, systemName: String, gameName: String, gamePath: String) {
        currentSystemName = systemName
        currentGameName = gameName
        currentGamePath = gamePath
        
        loadCheats(context)
    }

    fun search(query: String) {
        _uiState.update { 
            it.copy(searchQuery = query)
        }
        refreshFilteredLists()
    }

    fun showVariants(show: Boolean) {
        _uiState.update { it.copy(browsingVariants = show) }
    }

    // --- Selection Logic (Phase 53) ---

    fun toggleSelection(index: Int) {
        _uiState.update { state ->
            val newSelection = if (state.selectedIndices.contains(index)) {
                state.selectedIndices - index
            } else {
                state.selectedIndices + index
            }
            state.copy(
                selectedIndices = newSelection,
                isSelectionMode = newSelection.isNotEmpty()
            )
        }
    }

    fun selectAll() {
        _uiState.update { state ->
            val allIndices = (state.referenceCheats.map { it.index } + state.userCheats.map { it.index }).toSet()
            state.copy(
                selectedIndices = allIndices,
                isSelectionMode = true
            )
        }
    }

    fun deselectAll() {
        _uiState.update { 
            it.copy(
                selectedIndices = emptySet(),
                isSelectionMode = false
            )
        }
    }

    fun batchToggle(context: Context, enable: Boolean) {
        val selected = _uiState.value.selectedIndices
        if (selected.isEmpty()) return

        val updatedRef = _uiState.value.referenceCheats.map { 
            if (selected.contains(it.index)) it.copy(enabled = enable) else it 
        }
        val updatedUser = _uiState.value.userCheats.map { 
             if (selected.contains(it.index)) it.copy(enabled = enable) else it 
        }

        _uiState.update { it.copy(referenceCheats = updatedRef, userCheats = updatedUser) }
        
        // Clear selection after action? Ideally keeps it for review
        // deselectAll() 
        
        refreshFilteredLists()
        saveAll(context)
    }

    fun batchDelete(context: Context) {
        val selected = _uiState.value.selectedIndices
        if (selected.isEmpty()) return

        // Only delete USER cheats
        val updatedUser = _uiState.value.userCheats.filterNot { selected.contains(it.index) }
        
        // Cannot delete REF cheats, so we just deselect them or ignore
        val survivingRef = _uiState.value.referenceCheats // Unchaned
        
        _uiState.update { it.copy(userCheats = updatedUser, selectedIndices = emptySet(), isSelectionMode = false) }
        
        refreshFilteredLists()
        saveAll(context)
    }

    // --------------------------------

    private fun refreshFilteredLists() {
        _uiState.update { state ->
            val query = state.searchQuery.trim()
            if (query.isEmpty()) {
                state.copy(
                    filteredReference = state.referenceCheats,
                    filteredUser = state.userCheats,
                    filteredVariants = state.availableVariants
                )
            } else {
                state.copy(
                    filteredReference = state.referenceCheats.filter { 
                        it.description.contains(query, ignoreCase = true) || it.code.contains(query, ignoreCase = true)
                    },
                    filteredUser = state.userCheats.filter { 
                        it.description.contains(query, ignoreCase = true) || it.code.contains(query, ignoreCase = true)
                    },
                    filteredVariants = state.availableVariants.filter {
                        it.nameWithoutExtension.contains(query, ignoreCase = true)
                    }
                )
            }
        }
    }

    private fun loadCheats(context: Context) {
        _uiState.update { it.copy(isLoading = true) }
        
        viewModelScope.launch {
            try {
                val (variants, refCheats, userCheats) = withContext(Dispatchers.IO) {
                    // 1. Find variants
                    val variants = CheatManager.findCheatVariants(context, currentSystemName, currentGameName)
                    
                    // 2. Load Active/Reference Cheats
                    val refFile = CheatManager.findReferenceCheatFile(context, currentSystemName, currentGameName)
                    val refCheats = if (refFile != null) {
                        CheatManager.parseCheats(refFile, CheatManager.CheatType.RETROARCH)
                    } else {
                        emptyList()
                    }

                    // 3. Load User Cheats
                    val userFile = CheatManager.findUserCheatFile(context, currentSystemName, currentGameName)
                    val userCheats = if (userFile.exists()) {
                        CheatManager.parseCheats(userFile, CheatManager.CheatType.USER)
                    } else {
                        emptyList()
                    }
                    Triple(variants, refCheats, userCheats)
                }

                _uiState.update { 
                    it.copy(
                        referenceCheats = refCheats,
                        userCheats = userCheats,
                        availableVariants = variants,
                        isLoading = false,
                        browsingVariants = when {
                            // 1. Active cheats exist (already loaded or just installed) -> Show list
                            refCheats.isNotEmpty() -> false
                            
                            // 2. No active cheats, check for "Native Match" auto-load
                            variants.isNotEmpty() && it.browsingVariants -> {
                                val target = CheatManager.getNativeMatchedFilename(currentGamePath)
                                val exactMatch = variants.find { it.name.equals(target, ignoreCase = true) }
                                
                                if (exactMatch != null) {
                                    // Auto-install and reload
                                    viewModelScope.launch {
                                        installVariant(context, exactMatch)
                                    }
                                    false // Will reload and hit case 1
                                } else {
                                    true // Stay in browser
                                }
                            }
                            
                            // 3. Fallback
                            else -> it.browsingVariants
                        }
                    )
                }
                refreshFilteredLists()
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun toggleCheat(context: Context, cheat: CheatManager.Cheat) {
        val updatedList = if (cheat.type == CheatManager.CheatType.RETROARCH) {
            _uiState.value.referenceCheats.map { 
                if (it.index == cheat.index) it.copy(enabled = !it.enabled) else it
            }
        } else {
            _uiState.value.userCheats.map { 
                if (it.index == cheat.index) it.copy(enabled = !it.enabled) else it
            }
        }

        if (cheat.type == CheatManager.CheatType.RETROARCH) {
            _uiState.update { it.copy(referenceCheats = updatedList) }
        } else {
            _uiState.update { it.copy(userCheats = updatedList) }
        }

        refreshFilteredLists()
        saveAll(context)
    }

    fun addCustomCheat(context: Context, description: String, code: String) {
        val currentMaxIndex = _uiState.value.userCheats.maxByOrNull { it.index }?.index ?: -1
        val newCheat = CheatManager.Cheat(
            index = currentMaxIndex + 1,
            description = description,
            code = code,
            enabled = true,
            type = CheatManager.CheatType.USER
            // Default params for new fields are null
        )
        
        _uiState.update { it.copy(userCheats = it.userCheats + newCheat) }
        refreshFilteredLists()
        saveAll(context)
    }

    fun updateCustomCheat(context: Context, index: Int, description: String, code: String) {
         val updatedUser = _uiState.value.userCheats.map { 
             if (it.index == index) it.copy(description = description, code = code) else it
         }
         _uiState.update { it.copy(userCheats = updatedUser) }
         refreshFilteredLists()
         saveAll(context)
    }

    fun deleteUserCheat(context: Context, index: Int) {
        _uiState.update { 
            it.copy(userCheats = it.userCheats.filterNot { cheat -> cheat.index == index }) 
        }
        refreshFilteredLists()
        saveAll(context)
    }

    private fun saveAll(context: Context) {
        viewModelScope.launch {
            // Save User Repository separately
            CheatManager.saveUserCheats(context, currentSystemName, currentGameName, _uiState.value.userCheats)
            
            // Install Final List for RetroArch
            val combined = _uiState.value.referenceCheats + _uiState.value.userCheats
            CheatManager.installFinalList(context, currentSystemName, currentGameName, combined)
        }
    }

    fun installVariant(context: Context, variantFile: File) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, searchQuery = "") } // Resets search
            withContext(Dispatchers.IO) {
                CheatManager.installVariant(context, currentSystemName, currentGameName, variantFile)
            }
            loadCheats(context) // Reload to sync state, which also calls refreshFilteredLists
        }
    }
}
