package com.retroplayarch.browser.retroplay

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.retroplayarch.databinding.ActivityPhoenixSettingsBinding
import com.retroplayarch.R
import java.text.SimpleDateFormat
import java.util.Locale
import java.io.File
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.lifecycleScope

class PhoenixSettingsActivity : AppCompatActivity() {
    
    private lateinit var binding: ActivityPhoenixSettingsBinding
    
    override fun onCreate(savedInstanceState: Bundle?) {
        applyTheme()
        super.onCreate(savedInstanceState)
        binding = ActivityPhoenixSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        setupListeners()
        updateStatusTexts()
        updateThemeStatus()
    }

    private val PREFS_NAME = "RetroPlayPrefs"
    private val KEY_THEME = "selected_theme"

    private fun applyTheme() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val theme = prefs.getString(KEY_THEME, "red")
        when (theme) {
            "amber" -> setTheme(R.style.Theme_KITT_Amber)
            "green" -> setTheme(R.style.Theme_KITT_Matrix)
            "gray" -> setTheme(R.style.Theme_KITT_Grayscale)
            else -> setTheme(R.style.Theme_KITT)
        }
    }
    
    private fun setupListeners() {
        binding.backButton.setOnClickListener {
            finish()
        }
        
        binding.themeCard.setOnClickListener {
            showThemeDialog()
        }
        
        binding.infoCard.setOnClickListener {
            downloadInfoFiles()
        }
        
        binding.databasesCard.setOnClickListener {
            downloadDatabases()
        }

        binding.thumbnailsCard.setOnClickListener {
            downloadThumbnails()
        }
        
        binding.assetsCard.setOnClickListener {
            downloadAssets()
        }
        
        binding.cheatsCard.setOnClickListener {
            downloadCheats()
        }
        
        binding.overlaysCard.setOnClickListener {
            downloadOverlays()
        }
        
        binding.shadersCard.setOnClickListener {
            downloadShaders()
        }

        binding.shadersSlangCard.setOnClickListener {
            downloadSlangShaders()
        }

        binding.audioFiltersCard.setOnClickListener {
            downloadAudioFilters()
        }

        binding.videoFiltersCard.setOnClickListener {
            downloadVideoFilters()
        }
        
        binding.autoconfigCard.setOnClickListener {
            downloadAutoconfig()
        }
        
        binding.coresCard.setOnClickListener {
            startActivity(Intent(this, CoreManagerActivity::class.java))
        }
        
        binding.advancedCard.setOnClickListener {
            startActivity(Intent(this, com.retroplayarch.browser.mainmenu.MainMenuActivity::class.java))
        }

        binding.scanCard.setOnClickListener {
            showScanDialog()
        }

        binding.fixPlaylistsCard.setOnClickListener {
            PlaylistManager.showRepairDialog(this)
        }
        
        binding.dumpConfigCard.setOnClickListener {
            val result = com.retroplayarch.browser.preferences.util.UserPreferences.dumpConfigToExternal(this)
            android.app.AlertDialog.Builder(this)
                .setTitle("Config Dump")
                .setMessage(result)
                .setPositiveButton("OK", null)
                .show()
        }
    }
    
    private fun updateStatusTexts() {
        // TODO: Re-implement status formatting
        // Update cores count
        // Update cores count requires coroutine now
        lifecycleScope.launch {
            val installedCores = withContext(Dispatchers.IO) {
                CoreDownloader.getInstalledCores(this@PhoenixSettingsActivity)
            }
            if (installedCores.isNotEmpty()) {
                binding.coresStatus.text = "${installedCores.size} cores installed"
            } else {
                binding.coresStatus.text = "Download & update emulator cores"
            }
        }
    }

    private fun updateThemeStatus() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val theme = prefs.getString(KEY_THEME, "red")
        val label = when (theme) {
            "amber" -> "K.A.R.R. (Amber)"
            "green" -> "Matrix (Green)"
            "gray" -> "GLaDOS (Monochrome)"
            else -> "K.I.T.T. (Red)"
        }
        binding.themeStatus.text = "Current: $label"
    }

    private fun showThemeDialog() {
        val themes = arrayOf("K.I.T.T. (Red)", "K.A.R.R. (Amber)", "Matrix (Green)", "GLaDOS (Monochrome)")
        val values = arrayOf("red", "amber", "green", "gray")
        
        android.app.AlertDialog.Builder(this)
            .setTitle("Select Interface Theme")
            .setItems(themes) { _, which ->
                val selectedValue = values[which]
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putString(KEY_THEME, selectedValue)
                    .apply()
                
                // Sync with RetroArch Ozone Theme (GLUI supports this!)
                syncRetroArchTheme(selectedValue)
                
                // Restart to apply
                recreate()
            }
            .show()
    }

    private fun syncRetroArchTheme(themeValue: String) {
        val ozoneThemeId = when (themeValue) {
            "red" -> "13"    // Vaughn (Red/Dark)
            "amber" -> "3"   // Gruvbox Dark (Amber/Brown)
            "green" -> "21"  // User corrected: 20 was wrong, 21 works (matches GLUI dump)
            "gray" -> "2"    // Nord (Blue/Gray/White)
            else -> "0"      // Basic White
        }

        // Mapping for GLUI (MaterialUI) as fallback or if user uses GLUI
        val materialuiThemeId = when (themeValue) {
            // IDs based on RetroArch materialui.c enum order:
            // 0=Blue, 1=BlueGrey, 2=DarkBlue, 3=Green, 4=Red, 5=Yellow, ...
            // 10=Nord, 11=GruvboxDark, ... 21=HackingTheKernel
            "red" -> "19"    // Cutie Red
            "amber" -> "11"  // Gruvbox Dark
            "green" -> "21"  // Hacking The Kernel
            "gray" -> "10"   // Nord
            else -> "0"      // Blue
        }

        try {
            val configPath = com.retroplayarch.browser.preferences.util.UserPreferences.getDefaultConfigPath(this)
            val configFile = java.io.File(configPath)
            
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
                
                // Optional: Show Toast for debug confirmation if needed (Removed to be silent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }


    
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
                updateStatusTexts()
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

                // Prepare options
                val playlistNames = playlists.map { it.name }.sorted()
                val options = (listOf("All Playlists") + playlistNames).toTypedArray()

                android.app.AlertDialog.Builder(this)
                    .setTitle("Select Console")
                    .setItems(options) { _, which ->
                         if (which == 0) {
                             startBatchDownload(playlists) // Download ALL
                         } else {
                             // Find selected playlist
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
        // Collect all games to download
        val allGames = targetPlaylists.flatMap { playlist ->
            playlist.items.map { item ->
                 // Create a transient GameItem-like structure or just pass data directly
                 // We need to construct absolute paths
                 val romFile = File(if (item.path.contains("#")) item.path.substringBefore("#") else item.path)
                 val romBaseName = romFile.nameWithoutExtension
                 
                 // Return a data holder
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
                 
                 // Fix: Append console name to path so it matches RetroArch structure (thumbnails/{System}/Named_Boxarts/...)
                 val gameThumbnailsDir = "$thumbnailsDir/$consoleName"

                 val result = ThumbnailDownloader.downloadForGame(
                     context = this@PhoenixSettingsActivity,
                     consoleName = consoleName,
                     gameName = romBaseName,
                     destinationDir = gameThumbnailsDir,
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
                 
                 val builder = android.app.AlertDialog.Builder(this@PhoenixSettingsActivity)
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

    override fun onResume() {
        super.onResume()
        updateStatusTexts()
    }

    // --- Library Scanning ---

    private fun showScanDialog() {
        val defaultPath = "/storage/emulated/0/GameLibrary-Data/roms"
        val prefs = getSharedPreferences("retroplay", android.content.Context.MODE_PRIVATE)
        val lastPath = prefs.getString("last_scan_path", defaultPath) ?: defaultPath

        // Use Custom Directory Picker
        val picker = DirectoryPickerDialog(this, lastPath) { selectedFile ->
            // Save selection
            prefs.edit().putString("last_scan_path", selectedFile.absolutePath).apply()
            // Start Scan
            startLibraryScan(selectedFile)
        }
        
        picker.showDialog()
    }

    private fun startLibraryScan(rootDir: File) {
        val progressDialog = android.app.ProgressDialog(this)
        progressDialog.setTitle("Scanning Library")
        progressDialog.setMessage("Analyzing files...")
        progressDialog.setCancelable(false)
        progressDialog.show()

        Thread {
            // Callback for updates
            val updateCallback: (String) -> Unit = { status ->
                runOnUiThread { progressDialog.setMessage(status) }
            }

            // Run Scan
            val result = PlaylistScanner.scanDirectory(this, rootDir, updateCallback)
            
            // Show result on UI Thread
            runOnUiThread {
                progressDialog.dismiss()
                
                // Show result
                val sb = StringBuilder()
                sb.append("Scan Complete!\n\n")
                sb.append("Games Found: ${result.addedGames}\n")
                sb.append("Playlists Created/Updated: ${result.updatedPlaylists}\n")
                
                val hasIssues = result.errors.isNotEmpty() || result.skippedFiles.isNotEmpty()
                
                if (hasIssues) {
                    sb.append("\nIssues Found: ${result.errors.size + result.skippedFiles.size}\n")
                    sb.append("Tap DETAILS to see log.")
                }

                val builder = android.app.AlertDialog.Builder(this@PhoenixSettingsActivity)
                    .setTitle("Scan Results")
                    .setMessage(sb.toString())
                    .setPositiveButton("OK", null)
                
                if (hasIssues) {
                    builder.setNeutralButton("DETAILS") { _, _ ->
                         val allLogs = result.errors + result.skippedFiles
                         showDetailsDialog("Scan Logs", allLogs)
                    }
                }
                    
                builder.show()
            }
        }.start()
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
