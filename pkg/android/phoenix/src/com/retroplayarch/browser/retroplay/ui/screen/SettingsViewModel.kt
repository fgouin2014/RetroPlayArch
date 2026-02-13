package com.retroplayarch.browser.retroplay.ui.screen

import android.app.Application
import android.content.Context
import android.util.Log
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
import com.retroplayarch.browser.retroplay.GameDataManager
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
    /**
     * Starts the library scan process.
     */
    fun startScan(rootDir: File, target: GameDataManager.ScanTarget = GameDataManager.ScanTarget.ALL) {
        val targetLabel = when (target) {
            GameDataManager.ScanTarget.CONSOLES -> "Consoles"
            GameDataManager.ScanTarget.ARCADES -> "Arcades"
            GameDataManager.ScanTarget.ALL -> "Full"
        }
        _uiState.value = _uiState.value.copy(
            isScanning = true, 
            scanProgressMessage = "Initializing $targetLabel scan..."
        )
        
        viewModelScope.launch(Dispatchers.IO) {
            // Ensure latest Kiosk config is used
            com.retroplayarch.browser.retroplay.ConfigFileHelper.ensureKioskSource(getApplication(), force = true)
            // STEP 1: File System Scan
            val result = PlaylistScanner.scanDirectory(getApplication(), rootDir, target) { status ->
                _uiState.value = _uiState.value.copy(scanProgressMessage = status)
            }
            
            // Persist this path as the "official" ROMs directory
            prefs.edit().putString("last_scan_path", rootDir.absolutePath).apply()
            
            // Auto-sync the database after scan to apply new metadata
            _uiState.update { it.copy(scanProgressMessage = "Synchronisation ($targetLabel)...") }
            
            // Clear cache AGAIN to ensure we read the fresh LPL files
            GameDataManager.clearCache()
            
            var lastUpdate = 0L
            
            // STEP 2: Metadata Sync (Targeted vs Full)
            // If the scanner explicitly updated specific playlists, we ONLY sync those.
            // This prevents "scanning NES" when you only touched "GBC".
            if (result.updatedPlaylistNames.isNotEmpty()) {
                result.updatedPlaylistNames.forEach { playlistName ->
                    _uiState.update { it.copy(scanProgressMessage = "Sync: $playlistName") }
                    com.retroplayarch.browser.retroplay.GameDataManager.syncDatabase(
                        getApplication(),
                        target = target,
                        forceRefresh = true,
                        specificPlaylist = playlistName
                    ) { status ->
                        // Optional inner progress
                    }
                }
            } else {
                // Fallback: If no playlists updated (or legacy/full scan), do standard sync
                // But only if we actually found something or if it's a full scan request
                if (target == GameDataManager.ScanTarget.ALL || result.totalGames > 0) {
                     com.retroplayarch.browser.retroplay.GameDataManager.syncDatabase(
                        getApplication(), 
                        target = target,
                        forceRefresh = true
                    ) { status ->
                        val now = System.currentTimeMillis()
                        if (now - lastUpdate > 100) { 
                            _uiState.update { it.copy(scanProgressMessage = status) }
                            lastUpdate = now
                        }
                    }
                } else {
                     _uiState.update { it.copy(scanProgressMessage = "Aucun changement détecté.") }
                }
            }
            
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    scanResult = result
                )
            }
        }
    }

    fun scanConsoles(rootDir: File) {
        _uiState.value = _uiState.value.copy(
            isScanning = true, 
            scanProgressMessage = "Scanning Consoles (Direct DB)..."
        )
        
        viewModelScope.launch(Dispatchers.IO) {
            // Ensure latest Kiosk config is used
            com.retroplayarch.browser.retroplay.ConfigFileHelper.ensureKioskSource(getApplication(), force = true)
            
            // DIRECT DB SCAN (No LPLs)
            val result = com.retroplayarch.browser.retroplay.scan.RomDiscoveryScanner.scanDirectory(
                getApplication(), 
                rootDir.absolutePath, 
                "ALL_CONSOLES"
            ) { current, total, file ->
                _uiState.update { it.copy(scanProgressMessage = "Scanning ($current/$total): $file") }
            }
            
            // Trigger UI Refresh
            _uiState.update { it.copy(scanProgressMessage = "Refreshing Dashboard...") }
            GameDataManager.refreshUiData(getApplication())
            
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    scanProgressMessage = "Scan Complete: ${result.discovered} games added.",
                    // We don't populate scanResult (legacy LPL stats) but we show a toaster or message
                    dumpMessage = "Scan terminé : ${result.discovered} jeux ajoutés (Direct DB)"
                )
                refreshStatus()
            }
        }
    }
    fun scanArcades(rootDir: File) = startScan(rootDir, GameDataManager.ScanTarget.ARCADES)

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
                // Also refresh Kiosk config during Sync
                com.retroplayarch.browser.retroplay.ConfigFileHelper.ensureKioskSource(getApplication(), force = true)
                
                var lastUpdate = 0L
                com.retroplayarch.browser.retroplay.GameDataManager.syncDatabase(getApplication(), forceRefresh = true) { status ->
                    val now = System.currentTimeMillis()
                    if (now - lastUpdate > 100) {
                        _uiState.update { it.copy(scanProgressMessage = status) }
                        lastUpdate = now
                    }
                }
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

    /**
     * Simple database clear - wipes DB tables and cache only.
     * No automatic rescan/reconstruction. Useful for testing migrations.
     */
    fun clearDatabase() {
        _uiState.update { it.copy(isScanning = true, scanProgressMessage = "Clearing database...") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<Application>()
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
                db.clearAllTables()
                GameDataManager.clearCache()
                
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = "Database cleared successfully.",
                        needsRestart = true
                    ) }
                    refreshStatus()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = "Error clearing database: ${e.message}"
                    ) }
                }
            }
        }
    }

    /**
     * Complete reset: Wipe DB, Clear Cache, Full Re-Sync.
     */
    fun masterReset() {
        _uiState.update { it.copy(isScanning = true, scanProgressMessage = "Réinitialisation complète...") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<Application>()
                
                // Refresh kiosk config from assets (ensure latest version is used)
                com.retroplayarch.browser.retroplay.ConfigFileHelper.ensureKioskSource(context, force = true)
                
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
                db.clearAllTables()
                GameDataManager.clearCache()

                // Physically delete LPL files to force a clean reconstruction
                val externalRoot = android.os.Environment.getExternalStorageDirectory()
                val playlistDirs = mutableSetOf<File>()
                playlistDirs.add(File(externalRoot, "retroplayarch/playlists"))
                
                val configDirRaw = com.retroplayarch.browser.retroplay.ConfigFileHelper.readConfigValue(context, "playlist_directory")
                if (!configDirRaw.isNullOrEmpty() && configDirRaw != "default") {
                    playlistDirs.add(File(configDirRaw))
                }

                playlistDirs.forEach { dir ->
                    if (dir.exists()) {
                        dir.listFiles { _, name -> name.endsWith(".lpl") }?.forEach { file ->
                            val name = file.name.lowercase()
                            if (name != "content_favorites.lpl" && name != "content_history.lpl") {
                                file.delete()
                            }
                        }
                        // Also check builtin subfolder
                        val builtin = File(dir, "builtin")
                        if (builtin.exists()) {
                            builtin.listFiles { _, name -> name.endsWith(".lpl") }?.forEach { file ->
                                val name = file.name.lowercase()
                                if (name != "content_favorites.lpl" && name != "content_history.lpl") {
                                    file.delete()
                                }
                            }
                        }
                    }
                }

                // NEW: Trigger a fresh scan after deletion to reconstruct playlists
                var romsDirPath = prefs.getString("last_scan_path", "")
                
                // FALLBACK: If we don't have a saved path, try the default location
                if (romsDirPath.isNullOrEmpty()) {
                    val defaultRoms = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/roms")
                    if (defaultRoms.exists() && defaultRoms.isDirectory) {
                        romsDirPath = defaultRoms.absolutePath
                        Log.d("SettingsViewModel", "No persisted scan path, falling back to: $romsDirPath")
                    }
                }

                if (!romsDirPath.isNullOrEmpty()) {
                    val romsDir = File(romsDirPath)
                    if (romsDir.exists() && romsDir.isDirectory()) {
                        Log.i("SettingsViewModel", "Master Reset: Auto-scanning $romsDirPath")
                        _uiState.update { it.copy(scanProgressMessage = "Re-scanning ROMs: ${romsDir.name}...") }
                        PlaylistScanner.scanDirectory(context, romsDir) { status ->
                            _uiState.update { it.copy(scanProgressMessage = status) }
                        }
                    } else {
                        Log.w("SettingsViewModel", "Master Reset: ROMs directory not found at $romsDirPath")
                    }
                } else {
                    Log.w("SettingsViewModel", "Master Reset: Could not find any ROMs directory to scan.")
                }

                // IMPORTANT: Clear cache AFTER scanning to ensure syncDatabase sees the new files
                Log.d("SettingsViewModel", "Master Reset: Clearing cache and syncing database.")
                GameDataManager.clearCache()
                
                var lastUpdate = 0L
                GameDataManager.syncDatabase(context, forceRefresh = true) { status ->
                    val now = System.currentTimeMillis()
                    if (now - lastUpdate > 100) {
                        _uiState.update { it.copy(scanProgressMessage = status) }
                        lastUpdate = now
                    }
                }
                
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = "Master Reset terminé. Votre bibliothèque a été reconstruite.",
                        needsRestart = true
                    ) }
                    refreshStatus()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = "Erreur lors du Master Reset: ${e.message}"
                    ) }
                }
            }
        }
    }

    fun clearRestartRequest() {
        _uiState.update { it.copy(needsRestart = false) }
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
    val dumpMessage: String = "",
    val needsRestart: Boolean = false
)
