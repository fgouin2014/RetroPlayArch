package com.retroplayarch.browser.retroplay.ui.screen

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retroplayarch.browser.retroplay.db.GameDatabase
import com.retroplayarch.browser.retroplay.db.GameEntity
import com.retroplayarch.browser.retroplay.db.PlaylistEntity
import com.retroplayarch.browser.retroplay.db.SystemConfigEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DbExplorerUiState(
    val selectedTable: DbTable = DbTable.Games,
    val games: List<GameEntity> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val systems: List<SystemConfigEntity> = emptyList(),
    val searchQuery: String = "",
    val activePlaylistFilter: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val isDumping: Boolean = false,
    val dumpMessage: String = "",
    val missingGames: List<com.retroplayarch.browser.retroplay.MissingGame> = emptyList()
)

enum class DbTable {
    Games, Playlists, Systems, Missing
}

class DbExplorerViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(DbExplorerUiState())
    val uiState: StateFlow<DbExplorerUiState> = _uiState.asStateFlow()

    private val gameDao = GameDatabase.getDatabase(application).gameDao()

    init {
        loadData()
        viewModelScope.launch {
            com.retroplayarch.browser.retroplay.GameDataManager.missingGamesFlow.collect { report ->
                _uiState.update { it.copy(missingGames = report) }
            }
        }
    }

    fun loadData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val allGames = gameDao.getAllGamesList()
                val allPlaylists = gameDao.getAllPlaylists()
                val allSystems = gameDao.getAllSystemConfigs()
                _uiState.update { 
                    it.copy(
                        games = allGames,
                        playlists = allPlaylists,
                        systems = allSystems,
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun setSelectedTable(table: DbTable) {
        _uiState.update { 
            it.copy(
                selectedTable = table,
                searchQuery = "",
                activePlaylistFilter = null
            ) 
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun drillDownToPlaylist(playlistName: String) {
        _uiState.update { 
            it.copy(
                selectedTable = DbTable.Games,
                searchQuery = "",
                activePlaylistFilter = playlistName
            )
        }
    }

    fun clearPlaylistFilter() {
        _uiState.update { it.copy(activePlaylistFilter = null) }
    }

    fun getFilteredGames(): List<GameEntity> {
        val query = _uiState.value.searchQuery
        val playlistFilter = _uiState.value.activePlaylistFilter

        var result = _uiState.value.games

        // 1. Apply Playlist Filter first
        if (playlistFilter != null) {
            result = result.filter { it.playlistName == playlistFilter }
        }

        // 2. Apply Search Query
        if (query.isNotEmpty()) {
            result = result.filter {
                it.title.contains(query, ignoreCase = true) ||
                it.path.contains(query, ignoreCase = true) ||
                it.system.contains(query, ignoreCase = true)
            }
        }

        return result
    }

    fun getFilteredPlaylists(): List<PlaylistEntity> {
        val query = _uiState.value.searchQuery
        return if (query.isEmpty()) {
            _uiState.value.playlists
        } else {
            _uiState.value.playlists.filter {
                it.name.contains(query, ignoreCase = true)
            }
        }
    }

    fun getFilteredSystems(): List<SystemConfigEntity> {
        val query = _uiState.value.searchQuery
        return if (query.isEmpty()) {
            _uiState.value.systems
        } else {
            _uiState.value.systems.filter {
                it.systemName.contains(query, ignoreCase = true)
            }
        }
    }

    fun updateSystemConfig(config: SystemConfigEntity) {
        viewModelScope.launch {
            gameDao.insertSystemConfig(config)
            loadData()
        }
    }
    
    fun getFilteredMissingGames(): List<com.retroplayarch.browser.retroplay.MissingGame> {
        val query = _uiState.value.searchQuery
        return if (query.isEmpty()) {
            _uiState.value.missingGames
        } else {
            _uiState.value.missingGames.filter {
                it.label.contains(query, ignoreCase = true) ||
                it.path.contains(query, ignoreCase = true) ||
                it.system.contains(query, ignoreCase = true)
            }
        }
    }

    fun flushDatabase() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val db = GameDatabase.getDatabase(getApplication())
                db.clearAllTables()
                // Data loading is already called at the end of loadData which update isLoading to false
                loadData()
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = "Flush failed: ${e.message}") }
            }
        }
    }

    fun dumpDatabase() {
        _uiState.update { it.copy(isDumping = true, dumpMessage = "Préparation du dump...") }
        
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val dbFile = getApplication<Application>().getDatabasePath("game_database")
                val dbShm = java.io.File(dbFile.absolutePath + "-shm")
                val dbWal = java.io.File(dbFile.absolutePath + "-wal")
                
                val targetDir = java.io.File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/backups")
                if (!targetDir.exists()) targetDir.mkdirs()
                
                val filesToDump = listOf(dbFile, dbShm, dbWal)
                var successCount = 0
                
                filesToDump.forEach { source ->
                    if (source.exists()) {
                        val target = java.io.File(targetDir, source.name + ".db")
                        source.inputStream().use { input ->
                            target.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        successCount++
                    }
                }
                
                _uiState.update { it.copy(
                    isDumping = false,
                    dumpMessage = "Succès: $successCount fichiers extraits vers ${targetDir.name}"
                ) }
            } catch (e: Exception) {
                e.printStackTrace()
                _uiState.update { it.copy(
                    isDumping = false,
                    dumpMessage = "Erreur: ${e.message}"
                ) }
            }
        }
    }

    fun clearDumpMessage() {
        _uiState.update { it.copy(dumpMessage = "") }
    }

    fun updateGame(game: GameEntity) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            gameDao.updateGame(game)
            loadData() // Refresh list
        }
    }

    fun scrapGame(game: GameEntity) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val context = getApplication<Application>()
            com.retroplayarch.browser.retroplay.db.OpenVGDBManager.ensureLoaded(context)
            
            val meta = if (game.crc32.isNotEmpty() && game.crc32 != "00000000" && game.crc32 != "DETECT") {
                com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByCrc(game.crc32)
            } else {
                null
            } ?: com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(game.title, game.path)

            if (meta != null) {
                 val updatedGame = game.copy(
                    title = meta["name"] ?: game.title,
                    developer = meta["developer"] ?: game.developer,
                    publisher = meta["publisher"] ?: game.publisher,
                    genre = meta["genre"] ?: game.genre,
                    released = meta["releaseDate"] ?: game.released,
                    description = meta["description"] ?: game.description, // Correctly updated
                    players = meta["players"] ?: game.players,
                    isUserModified = true
                )
                gameDao.updateGame(updatedGame)
                loadData()
            }
        }
    }
}
