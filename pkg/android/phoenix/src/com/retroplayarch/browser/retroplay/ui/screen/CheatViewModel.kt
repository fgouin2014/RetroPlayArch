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
    val isLoading: Boolean = true,
    val error: String? = null,
    val searchQuery: String = ""
) {
    val filteredReference: List<CheatManager.Cheat>
        get() = if (searchQuery.isEmpty()) referenceCheats else referenceCheats.filter { 
            it.description.contains(searchQuery, ignoreCase = true) || it.code.contains(searchQuery, ignoreCase = true) 
        }

    val filteredUser: List<CheatManager.Cheat>
        get() = if (searchQuery.isEmpty()) userCheats else userCheats.filter { 
            it.description.contains(searchQuery, ignoreCase = true) || it.code.contains(searchQuery, ignoreCase = true) 
        }
}

class CheatViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(CheatUiState())
    val uiState: StateFlow<CheatUiState> = _uiState.asStateFlow()

    private var currentSystemName: String = ""
    private var currentGameName: String = ""

    fun initialize(context: Context, systemName: String, gameName: String) {
        currentSystemName = systemName
        currentGameName = gameName
        
        loadCheats(context)
    }

    fun search(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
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
                        isLoading = false
                    )
                }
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
        )
        
        _uiState.update { it.copy(userCheats = it.userCheats + newCheat) }
        saveAll(context)
    }

    fun deleteUserCheat(context: Context, index: Int) {
        _uiState.update { 
            it.copy(userCheats = it.userCheats.filterNot { cheat -> cheat.index == index }) 
        }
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
            _uiState.update { it.copy(isLoading = true) }
            CheatManager.installVariant(context, currentSystemName, currentGameName, variantFile)
            loadCheats(context) // Reload to sync state
        }
    }
}
