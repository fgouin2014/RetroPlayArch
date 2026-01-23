package com.retroplayarch.browser.retroplay.ui.screen

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.save.SaveHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class SaveBrowserUiState(
    val gameSaves: List<SaveHelper.SaveFile> = emptyList(),
    val gameStates: List<SaveHelper.SaveState> = emptyList(),
    val currentFolderItems: List<SaveHelper.BrowserItem> = emptyList(),
    val currentPath: File? = null,
    val rootPath: File? = null,
    val isLoading: Boolean = true,
    val error: String? = null
)

class SaveBrowserViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SaveBrowserUiState())
    val uiState: StateFlow<SaveBrowserUiState> = _uiState.asStateFlow()

    fun initialize(context: Context, gamePath: String, coreFileName: String) {
        _uiState.update { it.copy(isLoading = true) }
        
        viewModelScope.launch {
            try {
                // 1. Deep Scan for Game Specific Files
                val scanResult = SaveHelper.scanGameSaves(context, gamePath, coreFileName)
                
                // 2. Set generic roots
                val (stateRoot, saveRoot) = SaveHelper.getBrowserRoots(context)
                
                _uiState.update { 
                    it.copy(
                        gameSaves = scanResult.first.saves,
                        gameStates = scanResult.first.states,
                        rootPath = stateRoot,
                        currentPath = stateRoot,
                        isLoading = false
                    )
                }
                
                // 3. Load initial browser view (States by default)
                loadDirectory(context, stateRoot)
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun loadDirectory(context: Context, path: File) {
        val root = _uiState.value.rootPath ?: return
        viewModelScope.launch {
            val items = SaveHelper.browseDirectory(
                context, 
                path, 
                root, 
                listOf("srm", "sav", "state", "state.auto")
            )
            _uiState.update { it.copy(currentPath = path, currentFolderItems = items) }
        }
    }

    fun navigateUp(context: Context) {
        val current = _uiState.value.currentPath ?: return
        val root = _uiState.value.rootPath ?: return
        
        if (current.absolutePath != root.absolutePath) {
            current.parentFile?.let { loadDirectory(context, it) }
        }
    }

    fun deleteFile(context: Context, file: File) {
        viewModelScope.launch {
            if (file.exists()) {
                file.delete()
                // If it's a state, delete the associated screenshot
                if (file.name.contains(".state")) {
                    val png = File("${file.absolutePath}.png")
                    if (png.exists()) png.delete()
                }
                
                // Refresh views
                _uiState.value.currentPath?.let { loadDirectory(context, it) }
                // Note: Deep scan refresh would require re-calling initialize or a sub-portion.
                // For simplicity, we assume the user is in the "Explorer" or we reload current folder.
            }
        }
    }

    fun createBackup(file: File) {
        viewModelScope.launch {
            try {
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val backupFile = File("${file.absolutePath}.$timestamp.bak")
                file.copyTo(backupFile)
                // Refresh
                _uiState.value.currentPath?.let { /* Trigger refresh if needed */ }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Backup failed: ${e.message}") }
            }
        }
    }
}
