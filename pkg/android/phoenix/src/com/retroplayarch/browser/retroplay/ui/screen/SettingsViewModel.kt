package com.retroplayarch.browser.retroplay.ui.screen

import android.app.Application
import android.content.Context
import android.os.Environment
import android.util.Log
import android.os.Build
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.CoreDownloader
import com.retroplayarch.browser.retroplay.PlaylistManager
import com.retroplayarch.browser.retroplay.GameDataManager
import com.retroplayarch.browser.retroplay.scan.RomDiscoveryScanner
import com.retroplayarch.browser.retroplay.scan.ScanStatusProvider
import com.retroplayarch.browser.preferences.util.ConfigFile
import com.retroplayarch.browser.preferences.util.UserPreferences
import java.io.File
import com.retroplayarch.browser.retroplay.util.RegionTagManager
import com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils
import com.retroplayarch.browser.retroplay.util.LanguageManager
import com.retroplayarch.browser.retroplay.util.AppLanguage
import com.retroplayarch.browser.retroplay.ui.common.UiEvent
import com.retroplayarch.R

/**
 * Scan Result for modern Phoenix Scanner
 */
data class PhoenixScanResult(
    val totalGames: Int,
    val newGames: Int,
    val errors: List<String> = emptyList(),
    val skippedFiles: List<String> = emptyList()
)

/**
 * PHOENIX V15.3: Professional Dialog Management
 */
enum class SettingsDialog {
    ROM_DISCOVERY,
    METADATA_ENRICHMENT,
    SCREEN_SCRAPER,
    RECONCILE,
    THEME,
    RESET_CONFIRM_1,
    RESET_CONFIRM_2,
    CLEAR_DB_CONFIRM,
    RESET_OPTIONS,
    DIRECTORY_PICKER,
    CONFIG_DUMP,
    LEGACY_SCAN_OPTIONS,
    DEBUG_MENU,
    LANGUAGE_SELECTOR
}

