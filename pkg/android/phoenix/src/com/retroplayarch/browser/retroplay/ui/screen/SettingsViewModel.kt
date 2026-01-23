package com.retroplayarch.browser.retroplay.ui.screen

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.CoreDownloader
import com.retroplayarch.browser.retroplay.PlaylistScanner
import com.retroplayarch.browser.preferences.util.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * ViewModel for the Settings Screen.
 * Handles theme persistence, library scanning, and status updates.
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val PREFS_NAME = "RetroPlayPrefs"
    private val KEY_THEME = "selected_theme"
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        refreshStatus()
    }

    /**
     * Refreshes dynamic status symbols (installed cores, etc)
     */
    fun refreshStatus() {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                CoreDownloader.getInstalledCores(getApplication()).size
            }
            val theme = prefs.getString(KEY_THEME, "red") ?: "red"
            val themeLabel = when (theme) {
                "amber" -> "K.A.R.R. (Amber)"
                "green" -> "Matrix (Green)"
                "gray" -> "GLaDOS (Monochrome)"
                else -> "K.I.T.T. (Red)"
            }
            
            _uiState.value = _uiState.value.copy(
                installedCoresLabel = if (count > 0) "$count cores installed" else "Download & update cores",
                currentThemeLabel = "Current: $themeLabel",
                currentThemeValue = theme
            )
        }
    }

    /**
     * Updates the theme and syncs with RetroArch config.
     */
    fun selectTheme(themeValue: String) {
        prefs.edit().putString(KEY_THEME, themeValue).apply()
        syncRetroArchTheme(themeValue)
        refreshStatus()
    }

    /**
     * Syncs the Phoenix theme with RetroArch's internal menu themes (Ozone/GLUI).
     */
    private fun syncRetroArchTheme(themeValue: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val ozoneThemeId = when (themeValue) {
                "red" -> "13"
                "amber" -> "3"
                "green" -> "21"
                "gray" -> "2"
                else -> "0"
            }
            val materialuiThemeId = when (themeValue) {
                "red" -> "19"
                "amber" -> "11"
                "green" -> "21"
                "gray" -> "10"
                else -> "0"
            }

            try {
                val configPath = UserPreferences.getDefaultConfigPath(getApplication())
                val configFile = File(configPath)
                if (configFile.exists()) {
                    val lines = configFile.readLines().toMutableList()
                    var replacedOzone = false
                    var replacedGlui = false
                    val newOzoneLine = "ozone_menu_color_theme = \"$ozoneThemeId\""
                    val newGluiLine = "materialui_menu_color_theme = \"$materialuiThemeId\""

                    for (i in lines.indices) {
                        val line = lines[i].trim()
                        if (line.startsWith("ozone_menu_color_theme =")) {
                            lines[i] = newOzoneLine
                            replacedOzone = true
                        } else if (line.startsWith("materialui_menu_color_theme =")) {
                            lines[i] = newGluiLine
                            replacedGlui = true
                        }
                    }
                    if (!replacedOzone) lines.add(newOzoneLine)
                    if (!replacedGlui) lines.add(newGluiLine)
                    configFile.writeText(lines.joinToString("\n"))
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * Starts the library scan process.
     */
    fun startScan(rootDir: File) {
        _uiState.value = _uiState.value.copy(isScanning = true, scanProgressMessage = "Initializing scan...")
        
        viewModelScope.launch(Dispatchers.IO) {
            val result = PlaylistScanner.scanDirectory(getApplication(), rootDir) { status ->
                _uiState.value = _uiState.value.copy(scanProgressMessage = status)
            }
            
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    scanResult = result
                )
            }
        }
    }

    fun clearScanResult() {
        _uiState.value = _uiState.value.copy(scanResult = null)
    }

    fun dumpConfig(): String {
        return UserPreferences.dumpConfigToExternal(getApplication())
    }
}

/**
 * UI State for Settings Screen.
 */
data class SettingsUiState(
    val installedCoresLabel: String = "Loading...",
    val currentThemeLabel: String = "Loading...",
    val currentThemeValue: String = "red",
    val isScanning: Boolean = false,
    val scanProgressMessage: String = "",
    val scanResult: PlaylistScanner.ScanResult? = null
)
