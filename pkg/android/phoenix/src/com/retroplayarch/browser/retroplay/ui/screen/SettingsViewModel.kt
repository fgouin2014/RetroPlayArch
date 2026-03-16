package com.retroplayarch.browser.retroplay.ui.screen

import android.app.Application
import android.content.Context
import android.os.Environment
import android.util.Log
import android.os.Build
import android.content.Intent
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
    private val KEY_KIOSK_MODE = "kiosk_mode_enabled"
    private val KEY_SHOW_FAILURES = "show_failed_enrichments"
    
    companion object {
        private const val TAG = "SettingsVM"
    }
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
                romsDir = romsDir,
                isKioskModeEnabled = prefs.getBoolean(KEY_KIOSK_MODE, true),
                showFailuresEnabled = prefs.getBoolean(KEY_SHOW_FAILURES, true),
                isWebServerEnabled = true // Managed by MainActivity
            )
        }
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
    fun scanArcades(rootDir: File) {
        _uiState.value = _uiState.value.copy(
            isScanning = true, 
            scanProgressMessage = "Scanning Arcades (Direct DB)..."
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
                _uiState.update { it.copy(scanProgressMessage = "Scanning ($current/$total): $file") }
            }
            
            // Trigger UI Refresh
            _uiState.update { it.copy(scanProgressMessage = "Refreshing Dashboard...") }
            GameDataManager.refreshUiData(getApplication())
            
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    scanProgressMessage = "Scan Complete: ${result.discovered} arcade games added.",
                    dumpMessage = "Scan terminé : ${result.discovered} jeux arcade ajoutés (Direct DB)"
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
        _uiState.update { it.copy(isScanning = true, scanProgressMessage = "Master Reset: Wiping everything...") }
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
                        dumpMessage = "Master Reset terminé. Tout a été effacé.",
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
     */
    fun removeOrphans() {
        _uiState.update { it.copy(isScanning = true, scanProgressMessage = "Vérification des fichiers orphelins...") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(getApplication())
                val allGames = db.gameDao().getAllGamesList()
                var removedCount = 0
                
                allGames.forEach { game ->
                    val file = File(game.path)
                    if (!file.exists()) {
                        db.gameDao().delete(game)
                        removedCount++
                    }
                }
                
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = "Nettoyage terminé : $removedCount entrées orphelines supprimées."
                    ) }
                    GameDataManager.refreshUiData(getApplication())
                    refreshStatus()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(
                        isScanning = false,
                        dumpMessage = "Erreur nettoyage orphelins: ${e.message}"
                    ) }
                }
            }
        }
    }


    fun clearRestartRequest() {
        _uiState.update { it.copy(needsRestart = false) }
    }

    fun debugDbPaths() {
        _uiState.update { it.copy(isScanning = true, scanProgressMessage = "Audit des chemins en base...") }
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
    val needsRestart: Boolean = false,
    val isKioskModeEnabled: Boolean = true,
    val showFailuresEnabled: Boolean = true,
    val isWebServerEnabled: Boolean = false
)