/**
 * ViewModel for the Settings Screen.
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val PREFS_NAME = "RetroPlayPrefs"
    private val KEY_THEME = "selected_theme"
    private val KEY_KIOSK_MODE = "kiosk_mode_enabled"
    private val KEY_SHOW_FAILURES = "show_failed_enrichments"
    private val KEY_WEB_SERVER = "web_server_enabled"
    
    companion object {
        private const val TAG = "SettingsVM"
    }
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val languageManager = LanguageManager(application)

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _uiEvents = Channel<UiEvent>()
    val uiEvents = _uiEvents.receiveAsFlow()

    fun sendUiEvent(event: UiEvent) {
        viewModelScope.launch {
            _uiEvents.send(event)
        }
    }

    // Special internal bridge for Screen-level logic (Legacy support)
    suspend fun uiEvents_internal_send(event: UiEvent) {
        _uiEvents.send(event)
    }

    // Professional Dialog State Management
    private val _activeDialog = MutableStateFlow<SettingsDialog?>(null)
    val activeDialog: StateFlow<SettingsDialog?> = _activeDialog.asStateFlow()

    fun showDialog(dialog: SettingsDialog) {
        _activeDialog.value = dialog
    }

    fun dismissDialog() {
        _activeDialog.value = null
    }

    private var repairJob: kotlinx.coroutines.Job? = null

    init {
        refreshStatus()
        observeScanEvents()
    }

    private fun observeScanEvents() {
        viewModelScope.launch {
            ScanStatusProvider.taskEvents.collect { event ->
                _uiState.update { it.copy(completionMessage = event.summary) }
            }
        }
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
                installedCoresLabel = if (count > 0) getApplication<Application>().getString(R.string.msg_count_cores, count) else getApplication<Application>().getString(R.string.drawer_online_updater),
                currentThemeLabel = getApplication<Application>().getString(R.string.current_theme, themeLabel),
                currentThemeValue = theme,
                playlistDir = playlistDir,
                thumbnailsDir = thumbnailsDir,
                romsDir = romsDir,
                isKioskModeEnabled = prefs.getBoolean(KEY_KIOSK_MODE, true),
                showFailuresEnabled = prefs.getBoolean(KEY_SHOW_FAILURES, true),
                isWebServerEnabled = prefs.getBoolean(KEY_WEB_SERVER, false),
                currentLanguage = languageManager.currentLanguage
            )
        }
    }

    private fun startProcessing(message: String) {
        _uiState.update { it.copy(isProcessing = true, processingMessage = message, processingProgress = 0f) }
    }

    private fun updateProgress(message: String, progress: Float) {
        _uiState.update { it.copy(processingMessage = message, processingProgress = progress) }
    }

    private fun endProcessing(message: String) {
        _uiState.update { it.copy(isProcessing = false, processingMessage = "", processingProgress = 0f, completionMessage = message) }
    }

    fun clearCompletionMessage() {
        _uiState.update { it.copy(completionMessage = null) }
    }

    /**
     * Toggles Kiosk Mode state.
     */
    fun setKioskMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KIOSK_MODE, enabled).apply()
        _uiState.update { it.copy(isKioskModeEnabled = enabled) }
    }

    /**
     * Toggles whether games that failed enrichment should be shown.
     */
    fun setShowFailures(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_FAILURES, enabled).apply()
        _uiState.update { it.copy(showFailuresEnabled = enabled) }
        // Force refresh UI globally if possible, or ViewModels will pick it up on next load/collect
    }

    /**
     * Toggles Web Server state.
     */
    fun setWebServerEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WEB_SERVER, enabled).apply()
        _uiState.update { it.copy(isWebServerEnabled = enabled) }
        
        // If enabling, trigger a background indexing to ensure it's ready
        if (enabled) {
            com.retroplayarch.browser.retroplay.service.WebServerService.generateAll(getApplication())
        }
    }

    /**
     * Manually rebuilds the web server index.
     */
    fun rebuildWebIndex() {
        _uiState.update { it.copy(isScanning = true, scanProgressMessage = getApplication<Application>().getString(R.string.status_web_index)) }
        viewModelScope.launch(Dispatchers.IO) {
            com.retroplayarch.browser.retroplay.service.WebServerService.generateAll(getApplication())
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(
                    isScanning = false,
                    dumpMessage = getApplication<Application>().getString(R.string.msg_web_index_success)
                ) }
            }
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
     * Updates the app language and triggers a refresh.
     */
    fun selectLanguage(language: AppLanguage) {
        languageManager.currentLanguage = language
        _uiState.update { it.copy(currentLanguage = language) }
        // Note: Actual locale application happens at Activity level via attachBaseContext
        // To apply immediately, we'll need to trigger an activity recreation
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
        val systemFilter = when (target) {
            GameDataManager.ScanTarget.CONSOLES -> "ALL_CONSOLES"
            GameDataManager.ScanTarget.ARCADES -> "ALL_ARCADES"
            GameDataManager.ScanTarget.ALL -> null
        }
        
        _uiState.value = _uiState.value.copy(
            isScanning = true, 
            scanProgressMessage = getApplication<Application>().getString(R.string.status_scanning)
        )
        
        viewModelScope.launch(Dispatchers.IO) {
            // Ensure latest Kiosk config is used
            com.retroplayarch.browser.retroplay.ConfigFileHelper.ensureKioskSource(getApplication(), force = true)
            
            // STEP 1: Direct File System to Database Scan
            val result = RomDiscoveryScanner.scanDirectory(
                getApplication(), 
                rootDir.absolutePath, 
                systemFilter
            ) { current, total, file ->
                _uiState.update { it.copy(scanProgressMessage = getApplication<Application>().getString(R.string.status_scanning) + " ($current/$total): $file") }
            }
            
            // Persist this path as the "official" ROMs directory
            prefs.edit().putString("last_scan_path", rootDir.absolutePath).apply()
            
            // Trigger UI Refresh
            _uiState.update { it.copy(scanProgressMessage = getApplication<Application>().getString(R.string.status_scanning)) }
            GameDataManager.refreshUiData(getApplication())
            
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    scanResult = PhoenixScanResult(
                        totalGames = result.discovered,
                        newGames = result.discovered, // Simplified for now
                        errors = result.errors,
                        skippedFiles = result.skipped
                    )
                )
                refreshStatus()
            }
        }
    }

    fun scanConsoles(rootDir: File) {
        _uiState.value = _uiState.value.copy(
            isScanning = true, 
            scanProgressMessage = getApplication<Application>().getString(R.string.status_scanning)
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
                _uiState.update { it.copy(scanProgressMessage = getApplication<Application>().getString(R.string.status_scanning) + " ($current/$total): $file") }
            }
            
            // Trigger UI Refresh
            _uiState.update { it.copy(scanProgressMessage = getApplication<Application>().getString(R.string.status_scanning)) }
            GameDataManager.refreshUiData(getApplication())
            
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    scanProgressMessage = getApplication<Application>().getString(R.string.msg_scan_complete, result.discovered),
                    dumpMessage = getApplication<Application>().getString(R.string.msg_scan_complete, result.discovered)
                )
                refreshStatus()
            }
        }
    }
    fun scanArcades(rootDir: File) {
        _uiState.value = _uiState.value.copy(
            isScanning = true, 
            scanProgressMessage = getApplication<Application>().getString(R.string.status_scanning)
        )
        
        viewModelScope.launch(Dispatchers.IO) {
            // Ensure latest Kiosk config is used
            com.retroplayarch.browser.retroplay.ConfigFileHelper.ensureKioskSource(getApplication(), force = true)
            
            // DIRECT DB SCAN
            val result = com.retroplayarch.browser.retroplay.scan.RomDiscoveryScanner.scanDirectory(
                getApplication(), 
                rootDir.absolutePath, 
                "ALL_ARCADES"
            ) { current, total, file ->
                _uiState.update { it.copy(scanProgressMessage = getApplication<Application>().getString(R.string.status_scanning) + " ($current/$total): $file") }
            }
            
            // Trigger UI Refresh
            _uiState.update { it.copy(scanProgressMessage = getApplication<Application>().getString(R.string.status_scanning)) }
            GameDataManager.refreshUiData(getApplication())
            
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    scanProgressMessage = getApplication<Application>().getString(R.string.msg_scan_complete, result.discovered),
                    dumpMessage = getApplication<Application>().getString(R.string.msg_scan_complete, result.discovered)
                )
                refreshStatus()
            }
        }
    }

    /**
     * Starts the async playlist repair process.
     */
    fun startRepair(newBaseDir: File) {
        _uiState.value = _uiState.value.copy(
            isRepairing = true, 
            repairStatus = getApplication<Application>().getString(R.string.status_repairing),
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
                        repairStatus = getApplication<Application>().getString(R.string.cancel)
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
        _uiState.update { it.copy(isDumping = true, dumpMessage = getApplication<Application>().getString(R.string.status_maintenance)) }
        
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val dbFile = getApplication<Application>().getDatabasePath("PhoenixLibrary")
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
                        dumpMessage = getApplication<Application>().getString(R.string.msg_repair_complete, successCount, filesToDump.size)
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
     * Delegates to ScanService for background execution (Phase 16.1)
     */
    fun forceSyncDatabase() {
        val context = getApplication<android.app.Application>()
        com.retroplayarch.browser.retroplay.service.ScanService.startDatabaseSync(context)
    }

    fun clearDumpStatus() {
        _uiState.update { it.copy(dumpMessage = "") }
    }

    /**
     * Updates the diagnostic dump message.
     */
    fun updateConfigDump(text: String) {
        _uiState.update { it.copy(dumpMessage = text) }
    }

    /**
     * Trigger a scan audit dump.
     */
    fun dumpScanAudit(context: Context) {
        _uiState.update { it.copy(isScanning = true, scanProgressMessage = getApplication<Application>().getString(R.string.status_maintenance)) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                com.retroplayarch.browser.retroplay.service.ScanService.startCleanup(context)
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = getApplication<Application>().getString(R.string.msg_web_index_success) // Reusing general success or need more specific
                    ) }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = "Erreur Audit : ${e.message}"
                    ) }
                }
            }
        }
    }

    /**
     * Purges all Room database tables.
     */
    fun flushDatabase() {
        _uiState.update { it.copy(isScanning = true, scanProgressMessage = getApplication<Application>().getString(R.string.status_db_purge)) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(getApplication())
                db.clearAllTables()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = getApplication<Application>().getString(R.string.msg_db_cleared)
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
                        dumpMessage = getApplication<Application>().getString(R.string.msg_db_cleared),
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
        _uiState.update { it.copy(isScanning = true, scanProgressMessage = getApplication<Application>().getString(R.string.status_master_reset)) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<Application>()
                
                // 1. Clear Database
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
                db.clearAllTables()
                
                // 2. Clear Cache
                GameDataManager.clearCache()
                
                // 3. Delete all generated LPL files (to force a clean reconstruct)
                val configPath = UserPreferences.getDefaultConfigPath(context)
                val config = ConfigFile(configPath)
                val playlistDirSetting = config.getString("playlist_directory")
                
                val possiblePlaylistDirs = mutableSetOf<File>()
                if (!playlistDirSetting.isNullOrEmpty() && playlistDirSetting != "default") {
                    possiblePlaylistDirs.add(File(playlistDirSetting))
                }
                
                // Add standard Phoenix/RetroArch paths
                val externalRootPath = Environment.getExternalStorageDirectory().absolutePath
                possiblePlaylistDirs.add(File(externalRootPath, "retroplayarch/playlists"))
                possiblePlaylistDirs.add(File(externalRootPath, "retroplayarch/playlists/builtin"))
                possiblePlaylistDirs.add(File(externalRootPath, "retroplayarch")) // Some old versions put LPLs here

                possiblePlaylistDirs.forEach { dir ->
                    if (dir.exists() && dir.isDirectory) {
                        Log.d(TAG, "Cleaning playlists in: ${dir.absolutePath}")
                        dir.listFiles { f -> f.extension == "lpl" }?.forEach { 
                            Log.d(TAG, "Deleting zombie playlist: ${it.name}")
                            it.delete() 
                        }
                    }
                }

                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = getApplication<Application>().getString(R.string.msg_master_reset_success),
                        needsRestart = true
                    ) }
                    refreshStatus()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = "Erreur Master Reset: ${e.message}"
                    ) }
                }
            }
        }
    }

    /**
     * Scans the database and removes entries where the physical file no longer exists.
     * Delegates to ScanService for background execution (Phase 16.1)
     */
    fun removeOrphans() {
        val context = getApplication<android.app.Application>()
        com.retroplayarch.browser.retroplay.service.ScanService.startCleanup(context)
    }


    fun clearRestartRequest() {
        _uiState.update { it.copy(needsRestart = false) }
    }

    fun debugDbPaths() {
        _uiState.update { it.copy(isScanning = true, scanProgressMessage = getApplication<Application>().getString(R.string.status_audit_paths)) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val context = getApplication<android.app.Application>()
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
                val allGames = db.gameDao().getAllGamesList()
                val sb = StringBuilder()
                sb.append("--- Audit de la Base de Données ---\n")
                sb.append("Total en base : ${allGames.size}\n\n")
                
                val unknownGames = allGames.filter { it.localStatus == com.retroplayarch.browser.retroplay.scan.LocalStatus.DISCOVERED.name }
                val enrichedGames = allGames.filter { it.localStatus == com.retroplayarch.browser.retroplay.scan.LocalStatus.IDENTIFIED.name }
                
                sb.append("Statistiques :\n")
                sb.append("- Enrichis (Métadonnées OK) : ${enrichedGames.size}\n")
                sb.append("- Inconnus (DISCOVERED) : ${unknownGames.size}\n\n")
                
                if (unknownGames.isNotEmpty()) {
                    sb.append("Répartition des Inconnus :\n")
                    val systems = unknownGames.groupBy { it.system }
                    systems.forEach { (system, list) ->
                        sb.append("- $system : ${list.size}\n")
                    }
                    
                    sb.append("\nExemples d'Inconnus (Top 20) :\n")
                    unknownGames.take(20).forEach { 
                        sb.append("- ${File(it.path).name} (${it.system})\n")
                    }
                    
                    // Enregistrement dans un fichier complet
                    try {
                        val logDir = File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/logs")
                        if (!logDir.exists()) logDir.mkdirs()
                        val auditFile = File(logDir, "unknown_audit.txt")
                        
                        val auditContent = StringBuilder()
                        auditContent.append("--- Audit Complet des Jeux Inconnus ---\n")
                        auditContent.append("Date : ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())}\n\n")
                        
                        unknownGames.sortedBy { it.path }.forEach { 
                            auditContent.append("[${it.system}] ${it.path}\n")
                        }
                        
                        auditFile.writeText(auditContent.toString())
                        sb.append("\nAudit complet enregistré dans :\n/retroplayarch/logs/unknown_audit.txt\n")
                    } catch (fe: Exception) {
                        sb.append("\nErreur écriture log: ${fe.message}\n")
                    }
                }
                
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = sb.toString()
                    ) }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(isScanning = false, dumpMessage = "Erreur Audit : ${e.message}") }
                }
            }
        }
    }
    /**
     * PHOENIX V10: Triggers bulk local media reconciliation.
     * Searches for local image files matching database entries without re-scraping.
     */
    fun reconcileAllMedia(systemFilter: String? = null) {
        startProcessing(getApplication<Application>().getString(R.string.status_reconcile_media))
        viewModelScope.launch(Dispatchers.IO) {
            try {
                GameDataManager.reconcileAllMedia(getApplication(), systemFilter = systemFilter) { current, total ->
                    updateProgress("Réconciliation ($current/$total)...", if (total > 0) current.toFloat() / total else 0f)
                }
                withContext(Dispatchers.Main) {
                    endProcessing(getApplication<Application>().getString(R.string.msg_reconcile_success))
                    refreshStatus()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    endProcessing("Erreur pendant la réconciliation: ${e.message}")
                }
            }
        }
    }

    /**
     * PHOENIX V36: Global Region Repair
     */
    fun repairRegionsGlobal(context: Context) {
        startProcessing(getApplication<Application>().getString(R.string.status_analyze_regions))
        viewModelScope.launch(Dispatchers.IO) {
            try {
                RegionTagManager.ensureLoaded(context)
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
                val dao = db.gameDao()
                val allGames = dao.getAllGamesList()
                val total = allGames.size
                var changes = 0
                
                val updatedBatch = mutableListOf<com.retroplayarch.browser.retroplay.db.GameEntity>()
                allGames.forEachIndexed { index, game ->
                    val regions = RegionTagManager.extractRegions(File(game.path).name)
                    if (regions != game.regions) {
                        updatedBatch.add(game.copy(regions = regions))
                        changes++
                    }
                    
                    if (index % 100 == 0) {
                        updateProgress("Traitement ($index/$total)... $changes modifications", index.toFloat() / total)
                        if (updatedBatch.isNotEmpty()) {
                            dao.insertGames(updatedBatch)
                            updatedBatch.clear()
                        }
                    }
                }
                
                if (updatedBatch.isNotEmpty()) dao.insertGames(updatedBatch)
                
                withContext(Dispatchers.Main) {
                    endProcessing(getApplication<Application>().getString(R.string.msg_region_repair_success, changes, total))
                    GameDataManager.refreshUiData(context)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to repair regions", e)
                withContext(Dispatchers.Main) {
                    endProcessing("Erreur: ${e.message}")
                }
            }
        }
    }

    /**
     * PHOENIX V36: Page-specific Region Repair
     */
    fun repairRegionsPage(context: Context, gamePaths: List<String>) {
        startProcessing("Réparation des régions (Page)...")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                RegionTagManager.ensureLoaded(context)
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
                val dao = db.gameDao()
                val games = dao.getGamesByPaths(gamePaths)
                val total = games.size
                var changes = 0
                
                val updatedBatch = mutableListOf<com.retroplayarch.browser.retroplay.db.GameEntity>()
                games.forEachIndexed { index, game ->
                    val regions = RegionTagManager.extractRegions(File(game.path).name)
                    if (regions != game.regions) {
                        updatedBatch.add(game.copy(regions = regions))
                        changes++
                    }
                    
                    if (index % 50 == 0) {
                        updateProgress("Traitement ($index/$total)...", index.toFloat() / total)
                    }
                }
                
                if (updatedBatch.isNotEmpty()) dao.insertGames(updatedBatch)
                
                withContext(Dispatchers.Main) {
                    endProcessing("Réparation de la page terminée ($changes modifications).")
                    GameDataManager.refreshUiData(context)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    endProcessing("Erreur: ${e.message}")
                }
            }
        }
    }

    /**
     * PHOENIX V36: Identify duplicates via MD5
     */
    fun findDuplicates(context: Context) {
        startProcessing("Recherche de doublons (MD5)...")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
                val duplicates = db.gameDao().getDuplicateMd5s() // Need to add this to DAO
                val sb = StringBuilder()
                sb.append("--- Rapport de Doublons (MD5) ---\n")
                
                if (duplicates.isEmpty()) {
                    sb.append("Aucun doublon trouvé.")
                } else {
                    duplicates.forEach { (md5, count) ->
                        sb.append("\n[$md5] : $count copies\n")
                        val games = db.gameDao().getGamesByMd5(md5)
                        games.forEach { game ->
                            sb.append("  - ${File(game.path).name}\n")
                        }
                    }
                }
                
                withContext(Dispatchers.Main) {
                    endProcessing("Recherche terminée. Consultez le rapport ci-dessous.")
                    _uiState.update { it.copy(dumpMessage = sb.toString()) }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    endProcessing("Erreur: ${e.message}")
                }
            }
        }
    }

    /**
     * PHOENIX V36: Calculate missing MD5s
     */
    fun calculateMissingMd5s(context: Context) {
        startProcessing("Calcul des MD5 manquants...")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
                val dao = db.gameDao()
                val missing = dao.getAllGamesList().filter { it.md5.isEmpty() }
                val total = missing.size
                var count = 0
                
                val updatedBatch = mutableListOf<com.retroplayarch.browser.retroplay.db.GameEntity>()
                missing.forEachIndexed { index, game ->
                    val file = File(game.path)
                    if (file.exists()) {
                        val md5 = PhoenixScannerUtils.calculateMd5(file)
                        if (md5.isNotEmpty()) {
                            updatedBatch.add(game.copy(md5 = md5))
                            count++
                        }
                    }
                    
                    if (index % 10 == 0) {
                        updateProgress("Calcul ($index/$total)...", index.toFloat() / total)
                        if (updatedBatch.isNotEmpty()) {
                            dao.insertGames(updatedBatch)
                            updatedBatch.clear()
                        }
                    }
                }
                
                if (updatedBatch.isNotEmpty()) dao.insertGames(updatedBatch)
                
                withContext(Dispatchers.Main) {
                    endProcessing("Calcul terminé : $count MD5 générés.")
                    GameDataManager.refreshUiData(context)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    endProcessing("Erreur: ${e.message}")
                }
            }
        }
    }

    /**
     * PHOENIX V36: Optimize database (VACUUM)
     */
    fun optimizeDatabase(context: Context) {
        startProcessing("Optimisation de la base (VACUUM)...")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
                db.openHelper.writableDatabase.execSQL("VACUUM")
                withContext(Dispatchers.Main) {
                    endProcessing("Optimisation terminée. La base de données a été compactée.")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    endProcessing("Erreur: ${e.message}")
                }
            }
        }
    }

    /**
     * PHOENIX V36: Clean orphaned media
     */
    fun cleanOrphanedMedia(context: Context) {
        startProcessing("Nettoyage des médias orphelins...")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
                val dao = db.gameDao()
                
                // 1. Get ALL referenced media names from DB
                val allGames = dao.getAllGamesList()
                val activeMediaNames = allGames.flatMap { 
                    listOfNotNull(
                        it.mediaBaseName, 
                        it.imagePath.substringAfterLast("/"), 
                        it.screenshotPath.substringAfterLast("/"), 
                        it.titleScreenPath.substringAfterLast("/")
                    )
                }.filter { it.isNotEmpty() }.map { it.lowercase() }.toSet()
                
                // 2. Identify thumbnails directory
                val thumbnailsDir = File(GameDataManager.getThumbnailsDirectory(context))
                if (!thumbnailsDir.exists()) {
                    withContext(Dispatchers.Main) { endProcessing("Dossier thumbnails introuvable.") }
                    return@launch
                }
                
                var deletedCount = 0
                var totalScanned = 0
                
                // 3. Scan All Folders (Named_Snaps, Named_Titles, Named_Boxarts)
                thumbnailsDir.listFiles()?.filter { it.isDirectory }?.forEach { systemDir ->
                    systemDir.listFiles()?.filter { it.isDirectory }?.forEach folder@{ folderDir ->
                        val files = folderDir.listFiles() ?: return@folder
                        files.forEach { file ->
                            if (file.isFile) {
                                totalScanned++
                                val fileName = file.name.lowercase()
                                // Check if this file (or its base name) is in active set
                                if (!activeMediaNames.contains(fileName) && !activeMediaNames.contains(file.nameWithoutExtension.lowercase())) {
                                    file.delete()
                                    deletedCount++
                                }
                            }
                        }
                    }
                    updateProgress("Analyse de ${systemDir.name}...", 0.5f)
                }
                
                withContext(Dispatchers.Main) {
                    endProcessing("Nettoyage terminé : $deletedCount images orphelines supprimées sur $totalScanned analysées.")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    endProcessing("Erreur: ${e.message}")
                }
            }
        }
    }

    fun syncAllPlaylists(context: Context) {
        startProcessing("Exportation vers RetroArch (.lpl)...")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                GameDataManager.syncAllPlaylistsToLpl(context)
                withContext(Dispatchers.Main) {
                    endProcessing("Exportation terminée ! Vos playlists sont maintenant visibles dans RetroArch.")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    endProcessing("Erreur: ${e.message}")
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
    val scanResult: PhoenixScanResult? = null,
    val dumpMessage: String = "",
    val isRepairing: Boolean = false,
    val repairStatus: String = "",
    val repairResult: Pair<Int, Int>? = null,
    val isDumping: Boolean = false,
    val needsRestart: Boolean = false,
    val isKioskModeEnabled: Boolean = true,
    val showFailuresEnabled: Boolean = true,
    val isWebServerEnabled: Boolean = false,
    val completionMessage: String? = null,
    val isProcessing: Boolean = false,
    val processingMessage: String = "",
    val processingProgress: Float = 0f,
    val currentLanguage: AppLanguage = AppLanguage.DEFAULT
)
