package com.retroplayarch.browser.retroplay

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.retroplayarch.databinding.ActivityOnlineUpdaterBinding
import com.retroplayarch.R
import java.io.File
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.lifecycleScope

class OnlineUpdaterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnlineUpdaterBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Apply theme if you have custom theme logic, referencing Base Activity logic is better but for now strictly standard:
        // (Assuming standard AppTheme or inherited)

        binding = ActivityOnlineUpdaterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupListeners()
    }

    private fun setupListeners() {
        binding.backButton.setOnClickListener {
            finish()
        }

        // [NEW] Update Core List
        binding.updateCoreListCard.setOnClickListener {
            updateCoreList()
        }

        // Migrated Updaters
        binding.infoCard.setOnClickListener { downloadInfoFiles() }
        binding.databasesCard.setOnClickListener { downloadDatabases() }
        binding.thumbnailsCard.setOnClickListener { downloadThumbnails() }
        binding.assetsCard.setOnClickListener { downloadAssets() }
        binding.cheatsCard.setOnClickListener { downloadCheats() }
        binding.overlaysCard.setOnClickListener { downloadOverlays() }
        binding.shadersCard.setOnClickListener { downloadShaders() }
        binding.shadersSlangCard.setOnClickListener { downloadSlangShaders() }
        binding.audioFiltersCard.setOnClickListener { downloadAudioFilters() }
        binding.videoFiltersCard.setOnClickListener { downloadVideoFilters() }
        binding.autoconfigCard.setOnClickListener { downloadAutoconfig() }
    }

    // --- New Feature: Core List Updater ---
    private fun updateCoreList() {
        // Show indeterminate progress
        val pd = android.app.ProgressDialog(this)
        pd.setTitle("Updating Core List")
        pd.setMessage("Fetching latest index from buildbot...")
        pd.setCancelable(false)
        pd.show()

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                // Call the new cache update function
                CoreDownloader.updateExtendedIndex(this@OnlineUpdaterActivity)
                
                withContext(Dispatchers.Main) {
                    pd.dismiss()
                    android.app.AlertDialog.Builder(this@OnlineUpdaterActivity)
                        .setTitle("Success")
                        .setMessage("Core list updated successfully.\n\nRestart Core Manager to see new cores.")
                        .setPositiveButton("OK", null)
                        .show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    pd.dismiss()
                    android.app.AlertDialog.Builder(this@OnlineUpdaterActivity)
                        .setTitle("Update Failed")
                        .setMessage("Could not update core list: ${e.message}")
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
        }
    }

    // --- Migrated Logic from PhoenixSettingsActivity ---

    private fun downloadInfoFiles() {
        showDownloadProgress("Downloading Info Files") {
            val success = AssetsDownloader.downloadInfoFiles(this) { progress, status ->
                updateDownloadProgress(progress, status)
            }
            val count = if (success) countFiles(AssetsDownloader.getInfoPath(this)) else -1
            handleDownloadResult(count, "Info Files")
        }
    }

    private fun downloadDatabases() {
        showDownloadProgress("Downloading Databases") {
            val success = AssetsDownloader.downloadDatabases(this) { progress, status ->
                updateDownloadProgress(progress, status)
            }
            val count = if (success) countFiles(AssetsDownloader.getDatabasePath(this)) else -1
            handleDownloadResult(count, "Databases")
        }
    }

    private fun downloadAssets() {
        showDownloadProgress("Downloading Assets Bundle") {
            val success = AssetsDownloader.downloadAssets(this) { progress, status ->
                updateDownloadProgress(progress, status)
            }
            val count = if (success) countFiles(AssetsDownloader.getAssetsPath(this)) else -1
            handleDownloadResult(count, "Assets Bundle")
        }
    }

    private fun downloadCheats() {
        showDownloadProgress("Downloading Cheats") {
            val success = AssetsDownloader.downloadCheats(this) { progress, status ->
                updateDownloadProgress(progress, status)
            }
            val count = if (success) countFiles(AssetsDownloader.getCheatsPath(this)) else -1
            handleDownloadResult(count, "Cheats")
        }
    }

    private fun downloadOverlays() {
        showDownloadProgress("Downloading Overlays") {
            val success = AssetsDownloader.downloadOverlays(this) { progress, status ->
                updateDownloadProgress(progress, status)
            }
            val count = if (success) countFiles(AssetsDownloader.getOverlaysPath(this)) else -1
            handleDownloadResult(count, "Overlays")
        }
    }

    private fun downloadShaders() {
        showDownloadProgress("Downloading Shaders (GLSL)") {
            val success = AssetsDownloader.downloadShaders(this) { progress, status ->
                updateDownloadProgress(progress, status)
            }
            val count = if (success) countFiles(AssetsDownloader.getShadersPath(this)) else -1
            handleDownloadResult(count, "Shaders (GLSL)")
        }
    }

    private fun downloadSlangShaders() {
        showDownloadProgress("Downloading Shaders (Slang)") {
            val success = AssetsDownloader.downloadSlangShaders(this) { progress, status ->
                updateDownloadProgress(progress, status)
            }
            val count = if (success) countFiles(AssetsDownloader.getSlangShadersPath(this)) else -1
            handleDownloadResult(count, "Shaders (Slang)")
        }
    }

    private fun downloadAudioFilters() {
        showDownloadProgress("Downloading Audio Filters") {
            val success = AssetsDownloader.downloadAudioFilters(this) { progress, status ->
                updateDownloadProgress(progress, status)
            }
            val count = if (success) countFiles(AssetsDownloader.getAudioFiltersPath(this)) else -1
            handleDownloadResult(count, "Audio Filters")
        }
    }

    private fun downloadVideoFilters() {
        showDownloadProgress("Downloading Video Filters") {
            val success = AssetsDownloader.downloadVideoFilters(this) { progress, status ->
                updateDownloadProgress(progress, status)
            }
            val count = if (success) countFiles(AssetsDownloader.getVideoFiltersPath(this)) else -1
            handleDownloadResult(count, "Video Filters")
        }
    }

    private fun downloadAutoconfig() {
        showDownloadProgress("Downloading Controller Configs") {
            val success = AssetsDownloader.downloadAutoconfig(this) { progress, status ->
                updateDownloadProgress(progress, status)
            }
            val count = if (success) countFiles(AssetsDownloader.getAutoconfigPath(this)) else -1
            handleDownloadResult(count, "Controller Configs")
        }
    }

    private fun countFiles(path: String): Int {
        val root = File(path)
        if (!root.exists()) return 0
        return root.walkTopDown().filter { it.isFile }.count()
    }

    // Helper to reduce boilerplate
    private var activeProgressDialog: android.app.ProgressDialog? = null

    private fun showDownloadProgress(title: String, action: () -> Unit) {
        val pd = android.app.ProgressDialog(this)
        pd.setTitle(title)
        pd.setMessage("Connecting...")
        pd.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL)
        pd.max = 100
        pd.setCancelable(false)
        pd.show()
        activeProgressDialog = pd
        
        Thread {
            action()
        }.start()
    }

    private fun updateDownloadProgress(progress: Int, status: String) {
        runOnUiThread {
            activeProgressDialog?.progress = progress
            activeProgressDialog?.setMessage(status)
        }
    }

    private fun handleDownloadResult(count: Int, assetName: String) {
        runOnUiThread {
            activeProgressDialog?.dismiss()
            activeProgressDialog = null
            
            if (count >= 0) {
                android.app.AlertDialog.Builder(this)
                    .setTitle("Update Complete")
                    .setMessage("Successfully verified integrity of $assetName.\n\nExtracted $count files.")
                    .setPositiveButton("OK", null)
                    .show()
            } else {
                Toast.makeText(this, "Failed to update $assetName", Toast.LENGTH_LONG).show()
            }
        }
    }
    
    // Thumbnail Downloader Logic (Same as before)
    private fun downloadThumbnails() {
        val progressDialog = android.app.ProgressDialog(this)
        progressDialog.setTitle("Loading Playlists")
        progressDialog.setMessage("Please wait...")
        progressDialog.setCancelable(false)
        progressDialog.show()

        Thread {
            val playlists = PlaylistManager.loadPlaylists(this)
            
            runOnUiThread {
                progressDialog.dismiss()
                
                if (playlists.isEmpty()) {
                    Toast.makeText(this, "No playlists found. Scan for content first.", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }

                val playlistNames = playlists.map { it.name }.sorted()
                val options = (listOf("All Playlists") + playlistNames).toTypedArray()

                android.app.AlertDialog.Builder(this)
                    .setTitle("Select Console")
                    .setItems(options) { _, which ->
                         if (which == 0) {
                             startBatchDownload(playlists)
                         } else {
                             val selectedName = options[which]
                             val selectedPlaylist = playlists.find { it.name == selectedName }
                             if (selectedPlaylist != null) {
                                 startBatchDownload(listOf(selectedPlaylist))
                             }
                         }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }.start()
    }

    private fun startBatchDownload(targetPlaylists: List<PlaylistManager.LplPlaylist>) {
        val allGames = targetPlaylists.flatMap { playlist ->
            playlist.items.map { item ->
                 val romFile = File(if (item.path.contains("#")) item.path.substringBefore("#") else item.path)
                 val romBaseName = romFile.nameWithoutExtension
                 Triple(playlist.name, romBaseName, item.label)
            }
        }

        if (allGames.isEmpty()) {
             Toast.makeText(this, "No games found in selected playlist(s)", Toast.LENGTH_SHORT).show()
             return
        }

        val progressDialog = android.app.ProgressDialog(this)
        progressDialog.setTitle("Downloading Thumbnails")
        progressDialog.setMessage("Preparing...")
        progressDialog.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL)
        progressDialog.max = allGames.size
        progressDialog.setCancelable(false)
        progressDialog.show()

        val thumbnailsDir = android.os.Environment.getExternalStorageDirectory().absolutePath + "/retroplayarch/thumbnails"

        GlobalScope.launch(Dispatchers.IO) {
             var successCount = 0
             var existingCount = 0
             var failCount = 0
             val errorLog = mutableListOf<String>()
             
             allGames.forEachIndexed { index, (consoleName, romBaseName, label) ->
                 
                 runOnUiThread {
                     progressDialog.progress = index
                     progressDialog.secondaryProgress = index + 1
                     progressDialog.setMessage("Downloading: $label")
                 }
                 
                 val gameThumbnailsDir = "$thumbnailsDir/$consoleName"

                 val result = ThumbnailDownloader.downloadForGame(
                     context = this@OnlineUpdaterActivity,
                     consoleName = consoleName,
                     gameName = romBaseName,
                     destinationDir = gameThumbnailsDir,
                     thumbnailsBaseDir = thumbnailsDir, // Pass the base directory
                     types = setOf(
                        ThumbnailDownloader.ThumbnailType.BOXART,
                        ThumbnailDownloader.ThumbnailType.SCREENSHOT
                     ),
                     fallbackGameName = label
                 )
                 
                 if (result.hasAnyDownload) {
                     if (result.newlyDownloaded) {
                        successCount++
                     } else {
                        existingCount++
                     }
                 } else {
                     failCount++
                     errorLog.add("$label: Not found in Libretro database")
                 }
             }
             
             runOnUiThread {
                 progressDialog.dismiss()
                 val message = "New Downloads: $successCount\nAlready Existed: $existingCount\nMissing/Failed: $failCount"
                 
                 val builder = android.app.AlertDialog.Builder(this@OnlineUpdaterActivity)
                     .setTitle("Download Complete")
                     .setMessage(message)
                     .setPositiveButton("OK", null)
                 
                 if (errorLog.isNotEmpty()) {
                     builder.setNeutralButton("DETAILS") { _, _ ->
                         showDetailsDialog("Thumbnail Failures", errorLog)
                     }
                 }
                     
                 builder.show()
             }
        }
    }
    
    private fun showDetailsDialog(title: String, logs: List<String>) {
        val scrollView = android.widget.ScrollView(this)
        val textView = android.widget.TextView(this)
        textView.text = logs.joinToString("\n")
        textView.setPadding(30, 20, 30, 20)
        textView.textSize = 12f
        scrollView.addView(textView)
        
        android.app.AlertDialog.Builder(this)
            .setTitle(title)
            .setView(scrollView)
            .setPositiveButton("Close", null)
            .show()
    }
}
