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
import com.retroplayarch.browser.retroplay.PlaylistManager
import com.retroplayarch.browser.preferences.util.ConfigFile
import java.io.File
import kotlinx.coroutines.flow.update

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

    private var repairJob: kotlinx.coroutines.Job? = null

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
            
            // Read current paths from retroarch.cfg
            val configPath = UserPreferences.getDefaultConfigPath(getApplication())
            val config = ConfigFile(configPath)
            
            val playlistDir = config.getString("playlist_directory") ?: "Default"
            val thumbnailsDir = config.getString("thumbnails_directory") ?: "Default"
            val romsDir = prefs.getString("last_scan_path", "/storage/emulated/0/RetroPlay/roms") ?: ""

            _uiState.value = _uiState.value.copy(
                installedCoresLabel = if (count > 0) "$count cores installed" else "Download & update cores",
                currentThemeLabel = "Current: $themeLabel",
                currentThemeValue = theme,
                playlistDir = playlistDir,
                thumbnailsDir = thumbnailsDir,
                romsDir = romsDir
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
                val updates = mapOf(
                    "ozone_menu_color_theme" to ozoneThemeId,
                    "materialui_menu_color_theme" to materialuiThemeId
                )
                ConfigFile.writeSurgically(configPath, updates)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * Updates an arbitrary config value in retroarch.cfg
     */
    fun updateConfigValue(key: String, value: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val configPath = UserPreferences.getDefaultConfigPath(getApplication())
                ConfigFile.writeSurgically(configPath, mapOf(key to value))
                withContext(Dispatchers.Main) {
                    refreshStatus()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * Updates the ROMs reference directory (stored in Phoenix prefs)
     */
    fun updateRomsDir(path: String) {
        prefs.edit().putString("last_scan_path", path).apply()
        refreshStatus()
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
            
            // Auto-sync the database after scan to apply new metadata (arcade buttons, etc)
            _uiState.update { it.copy(scanProgressMessage = "Synchronisation de la base de données...") }
            com.retroplayarch.browser.retroplay.GameDataManager.syncDatabase(getApplication(), forceRefresh = true)
            
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    scanResult = result
                )
            }
        }
    }

    /**
     * Starts the async playlist repair process.
     */
    fun startRepair(newBaseDir: File) {
        _uiState.value = _uiState.value.copy(
            isRepairing = true, 
            repairStatus = "Démarrage de la réparation...",
            repairResult = null
        )
        
        repairJob = viewModelScope.launch {
            try {
                val result = PlaylistManager.fixPathsBase(getApplication(), newBaseDir) { status ->
                    _uiState.value = _uiState.value.copy(repairStatus = status)
                }
                
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        isRepairing = false,
                        repairResult = result
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        isRepairing = false,
                        repairStatus = "Opération annulée."
                    )
                }
                throw e
            } finally {
                repairJob = null
            }
        }
    }

    fun cancelRepair() {
        repairJob?.cancel()
        _uiState.value = _uiState.value.copy(isRepairing = false)
    }

    fun clearRepairResult() {
        _uiState.value = _uiState.value.copy(repairResult = null)
    }

    fun clearScanResult() {
        _uiState.value = _uiState.value.copy(scanResult = null)
    }

    fun dumpConfig(): String {
        return UserPreferences.dumpConfigToExternal(getApplication())
    }

    /**
     * Dumps the Room database files to external storage for backup/inspection.
     */
    fun dumpDatabase() {
        _uiState.update { it.copy(isDumping = true, dumpMessage = "Préparation du dump...") }
        
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val dbFile = getApplication<Application>().getDatabasePath("game_database")
                val dbShm = File(dbFile.absolutePath + "-shm")
                val dbWal = File(dbFile.absolutePath + "-wal")
                
                val targetDir = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/backups")
                if (!targetDir.exists()) targetDir.mkdirs()
                
                val filesToDump = listOf(dbFile, dbShm, dbWal)
                var successCount = 0
                
                filesToDump.forEach { source ->
                    if (source.exists()) {
                        val target = File(targetDir, source.name + ".db")
                        source.inputStream().use { input ->
                            target.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        successCount++
                    }
                }
                
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isDumping = false,
                        dumpMessage = "Succès: $successCount fichiers extraits vers ${targetDir.name}"
                    ) }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isDumping = false,
                        dumpMessage = "Erreur: ${e.message}"
                    ) }
                }
            }
        }
    }

    /**
     * Forces a full synchronization between LPL files and Room DB,
     * re-applying all metadata (arcade mappings, etc).
     */
    fun forceSyncDatabase() {
        _uiState.update { it.copy(isScanning = true, scanProgressMessage = "Force Sync starting...") }
        
        viewModelScope.launch(Dispatchers.IO) {
            try {
                com.retroplayarch.browser.retroplay.GameDataManager.syncDatabase(getApplication(), forceRefresh = true)
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        scanProgressMessage = "Sync Complete!",
                        dumpMessage = "Base de données synchronisée avec succès."
                    ) }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = "Erreur lors de la synchro: ${e.message}"
                    ) }
                }
            }
        }
    }

    fun clearDumpStatus() {
        _uiState.update { it.copy(dumpMessage = "") }
    }

    /**
     * Purges all Room database tables.
     */
    fun flushDatabase() {
        _uiState.update { it.copy(isScanning = true, scanProgressMessage = "Purge de la base de données...") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(getApplication())
                db.clearAllTables()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = "Base de données vidée avec succès."
                    ) }
                    refreshStatus()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = "Erreur lors du flush: ${e.message}"
                    ) }
                }
            }
        }
    }
}

/**
 * UI State for Settings Screen.
 */
data class SettingsUiState(
    val installedCoresLabel: String = "Loading...",
    val currentThemeLabel: String = "Loading...",
    val currentThemeValue: String = "red",
    val playlistDir: String = "Loading...",
    val thumbnailsDir: String = "Loading...",
    val romsDir: String = "Loading...",
    val isScanning: Boolean = false,
    val scanProgressMessage: String = "",
    val scanResult: PlaylistScanner.ScanResult? = null,
    val isRepairing: Boolean = false,
    val repairStatus: String = "",
    val repairResult: Pair<Int, Int>? = null,
    val isDumping: Boolean = false,
    val dumpMessage: String = ""
)
