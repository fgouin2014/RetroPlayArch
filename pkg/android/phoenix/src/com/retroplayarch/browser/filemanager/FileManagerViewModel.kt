package com.retroplayarch.browser.filemanager

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * ViewModel for the File Manager.
 * Handles dual-path navigation (Internal/External), selection, and clipboard operations.
 */
class FileManagerViewModel(application: Application) : AndroidViewModel(application) {

    private val rootInternal = File(application.applicationInfo.dataDir)
    private val rootExternal = Environment.getExternalStorageDirectory()

    private val _uiState = MutableStateFlow(FileManagerUiState(
        currentPathInternal = rootInternal,
        currentPathExternal = rootExternal
    ))
    val uiState: StateFlow<FileManagerUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun setTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
        refresh()
    }

    fun navigateTo(file: File) {
        _uiState.update { 
            if (it.selectedTab == 0) it.copy(currentPathInternal = file)
            else it.copy(currentPathExternal = file)
        }
        exitSelection()
        refresh()
    }

    fun navigateUp() {
        val current = if (_uiState.value.selectedTab == 0) _uiState.value.currentPathInternal else _uiState.value.currentPathExternal
        val root = if (_uiState.value.selectedTab == 0) rootInternal else rootExternal
        
        val parent = current.parentFile
        if (parent != null && parent.absolutePath.startsWith(root.absolutePath)) {
            navigateTo(parent)
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val current = if (_uiState.value.selectedTab == 0) _uiState.value.currentPathInternal else _uiState.value.currentPathExternal
            _uiState.update { it.copy(isLoading = true) }
            
            val items = withContext(Dispatchers.IO) {
                val files = current.listFiles() ?: emptyArray()
                files.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                    .map { 
                        FileItem(it, it.isDirectory, it.name, it.lastModified(), if (it.isDirectory) 0 else it.length()) 
                    }
            }
            
            _uiState.update { 
                it.copy(
                    isLoading = false,
                    files = items,
                    clipboardHasContent = FileClipboard.hasContent()
                )
            }
        }
    }

    // --- SELECTION ---

    fun toggleSelection(file: File) {
        _uiState.update { state ->
            val newSelection = state.selectedFiles.toMutableSet()
            if (newSelection.contains(file)) {
                newSelection.remove(file)
            } else {
                newSelection.add(file)
            }
            state.copy(selectedFiles = newSelection)
        }
    }

    fun exitSelection() {
        _uiState.update { it.copy(selectedFiles = emptySet()) }
    }

    // --- CLIPBOARD ---

    fun copySelected() {
        FileClipboard.copy(_uiState.value.selectedFiles.toList())
        exitSelection()
        refresh()
    }

    fun cutSelected() {
        FileClipboard.cut(_uiState.value.selectedFiles.toList())
        exitSelection()
        refresh()
    }

    fun deleteSelected() {
        val selected = _uiState.value.selectedFiles.toList()
        viewModelScope.launch(Dispatchers.IO) {
            selected.forEach { it.deleteRecursively() }
            withContext(Dispatchers.Main) {
                exitSelection()
                refresh()
            }
        }
    }

    fun paste() {
        val sources = FileClipboard.getFiles()
        val op = FileClipboard.getOperation()
        val dest = if (_uiState.value.selectedTab == 0) _uiState.value.currentPathInternal else _uiState.value.currentPathExternal
        
        if (sources.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                sources.forEach { src ->
                    val target = File(dest, src.name)
                    if (src.isDirectory) {
                        src.copyRecursively(target, overwrite = true)
                    } else {
                        src.copyTo(target, overwrite = true)
                    }
                    if (op == FileClipboard.Operation.CUT) {
                        src.deleteRecursively()
                    }
                }
                if (op == FileClipboard.Operation.CUT) {
                    FileClipboard.clear()
                }
                withContext(Dispatchers.Main) {
                    refresh()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun isRoot(): Boolean {
        val current = if (_uiState.value.selectedTab == 0) _uiState.value.currentPathInternal else _uiState.value.currentPathExternal
        val root = if (_uiState.value.selectedTab == 0) rootInternal else rootExternal
        return current.absolutePath == root.absolutePath
    }

    fun getInternalRoot(): File = rootInternal

    fun renameSelected(newName: String) {
        val selected = _uiState.value.selectedFiles.firstOrNull() ?: return
        viewModelScope.launch {
            try {
                val renamed = withContext(Dispatchers.IO) {
                    val parent = selected.parentFile ?: return@withContext false
                    val target = File(parent, newName)
                    if (target.exists()) return@withContext false
                    selected.renameTo(target)
                }
                
                if (renamed) {
                    exitSelection()
                    refresh()
                } else {
                    _uiState.update { it.copy(errorMessage = "Impossible de renommer le fichier (le nom existe peut-être déjà).") }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Erreur lors du renommage: ${e.message}") }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}

data class FileManagerUiState(
    val selectedTab: Int = 0, // 0: Internal, 1: External
    val currentPathInternal: File,
    val currentPathExternal: File,
    val files: List<FileItem> = emptyList(),
    val selectedFiles: Set<File> = emptySet(),
    val isLoading: Boolean = false,
    val clipboardHasContent: Boolean = false,
    val errorMessage: String? = null
)
