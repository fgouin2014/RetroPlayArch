package com.retroplayarch.browser.retroplay.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.retroplayarch.R
import com.retroplayarch.browser.retroplay.scan.ConsoleMetadataScraper
import com.retroplayarch.browser.retroplay.scan.ScanStatusProvider
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

/**
 * ScanService - Foreground service for long-running metadata enrichment and scraping tasks.
 * Provides real-time feedback via Android Notifications.
 */
class ScanService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    private var currentJob: Job? = null

    companion object {
        private const val TAG = "ScanService"
        const val NOTIFICATION_ID = 1002
        const val CHANNEL_ID = "scan_service_channel"

        const val ACTION_START_ENRICH = "com.retroplayarch.ACTION_START_ENRICH"
        const val ACTION_START_ONLINE_SCRAPE = "com.retroplayarch.ACTION_START_ONLINE_SCRAPE"
        const val ACTION_SYNC_THUMBNAILS = "com.retroplayarch.ACTION_SYNC_THUMBNAILS"
        const val ACTION_START_PAGE_THUMB_SYNC = "com.retroplayarch.ACTION_START_PAGE_THUMB_SYNC"
        const val ACTION_START_PAGE_SS_ENRICH = "com.retroplayarch.ACTION_START_PAGE_SS_ENRICH"
        const val ACTION_CLEANUP_ORPHANS = "com.retroplayarch.ACTION_CLEANUP_ORPHANS"
        const val ACTION_DATABASE_SYNC = "com.retroplayarch.ACTION_DATABASE_SYNC"
        const val ACTION_STOP_SCAN = "com.retroplayarch.ACTION_STOP_SCAN"

        const val EXTRA_SYSTEM_FILTER = "extra_system_filter"
        const val EXTRA_FORCE_REFRESH = "extra_force_refresh"
        const val EXTRA_PLAYLISTS = "extra_playlists"
        const val EXTRA_THUMB_TYPES = "extra_thumb_types"
        const val EXTRA_GAME_LIST = "extra_game_list"

        fun startEnrich(context: Context, systemFilter: String? = null, forceRefresh: Boolean = false) {
            val intent = Intent(context, ScanService::class.java).apply {
                action = ACTION_START_ENRICH
                putExtra(EXTRA_SYSTEM_FILTER, systemFilter)
                putExtra(EXTRA_FORCE_REFRESH, forceRefresh)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startThumbnailSync(context: Context, playlists: ArrayList<String>, types: ArrayList<String>, skipExisting: Boolean) {
            val intent = Intent(context, ScanService::class.java).apply {
                action = ACTION_SYNC_THUMBNAILS
                putStringArrayListExtra(EXTRA_PLAYLISTS, playlists)
                putStringArrayListExtra(EXTRA_THUMB_TYPES, types)
                putExtra(EXTRA_FORCE_REFRESH, !skipExisting)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startPageThumbnailSync(context: Context, games: ArrayList<com.retroplayarch.browser.retroplay.GameItem>, types: ArrayList<String>) {
            val intent = Intent(context, ScanService::class.java).apply {
                action = ACTION_START_PAGE_THUMB_SYNC
                putParcelableArrayListExtra(EXTRA_GAME_LIST, games)
                putStringArrayListExtra(EXTRA_THUMB_TYPES, types)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startPageScreenScraperEnrich(context: Context, games: ArrayList<com.retroplayarch.browser.retroplay.GameItem>) {
            val intent = Intent(context, ScanService::class.java).apply {
                action = ACTION_START_PAGE_SS_ENRICH
                putParcelableArrayListExtra(EXTRA_GAME_LIST, games)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startCleanup(context: Context) {
            val intent = Intent(context, ScanService::class.java).apply {
                action = ACTION_CLEANUP_ORPHANS
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startDatabaseSync(context: Context) {
            val intent = Intent(context, ScanService::class.java).apply {
                action = ACTION_DATABASE_SYNC
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScanService::class.java).apply {
                action = ACTION_STOP_SCAN
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_ENRICH -> {
                val system = intent.getStringExtra(EXTRA_SYSTEM_FILTER)
                val force = intent.getBooleanExtra(EXTRA_FORCE_REFRESH, false)
                startEnrichmentTask(system, force)
            }
            ACTION_START_ONLINE_SCRAPE -> {
                val system = intent.getStringExtra(EXTRA_SYSTEM_FILTER)
                val force = intent.getBooleanExtra(EXTRA_FORCE_REFRESH, false)
                startOnlineScrapeTask(system, force)
            }
            ACTION_SYNC_THUMBNAILS -> {
                val playlists = intent.getStringArrayListExtra(EXTRA_PLAYLISTS) ?: arrayListOf()
                val types = intent.getStringArrayListExtra(EXTRA_THUMB_TYPES) ?: arrayListOf()
                val force = intent.getBooleanExtra(EXTRA_FORCE_REFRESH, false)
                startThumbnailSyncTask(playlists, types, !force)
            }
            ACTION_START_PAGE_THUMB_SYNC -> {
                val games = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(EXTRA_GAME_LIST, com.retroplayarch.browser.retroplay.GameItem::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<com.retroplayarch.browser.retroplay.GameItem>(EXTRA_GAME_LIST)
                } ?: arrayListOf()
                val types = intent.getStringArrayListExtra(EXTRA_THUMB_TYPES) ?: arrayListOf()
                startPageThumbnailSyncTask(games, types)
            }
            ACTION_START_PAGE_SS_ENRICH -> {
                val games = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(EXTRA_GAME_LIST, com.retroplayarch.browser.retroplay.GameItem::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<com.retroplayarch.browser.retroplay.GameItem>(EXTRA_GAME_LIST)
                } ?: arrayListOf()
                startPageScreenScraperEnrichTask(games)
            }
            ACTION_CLEANUP_ORPHANS -> {
                startCleanupTask()
            }
            ACTION_DATABASE_SYNC -> {
                startDatabaseSyncTask()
            }
            ACTION_STOP_SCAN -> {
                stopCurrentTask()
            }
        }
        return START_NOT_STICKY
    }

    private fun startEnrichmentTask(systemFilter: String?, forceRefresh: Boolean) {
        if (currentJob?.isActive == true) return

        val notification = createNotification("Initialisation de l'enrichissement...")
        startForeground(NOTIFICATION_ID, notification)
        ScanStatusProvider.startTask("Enrichissement Local")

        currentJob = serviceScope.launch {
            try {
                val result = ConsoleMetadataScraper.enrichGames(
                    context = this@ScanService,
                    systemFilter = systemFilter,
                    forceRefresh = forceRefresh,
                    progressCallback = { current, total, game, log ->
                        updateNotification(current, total, game)
                        ScanStatusProvider.updateProgress(
                            isRunning = true,
                            current = current,
                            total = total,
                            currentItem = game,
                            lastLog = log
                        )
                    }
                )
                val summary = "Terminé : ${result.enriched} enrichis, ${result.failed} échecs"
                com.retroplayarch.browser.retroplay.GameDataManager.refreshUiData(this@ScanService)
                ScanStatusProvider.finishTask(result, summary)
                showFinalNotification("Enrichissement terminé", summary)
            } catch (e: Exception) {
                Log.e(TAG, "Enrichment failed", e)
                ScanStatusProvider.updateProgress(isRunning = false, lastLog = "Erreur: ${e.message}")
            } finally {
                stopForeground(true)
                stopSelf()
            }
        }
    }

    private fun startThumbnailSyncTask(playlists: List<String>, typeNames: List<String>, skipExisting: Boolean) {
        if (currentJob?.isActive == true) return

        val notification = createNotification("Préparation des miniatures...")
        startForeground(NOTIFICATION_ID, notification)
        ScanStatusProvider.startTask("Téléchargement des Miniatures")

        val types = typeNames.mapNotNull { name ->
            com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.values().find { it.name == name }
        }.toSet()

        var successCount = 0
        var partialCount = 0
        var existingCount = 0
        var failCount = 0
        val errorLog = mutableListOf<String>()
        val skipLog = mutableListOf<String>()

        currentJob = serviceScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val context = this@ScanService
                    val allPlaylists = com.retroplayarch.browser.retroplay.PlaylistManager.loadPlaylists(context)
                    val targetPlaylists = allPlaylists.filter { playlists.contains(it.name) }
                    
                    val allGames = targetPlaylists.flatMap { playlist ->
                        playlist.items.map { item ->
                            val romFile = java.io.File(if (item.path.contains("#")) item.path.substringBefore("#") else item.path)
                            val romBaseName = romFile.nameWithoutExtension
                            Triple(playlist.name, romBaseName, item.label)
                        }
                    }

                    if (allGames.isEmpty()) return@withContext

                    val thumbnailsDir = android.os.Environment.getExternalStorageDirectory().absolutePath + "/retroplayarch/thumbnails"
                    com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.ensureLoaded(context)

                    var lastUpdate = 0L
                    allGames.forEachIndexed { index, triple ->
                        if (!isActive) return@forEachIndexed
                        
                        val (playlistName, romBaseName, label) = triple
                        
                        val now = System.currentTimeMillis()
                        if (now - lastUpdate > 500) {
                            updateNotification(index, allGames.size, label)
                            ScanStatusProvider.updateProgress(
                                isRunning = true,
                                current = index,
                                total = allGames.size,
                                currentItem = label,
                                lastLog = "Miniatures : $label"
                            )
                            lastUpdate = now
                        }

                        var resolvedSystem = com.retroplayarch.browser.retroplay.ThumbnailDownloader.resolveLibretroSystemName(playlistName)
                        if (resolvedSystem == playlistName && com.retroplayarch.browser.retroplay.ThumbnailDownloader.getPlaylistName(playlistName) == null) {
                             val currentItem = targetPlaylists.flatMap { it.items }.find { it.label == label }
                             val dbName = currentItem?.db_name?.removeSuffix(".lpl")?.removeSuffix(".rdb")
                             if (!dbName.isNullOrEmpty()) {
                                 resolvedSystem = com.retroplayarch.browser.retroplay.ThumbnailDownloader.resolveLibretroSystemName(dbName)
                             }
                        }

                        val isArcade = resolvedSystem == "MAME" || resolvedSystem == "FBNeo - Arcade Games" || resolvedSystem.contains("Arcade", ignoreCase = true)
                        var trueLabel = label
                        if (isArcade) {
                            val entry = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(romBaseName)
                            if (entry != null && !entry.name.isNullOrEmpty()) {
                                trueLabel = entry.name
                            }
                        }

                        val result = com.retroplayarch.browser.retroplay.ThumbnailDownloader.downloadForGame(
                            context = context,
                            consoleName = resolvedSystem,
                            gameName = romBaseName,
                            destinationDir = "$thumbnailsDir/$resolvedSystem",
                            thumbnailsBaseDir = thumbnailsDir,
                            types = types,
                            fallbackGameName = trueLabel,
                            overwrite = !skipExisting
                        )

                        // LOGIC FOR COUNTERS
                        if (result.hasAnyDownload) {
                            if (result.newlyDownloaded) {
                                successCount++
                            } else {
                                existingCount++
                                skipLog.add("$label (Complet)")
                            }
                        } else {
                            failCount++
                            errorLog.add("$label : Introuvable sur le serveur")
                        }
                    }

                    // PHOENIX V49: FULL MEDIA RECONCILIATION
                    // After a full sync, we re-scan all games to link the new images to the database.
                    com.retroplayarch.browser.retroplay.GameDataManager.reconcileAllMedia(context, "ALL_SYSTEMS")
                    
                    // SAVE LOG
                    saveThumbnailSyncLog(successCount, partialCount, existingCount, failCount, errorLog, skipLog)
                }
                val summary = "Terminé : $successCount nouveaux, $existingCount ignorés, $failCount échecs"
                ScanStatusProvider.finishTask(null, summary)
                showFinalNotification("Téléchargement des miniatures terminé", summary)
            } catch (e: Exception) {
                Log.e(TAG, "Thumbnail sync failed", e)
                ScanStatusProvider.updateProgress(isRunning = false, lastLog = "Erreur: ${e.message}")
            } finally {
                stopForeground(true)
                stopSelf()
            }
        }
    }

    private fun startPageThumbnailSyncTask(games: List<com.retroplayarch.browser.retroplay.GameItem>, typeNames: List<String>) {
        if (currentJob?.isActive == true) return

        val notification = createNotification("Téléchargement pour la page actuelle...")
        startForeground(NOTIFICATION_ID, notification)
        ScanStatusProvider.startTask("Miniatures (Page)")

        val types = typeNames.mapNotNull { name ->
            com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.values().find { it.name == name }
        }.toSet().ifEmpty { 
            // Default to all types if list is empty
            com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType.values().toSet()
        }

        var successCount = 0
        var existingCount = 0
        var failCount = 0
        val errorLog = mutableListOf<String>()

        currentJob = serviceScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val context = this@ScanService
                    val thumbnailsDir = android.os.Environment.getExternalStorageDirectory().absolutePath + "/retroplayarch/thumbnails"
                    com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.ensureLoaded(context)

                    games.forEachIndexed { index, game ->
                        if (!isActive) return@forEachIndexed
                        
                        updateNotification(index, games.size, game.label)
                        ScanStatusProvider.updateProgress(
                            isRunning = true,
                            current = index,
                            total = games.size,
                            currentItem = game.label,
                            lastLog = "Téléchargement : ${game.label}"
                        )

                        val resolvedSystem = com.retroplayarch.browser.retroplay.ThumbnailDownloader.resolveLibretroSystemName(game.system)
                        val romFile = java.io.File(if (game.path.contains("#")) game.path.substringBefore("#") else game.path)
                        val romBaseName = romFile.nameWithoutExtension

                        val isArcade = resolvedSystem == "MAME" || resolvedSystem == "FBNeo - Arcade Games" || resolvedSystem.contains("Arcade", ignoreCase = true)
                        var trueLabel = game.label
                        if (isArcade) {
                            val entry = com.retroplayarch.browser.retroplay.db.ArcadeMappingManager.getEntry(romBaseName)
                            if (entry != null && !entry.name.isNullOrEmpty()) {
                                trueLabel = entry.name
                            }
                        }

                        val result = com.retroplayarch.browser.retroplay.ThumbnailDownloader.downloadForGame(
                            context = context,
                            consoleName = resolvedSystem,
                            gameName = romBaseName,
                            destinationDir = "$thumbnailsDir/$resolvedSystem",
                            thumbnailsBaseDir = thumbnailsDir,
                            types = types,
                            fallbackGameName = trueLabel,
                            overwrite = false // Don't overwrite for page sync usually
                        )

                        if (result.hasAnyDownload) {
                            if (result.newlyDownloaded) {
                                successCount++
                                // PHOENIX V49: PERSIST NEW PATHS TO DATABASE
                                // This ensures the UI (GameCard) sees the images immediately without relying on fuzzy resolution.
                                com.retroplayarch.browser.retroplay.GameDataManager.resolveMediaForItem(context, game)
                            }
                            else existingCount++
                        } else {
                            failCount++
                            errorLog.add("${game.label} : Non trouvé")
                        }
                        
                        // Small delay to prevent hitting server too hard and let UI breathe
                        delay(100)
                    }
                    
                    // Final UI Refresh to ensure all changes are visible
                    com.retroplayarch.browser.retroplay.GameDataManager.refreshUiData(context)
                }
                val summary = "Téléchargement page : $successCount nouveaux, $existingCount déjà présents, $failCount manquants"
                ScanStatusProvider.finishTask(null, summary)
                showFinalNotification("Sync Page terminée", summary)
            } catch (e: Exception) {
                Log.e(TAG, "Page thumbnail sync failed", e)
                ScanStatusProvider.updateProgress(isRunning = false, lastLog = "Erreur: ${e.message}")
            } finally {
                stopForeground(true)
                stopSelf()
            }
        }
    }

    private fun startOnlineScrapeTask(systemFilter: String?, forceRefresh: Boolean) {
        if (currentJob?.isActive == true) return

        val notification = createNotification("Initialisation du scraping en ligne...")
        startForeground(NOTIFICATION_ID, notification)
        ScanStatusProvider.startTask("Scraping ScreenScraper")

        currentJob = serviceScope.launch {
            try {
                val result = ConsoleMetadataScraper.scrapeOnline(
                    context = this@ScanService,
                    systemFilter = systemFilter,
                    forceAll = forceRefresh,
                    progressCallback = { current, total, game, log ->
                        updateNotification(current, total, game)
                        ScanStatusProvider.updateProgress(
                            isRunning = true, // Force isRunning true here
                            current = current,
                            total = total,
                            currentItem = game,
                            lastLog = log
                        )
                    }
                )
                val summary = "Terminé : ${result.enriched} enrichis, ${result.failed} échecs"
                com.retroplayarch.browser.retroplay.GameDataManager.refreshUiData(this@ScanService)
                ScanStatusProvider.finishTask(result, summary)
                showFinalNotification("Scraping ScreenScraper terminé", summary)
            } catch (e: Exception) {
                Log.e(TAG, "Online scrape failed", e)
                ScanStatusProvider.updateProgress(isRunning = false, lastLog = "Erreur: ${e.message}")
            } finally {
                stopForeground(true)
                stopSelf()
            }
        }
    }

    private fun startPageScreenScraperEnrichTask(games: List<com.retroplayarch.browser.retroplay.GameItem>) {
        if (currentJob?.isActive == true) return

        val notification = createNotification("Enrichissement ScreenScraper (Page)...")
        startForeground(NOTIFICATION_ID, notification)
        ScanStatusProvider.startTask("Enrichissement Page (SS)")

        val gameDao = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(this).gameDao()
        
        // PHOENIX: Filter only valid ROMs that actually exist before starting task
        val validGames = games.filter { 
            val file = java.io.File(it.path)
            com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils.isRomFile(file) && file.exists()
        }
        val totalGames = validGames.size
        
        var successCount = 0
        var failCount = 0

        currentJob = serviceScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    validGames.forEachIndexed { index, gameItem ->
                        if (!isActive) return@forEachIndexed
                        
                        updateNotification(index + 1, totalGames, gameItem.label)
                        ScanStatusProvider.updateProgress(
                            isRunning = true,
                            current = index + 1,
                            total = totalGames,
                            currentItem = gameItem.label,
                            lastLog = "Enrichissement : ${gameItem.label}"
                        )

                        // 1. Get GameEntity
                        val gameEntity = gameDao.getGameByPath(gameItem.path)
                        if (gameEntity != null) {

                            // 2. Call ScreenScraperManager (text only via scrapeOnline loop logic)
                            val result = com.retroplayarch.browser.retroplay.metadata.ScreenScraperManager.getMetadata(
                                context = this@ScanService,
                                romPath = gameEntity.path,
                                romLabel = gameEntity.label,
                                crc = gameEntity.crc,
                                md5 = gameEntity.md5,
                                systemName = gameEntity.system
                            )


                            if (result != null) {
                                val updated = gameEntity.copy(
                                    name = (result["name"] ?: gameEntity.name) as String, // PHOENIX: Update cleaned name
                                    description = (result["description"] ?: gameEntity.description) as String,
                                    genre = (result["genre"] ?: gameEntity.genre) as String,
                                    releaseyear = com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils.extractYear(result["releaseDate"] as? String).takeIf { it > 0 } ?: gameEntity.releaseyear,
                                    developer = (result["developer"] ?: gameEntity.developer) as String,
                                    publisher = (result["publisher"] ?: gameEntity.publisher) as String,
                                    users = (result["users"] ?: result["players"] ?: gameEntity.users) as String, // PHOENIX: Save Player Count (CONSISTENCY FIX)
                                    remoteStatus = com.retroplayarch.browser.retroplay.scan.RemoteStatus.SCRAPED.name,
                                    enrichedAt = System.currentTimeMillis()
                                )
                                gameDao.updateGame(updated)
                                successCount++
                            } else {
                                gameDao.updateGame(gameEntity.copy(remoteStatus = com.retroplayarch.browser.retroplay.scan.RemoteStatus.MISSING.name))
                                failCount++
                            }
                        }
                        
                        // Small delay for rate limiting safety even if semaphore is handled in SS manager
                        delay(200)
                    }
                }
                val summary = "Enrichissement terminé : $successCount jeux enrichis, $failCount échecs"
                com.retroplayarch.browser.retroplay.GameDataManager.refreshUiData(this@ScanService)
                ScanStatusProvider.finishTask(null, summary)
                showFinalNotification("Enrichissement Page terminé", summary)
            } catch (e: Exception) {
                Log.e(TAG, "Page SS enrichment failed", e)
                ScanStatusProvider.updateProgress(isRunning = false, lastLog = "Erreur: ${e.message}")
            } finally {
                stopForeground(true)
                stopSelf()
            }
        }
    }

    private fun startCleanupTask() {
        if (currentJob?.isActive == true) return

        val notification = createNotification("Nettoyage de la bibliothèque...")
        startForeground(NOTIFICATION_ID, notification)
        ScanStatusProvider.startTask("Nettoyage Orphelins")

        val gameDao = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(this).gameDao()
        var removedCount = 0

        currentJob = serviceScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val allGames = gameDao.getAllGamesList()
                    val total = allGames.size
                    if (total == 0) return@withContext
                    
                    var missingCount = 0
                    val missingPaths = mutableListOf<String>()
                    
                    allGames.forEachIndexed { index, game ->
                        if (!isActive) return@forEachIndexed
                        
                        if (index % 20 == 0) {
                            updateNotification(index, total, game.label)
                            ScanStatusProvider.updateProgress(
                                isRunning = true,
                                current = index,
                                total = total,
                                currentItem = game.label,
                                lastLog = "Audit : ${game.label}"
                            )
                        }

                        if (!java.io.File(game.path).exists()) {
                            missingPaths.add(game.path)
                            missingCount++
                        }
                    }
                    
                    // PHOENIX V9: Safety Safeguard
                    if (total > 20 && missingCount > (total / 2)) {
                        val errorMsg = "Audit ANNULÉ : Trop de fichiers manquants ($missingCount/$total). Vérifiez votre stockage !"
                        Log.w("ScanService", errorMsg)
                        ScanStatusProvider.updateProgress(isRunning = false, lastLog = errorMsg)
                        showFinalNotification("Audit de la bibliothèque", errorMsg)
                        return@withContext
                    }

                    if (missingPaths.isNotEmpty()) {
                        Log.w("ScanService", "AUDIT : ${missingPaths.size} fichiers introuvables. Suppression AUTOMATIQUE DÉSACTIVÉE pour sécurité.")
                        // gameDao.deleteGamesByPaths(missingPaths)
                    }
                    
                    // Final synchronization (Sync playlists to reflect deletions in .lpl)
                    com.retroplayarch.browser.retroplay.GameDataManager.syncAllPlaylistsToLpl(this@ScanService)
                    com.retroplayarch.browser.retroplay.GameDataManager.refreshUiData(this@ScanService)
                    
                    val summary = "Nettoyage terminé : $missingCount entrées supprimées"
                    ScanStatusProvider.finishTask(null, summary)
                    showFinalNotification("Nettoyage de la bibliothèque", summary)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Audit task failed", e)
                ScanStatusProvider.updateProgress(isRunning = false, lastLog = "Erreur: ${e.message}")
            } finally {
                stopForeground(true)
                stopSelf()
            }
        }
    }

    private fun startDatabaseSyncTask() {
        if (currentJob?.isActive == true) return

        val notification = createNotification("Synchronisation de la bibliothèque...")
        startForeground(NOTIFICATION_ID, notification)
        ScanStatusProvider.startTask("Synchronisation Phoenix")

        currentJob = serviceScope.launch {
            try {
                com.retroplayarch.browser.retroplay.GameDataManager.syncDatabase(
                    context = this@ScanService,
                    target = com.retroplayarch.browser.retroplay.GameDataManager.ScanTarget.ALL,
                    onProgress = { log ->
                        updateNotification(0, 0, log)
                        ScanStatusProvider.updateProgress(
                            isRunning = true,
                            lastLog = log
                        )
                    }
                )
                
                // Final UI Refresh
                com.retroplayarch.browser.retroplay.GameDataManager.refreshUiData(this@ScanService)
                
                val summary = "Synchronisation terminée avec succès"
                ScanStatusProvider.finishTask(null, summary)
                showFinalNotification("Synchronisation terminée", summary)
            } catch (e: Exception) {
                Log.e(TAG, "Database sync task failed", e)
                ScanStatusProvider.updateProgress(isRunning = false, lastLog = "Erreur: ${e.message}")
            } finally {
                stopForeground(true)
                stopSelf()
            }
        }
    }

    private fun stopCurrentTask() {
        currentJob?.cancel()
        ScanStatusProvider.updateProgress(isRunning = false, lastLog = "Processus annulé par l'utilisateur")
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Phoenix Scan Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progression des scans et enrichissements"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(content: String, progress: Int = 0, total: Int = 0): Notification {
        // PHOENIX: Open MainActivity when clicking notification
        val intent = Intent(this, com.retroplayarch.browser.retroplay.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent, 
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cloud_download_24)
            .setContentTitle("Phoenix - Enrichissement")
            .setContentText(content)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(pendingIntent)

        if (total > 0) {
            builder.setProgress(total, progress, false)
        } else {
            builder.setProgress(0, 0, true)
        }

        return builder.build()
    }

    private fun showFinalNotification(title: String, message: String) {
        val notificationManager = getSystemService(NotificationManager::class.java)
        
        val intent = Intent(this, com.retroplayarch.browser.retroplay.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 1, intent, 
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cloud_download_24)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOngoing(false)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        notificationManager.notify(NOTIFICATION_ID + 1, builder.build())
    }

    private fun saveThumbnailSyncLog(success: Int, partial: Int, skipped: Int, failed: Int, errors: List<String>, skips: List<String>) {
        try {
            val logDir = java.io.File(android.os.Environment.getExternalStorageDirectory(), "retroplayarch/logs")
            if (!logDir.exists()) logDir.mkdirs()
            val logFile = java.io.File(logDir, "last_thumbnail_sync.txt")
            
            val sb = StringBuilder()
            val format = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
            sb.append("--- RetroPlay Thumbnail Sync Log (BG Service) (${format.format(java.util.Date())}) ---\n\n")
            sb.append("Summary:\n")
            sb.append("- Total games processed: ${success + partial + skipped + failed}\n")
            sb.append("- Fully Skipped (All images present): $skipped\n")
            sb.append("- Partial Sync (Added missing types): $partial\n")
            sb.append("- Full Sync (Fresh downloads): $success\n")
            sb.append("- Failed/Missing on server: $failed\n\n")
            
            if (skips.isNotEmpty()) {
                sb.append("Games skipped (already on disk):\n")
                skips.forEach { sb.append("  [SKIP] $it\n") }
                sb.append("\n")
            }

            if (errors.isNotEmpty()) {
                sb.append("Detailed Errors:\n")
                errors.forEach { sb.append("  [FAIL] $it\n") }
            } else {
                sb.append("No errors recorded.\n")
            }
            
            logFile.writeText(sb.toString())
            Log.i(TAG, "Thumbnail sync log saved to: ${logFile.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save thumbnail log", e)
        }
    }

    private var lastNotificationTime = 0L

    private fun updateNotification(current: Int, total: Int, gameName: String) {
        val now = System.currentTimeMillis()
        if (now - lastNotificationTime < 500 && current < total && current > 0) return 
        lastNotificationTime = now
        
        val notificationManager = getSystemService(NotificationManager::class.java)
        val msg = if (total > 0) "Traitement : $gameName ($current/$total)" else "Analyse : $gameName"
        val notification = createNotification(msg, current, total)
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        serviceJob.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
