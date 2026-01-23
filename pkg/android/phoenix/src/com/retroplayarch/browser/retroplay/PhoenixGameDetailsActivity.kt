package com.retroplayarch.browser.retroplay

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.retroplayarch.databinding.ActivityGameDetailsModernBinding
import com.retroplayarch.R
import com.retroplayarch.browser.preferences.util.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.appcompat.app.AlertDialog
import android.view.ContextThemeWrapper
import androidx.lifecycle.lifecycleScope
import android.content.res.ColorStateList
import com.retroplayarch.browser.retroplay.util.ThemeManager

class PhoenixGameDetailsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGameDetailsModernBinding
    private var currentTheme: String? = null
    
    // Material You Dynamic Theming
    private var dynamicColorScheme: ThemeManager.DynamicColorScheme? = null
    
    // Audit State Variables
    private var pendingAuditCore: String? = null
    private var auditLaunchTime: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
        val theme = prefs.getString("selected_theme", "red")
        currentTheme = theme
        
        // One-time wipe of legacy favorites as part of the Favorites Overhaul
        val p = android.preference.PreferenceManager.getDefaultSharedPreferences(this)
        if (!p.getBoolean("favorites_wiped_v3", false)) {
            p.edit()
                .remove("favorites")
                .remove("saved_games")
                .putBoolean("favorites_wiped_v3", true)
                .apply()
            android.util.Log.i("RetroPlay", "Legacy favorites wiped for migration (v3).")
        }
        
        when (theme) {
            "amber" -> setTheme(R.style.Theme_KITT_Amber)
            "green" -> setTheme(R.style.Theme_KITT_Matrix)
            "gray" -> setTheme(R.style.Theme_KITT_Grayscale)
            else -> setTheme(R.style.Theme_KITT)
        }
        
        super.onCreate(savedInstanceState)
        binding = ActivityGameDetailsModernBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val title = intent.getStringExtra("EXTRA_TITLE") ?: "Unknown Game"
        val systemName = intent.getStringExtra("EXTRA_SYSTEM") ?: "Unknown System"
        val coreName = intent.getStringExtra("EXTRA_CORE") ?: "Unknown Core"
        val path = intent.getStringExtra("EXTRA_PATH") ?: ""
        val description = intent.getStringExtra("EXTRA_DESCRIPTION") ?: "No description available."
        val developer = intent.getStringExtra("EXTRA_DEVELOPER") ?: "Unknown Developer"
        val publisher = intent.getStringExtra("EXTRA_PUBLISHER") ?: "Unknown Publisher"
        val genre = intent.getStringExtra("EXTRA_GENRE") ?: "Unknown Genre"
        val released = intent.getStringExtra("EXTRA_RELEASED") ?: "Unknown Year"
        val players = intent.getStringExtra("EXTRA_PLAYERS") ?: "Unknown Players"
        
        // Material You: Load dynamic theme from artwork
        val screenshotPath = intent.getStringExtra("EXTRA_SCREENSHOT_PATH") ?: ""
        lifecycleScope.launch {
            loadDynamicTheme(screenshotPath)
        }

        binding.gameTitle.setText(title)
        
        // Extract Playlist Name
        playlistName = intent.getStringExtra("EXTRA_PLAYLIST_NAME")
        
        // binding.gameSubtitle does not exist, mapping additional info to genre/players/released
        binding.gameGenre.setText(genre)
        binding.gameReleaseDate.setText(released)
        binding.gamePlayers.setText(players)
        
        binding.gameDescription.setText(description)
        
        // Metadata fields
        if (developer == "Unknown Developer" && publisher == "Unknown Publisher") {
            binding.gameDeveloper.setText("Metadata not loaded")
            binding.gamePublisher.setText("")
        } else {
            binding.gameDeveloper.setText(developer)
            binding.gamePublisher.setText(publisher)
        }

        binding.headerBackButton.setOnClickListener {
            finish()
        }

        binding.headerSettingsButton.setOnClickListener { view ->
            // Standardized Settings Menu (Consistent with Game List)
            val wrapper = android.view.ContextThemeWrapper(this, com.retroplayarch.R.style.Theme_KITT)
            val popup = android.widget.PopupMenu(wrapper, view)
            popup.menu.add(0, 1, 0, "Settings")
            popup.menu.add(0, 2, 1, "Fix Playlists")
            popup.menu.add(0, 3, 2, "Select Overlay")

            popup.setOnMenuItemClickListener { menuItem ->
                when (menuItem.itemId) {
                    1 -> {
                        val intent = android.content.Intent(this, PhoenixSettingsActivity::class.java)
                        startActivity(intent)
                        true
                    }
                    2 -> {
                        com.retroplayarch.browser.retroplay.PlaylistManager.showRepairDialog(this) {
                             // No-op for details view, or maybe refresh bindings if needed
                        }
                        true
                    }
                    3 -> {
                        showOverlaySelector()
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }
        
        binding.headerEditButton.setOnClickListener {
            Toast.makeText(this, "Edit metadata not implemented yet", Toast.LENGTH_SHORT).show()
        }
        

        // Favorites Implementation
        val favoriteBtn = binding.favoriteButton // Maps to @id/favorite_button
        val gamePath = path
        
        // Initial State
        var isFav = com.retroplayarch.browser.retroplay.PlaylistManager.isFavorite(this, gamePath)
        updateFavoriteIcon(favoriteBtn, isFav)
        
        // Change Tracking
        var isFavoriteChanged = false

        favoriteBtn.setOnClickListener {
             val newStatus = com.retroplayarch.browser.retroplay.PlaylistManager.toggleFavorite(
                 this, 
                 gamePath, 
                 title, 
                 intent.getStringExtra("EXTRA_CORE_PATH") ?: "", 
                 coreName, 
                 "DETECT", 
                 "RetroPlay Favorites.lpl"
             )
             updateFavoriteIcon(favoriteBtn, newStatus)
             
             if (newStatus) {
                 Toast.makeText(this, "Added to Favorites", Toast.LENGTH_SHORT).show()
             } else {
                 Toast.makeText(this, "Removed from Favorites", Toast.LENGTH_SHORT).show()
             }
             
             // Mark as changed and update Result immediately
             isFavoriteChanged = true
             setResult(RESULT_OK)
        }
        
        // Cheats Implementation
        binding.footerCodesButton.setOnClickListener {
           // Use ROM filename for cheat search (like Images) instead of Display Title
           val romPath = intent.getStringExtra("EXTRA_PATH") ?: ""
           val cleanPath = if (romPath.contains("#")) romPath.substringBefore("#") else romPath
           val romFile = java.io.File(cleanPath)
           val romBaseName = romFile.nameWithoutExtension
           
           showCheatsDialog(systemName, romBaseName)
        }
        


        binding.playButton.setOnClickListener {
            // Priority: User Preference > Intent Extra
            val selectedPath = getCurrentSelectedCorePath()
            val finalPath = if (!selectedPath.isNullOrEmpty()) selectedPath else (intent.getStringExtra("EXTRA_CORE_PATH") ?: "")
            launchCleanGame(path, coreName, finalPath)
        }
        
        // Top Pills: Red (dummy), Green (launch game)
        binding.pillWasm.setOnClickListener {
            Toast.makeText(this, "🔴 Pill - Dummy", Toast.LENGTH_SHORT).show()
        }
        
        binding.pillNative.setOnClickListener {
             // Priority: User Preference > Intent Extra
            val selectedPath = getCurrentSelectedCorePath()
            val finalPath = if (!selectedPath.isNullOrEmpty()) selectedPath else (intent.getStringExtra("EXTRA_CORE_PATH") ?: "")
            launchCleanGame(path, coreName, finalPath)
        }
        
        // Footer buttons (no Play button)
        binding.footerLoadButton.setOnClickListener {
            // Open Save Manager with current core context
            showBrowserDialog(coreName)
        }
        
        binding.coreSelectorCard.setOnClickListener {
             showCoreSelectorDialog(systemName)
        }
        updateCoreSelectorUI(systemName)
    }

    private var playlistName: String? = null

    override fun onResume() {
        super.onResume()
        
        // CHECK FOR THEME CHANGE
        val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
        val newTheme = prefs.getString("selected_theme", "red")
        
        if (newTheme != currentTheme) {
            recreate() // Restart Activity to apply new theme
            return
        }
        
        refreshImages()
        checkForSaves() // Re-check saves on resume (in case new state created)

        // Update Core Selector in case changes happened in CoreManager
        val systemName = intent.getStringExtra("EXTRA_SYSTEM") ?: ""
        if (systemName.isNotEmpty()) {
             updateCoreSelectorUI(systemName)
        }
        
        // --- FIRST RUN AUDIT ---
        if (pendingAuditCore != null) {
            performCoreAudit(pendingAuditCore!!, auditLaunchTime)
            pendingAuditCore = null // Reset Check
            auditLaunchTime = 0L
        }
    }

    private fun updateCoreSelectorUI(systemName: String) {
        val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
        val defaultCorePath = prefs.getString("DEFAULT_CORE_$systemName", null)
        
        if (defaultCorePath != null && java.io.File(defaultCorePath).exists()) {
            val coreFile = java.io.File(defaultCorePath)
            // Try to make it pretty using Info File (Best Source)
            var prettyName = com.retroplayarch.browser.retroplay.save.CoreInfoHelper.getCoreDisplayName(this, coreFile.name)
            
            if (prettyName == null) {
                // Fallback to static mapping
                prettyName = com.retroplayarch.browser.retroplay.CoreMapping.getCoreDisplayName(coreFile.nameWithoutExtension.replace("_libretro_android", ""))
            }
            binding.textSelectedCore.text = prettyName
            
            // Refund Quick Save Dropdown for this core
            setupQuickSaveDropdown(coreFile.name)
        } else {
            binding.textSelectedCore.text = "Auto-Detect / Select Core..."
            // Hide dropdown if no core selected
            setupQuickSaveDropdown("")
        }
    }

    private fun getCurrentSelectedCorePath(): String? {
        val systemName = intent.getStringExtra("EXTRA_SYSTEM") ?: return null
        val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
        return prefs.getString("DEFAULT_CORE_$systemName", null)
    }

    private fun getCurrentSelectedCore(): String {
        val systemName = intent.getStringExtra("EXTRA_SYSTEM") ?: return "Unknown"
        val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
        val defaultCorePath = prefs.getString("DEFAULT_CORE_$systemName", null)
        
        return if (defaultCorePath != null && java.io.File(defaultCorePath).exists()) {
            java.io.File(defaultCorePath).name
        } else {
            // Fallback to the core passed in Intent
            intent.getStringExtra("EXTRA_CORE") ?: "Unknown"
        }
    }

    private fun refreshImages() {
        val thumbCandidates = intent.getStringArrayListExtra("EXTRA_THUMBNAIL_CANDIDATES")
        val screenCandidates = intent.getStringArrayListExtra("EXTRA_SCREENSHOT_CANDIDATES")
        val imagePath = intent.getStringExtra("EXTRA_IMAGE_PATH") ?: ""
        val screenshotPath = intent.getStringExtra("EXTRA_SCREENSHOT_PATH") ?: ""

        loadSmartImage(binding.gameImage, thumbCandidates, imagePath)
        loadSmartImage(binding.gameScreenshotBackground, screenCandidates, screenshotPath)
    }


    
    private fun performCoreAudit(coreFileName: String, launchTime: Long) {
        val roots = com.retroplayarch.browser.retroplay.save.SaveHelper.getBrowserRoots(this)
        val stateRoot = roots.first
        
        var foundFile: java.io.File? = null
        
        // Scan for files modified after launch
        stateRoot.walkTopDown().forEach { file ->
            if (file.isFile && file.lastModified() > launchTime) {
                foundFile = file
                return@forEach
            }
        }
        
        if (foundFile != null) {
            val relativePath = foundFile!!.absolutePath.removePrefix(stateRoot.absolutePath).trimStart('/')
            val folderName = if (relativePath.contains("/")) {
                relativePath.substringBefore("/")
            } else {
                "ROOT" // Wrote to root
            }
            
            com.retroplayarch.browser.retroplay.save.VerifiedCoreMapping.verifyAndStore(this, coreFileName, folderName)
            Toast.makeText(this, "Core Verified & Mapped: $folderName", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchGame(romPath: String, coreName: String, corePath: String, statePath: String? = null) {
        val systemName = intent.getStringExtra("EXTRA_SYSTEM") ?: ""

        // Check if we need to resolve the core
        if (corePath == "DETECTED" || corePath.isEmpty() || corePath.contains("DETECT")) {
            // Priority 1: Check if we have a default core saved for this system
            val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
            val defaultCorePath = prefs.getString("DEFAULT_CORE_$systemName", null)

            if (defaultCorePath != null && java.io.File(defaultCorePath).exists()) {
                val coreFileName = java.io.File(defaultCorePath).name
                Toast.makeText(this, "Launching with: $coreFileName", Toast.LENGTH_SHORT).show()
                proceedLaunch(romPath, defaultCorePath, statePath)
            } else {
                // Priority 2: Ask user (Force Selector)
                showCoreSelectorDialog(systemName) { selectedPath ->
                     proceedLaunch(romPath, selectedPath, statePath)
                }
            }
        } else {
            // Core is explicitly defined in playlist (and presumed valid path validation happens below)
            proceedLaunch(romPath, corePath, statePath)
        }
    }

    private fun showCoreSelectorDialog(systemName: String, onSelection: ((String) -> Unit)? = null) {
        if (systemName.isEmpty()) return

        val progress = android.app.ProgressDialog.show(this, "Scanning Cores", "Please wait...", true)
        
        lifecycleScope.launch {
            // Use getLocalDetailedCores for robust metadata (supports Advanced cores)
            val allCores = com.retroplayarch.browser.retroplay.CoreDownloader.getLocalDetailedCores(this@PhoenixGameDetailsActivity)
            
            val installedAndCompatible = allCores.filter { core -> 
                // Core is guaranteed installed by getLocalDetailedCores
                core.systems.any { it.contains(systemName, ignoreCase = true) }
            }
            
            val coresDir = java.io.File(applicationInfo.dataDir, "cores")
            
            progress.dismiss()
            
            if (installedAndCompatible.isEmpty()) {
                android.app.AlertDialog.Builder(this@PhoenixGameDetailsActivity)
                    .setTitle("No Cores Found")
                    .setMessage("No installed cores found for $systemName.\n\nOpen Core Manager to download?")
                    .setPositiveButton("Download Cores") { _, _ -> 
                val intent = android.content.Intent(this@PhoenixGameDetailsActivity, CoreManagerActivity::class.java)
                intent.putExtra("EXTRA_SYSTEM_NAME", systemName)
                startActivity(intent)
            }
                    .setNegativeButton("Cancel", null)
                    .show()
            } else {
                // PHOENIX: Enhanced Selector with Search and Persistence
                val dialogView = layoutInflater.inflate(R.layout.layout_core_selector_with_options, null)
                val searchView = dialogView.findViewById<androidx.appcompat.widget.SearchView>(R.id.core_search)
                val recyclerView = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.core_list_recycler)
                val cbSystemDefault = dialogView.findViewById<android.widget.CheckBox>(R.id.checkbox_set_default_system)
                val cbGameOnly = dialogView.findViewById<android.widget.CheckBox>(R.id.checkbox_save_for_game)

                val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(this@PhoenixGameDetailsActivity)
                    .setView(dialogView)
                    .setNegativeButton("Annuler", null)
                    .create()

                val adapter = SimpleCoreSelectorAdapter(installedAndCompatible) { selectedCore ->
                    val absolutePath = java.io.File(coresDir, "${selectedCore.id}_libretro_android.so").absolutePath
                    val coreName = selectedCore.displayName

                    // 1. App Preference (Standard Phoenix behavior)
                    val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
                    prefs.edit()
                        .putString("DEFAULT_CORE_$systemName", absolutePath)
                        .apply()

                    // 2. Persistence to LPL (New)
                    // Use resolved playlistName or fallback to system name
                    val plName = playlistName ?: intent.getStringExtra("EXTRA_SYSTEM") ?: ""
                    val gamePath = intent.getStringExtra("EXTRA_PATH") ?: ""

                    if (cbSystemDefault.isChecked) {
                        com.retroplayarch.browser.retroplay.PlaylistManager.setPlaylistDefaultCore(
                            this@PhoenixGameDetailsActivity, plName, absolutePath, coreName
                        )
                    }

                    if (cbGameOnly.isChecked) {
                        com.retroplayarch.browser.retroplay.PlaylistManager.updateCoreForGame(
                            this@PhoenixGameDetailsActivity, plName, gamePath, absolutePath, coreName
                        )
                    }

                    updateCoreSelectorUI(systemName)
                    
                    onSelection?.invoke(absolutePath) ?: run {
                        Toast.makeText(this@PhoenixGameDetailsActivity, "Core sélectionné : $coreName", Toast.LENGTH_SHORT).show()
                    }
                    dialog.dismiss()
                }

                recyclerView.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this@PhoenixGameDetailsActivity)
                recyclerView.adapter = adapter

                searchView.setOnQueryTextListener(object : androidx.appcompat.widget.SearchView.OnQueryTextListener {
                    override fun onQueryTextSubmit(query: String?): Boolean = false
                    override fun onQueryTextChange(newText: String?): Boolean {
                        adapter.filter(newText ?: "")
                        return true
                    }
                })

                dialog.show()
            }
        }
    }


    private fun proceedLaunch(romPath: String, finalCorePath: String, statePath: String? = null) {
        if (romPath.isEmpty() || finalCorePath.isEmpty()) {
            Toast.makeText(this, "Error: Missing game or core path", Toast.LENGTH_SHORT).show()
            return
        }

        // Verify Core Exists
        if (!java.io.File(finalCorePath).exists()) {
             // Try fallback lookup just in case string is an ID not a path
             val coresDir = java.io.File(applicationInfo.dataDir, "cores")
             val tryPath = java.io.File(coresDir, "${finalCorePath}_libretro_android.so")
             
             if (tryPath.exists()) {
                 proceedLaunch(romPath, tryPath.absolutePath, statePath)
                 return
             }
             
             Toast.makeText(this, "Error: Core file not found: $finalCorePath", Toast.LENGTH_LONG).show()
             return
        }

        try {
            // RESTORED DEFAULT ARCHITECTURE
            
            // PHOENIX: Auto-Slot Copy Strategy
            val coreFileName = java.io.File(finalCorePath).name
            val coreDisplayName = com.retroplayarch.browser.retroplay.save.CoreInfoHelper.getCoreDisplayName(this, coreFileName)
            val contentDirName = java.io.File(romPath).parentFile?.name ?: "Unknown"
            
            // Extract ROM base name
            val romFile = java.io.File(romPath)
            var romBaseName = romFile.nameWithoutExtension
            if (romBaseName.contains("#")) {
                romBaseName = romBaseName.substringAfter("#")
                if (romBaseName.contains(".")) {
                    romBaseName = romBaseName.substringBeforeLast(".")
                }
            }

            if (coreDisplayName != null) {
                // 1. Kiosk Injection (Content Directory Override)
                ConfigFileHelper.applyKioskToOverride(this, coreDisplayName, contentDirName)
                
                // 2. Auto-Slot Copy (if save state selected)
                if (statePath != null && java.io.File(statePath).exists()) {
                    // Use same directory as source file
                    val sourceFile = java.io.File(statePath)
                    val saveDir = sourceFile.parentFile
                    val autoSavePath = java.io.File(saveDir, "$romBaseName.state.auto").absolutePath
                    
                    // Copy slot to auto
                    ConfigFileHelper.copySlotToAuto(statePath, autoSavePath)
                    
                    // Enable auto-load via game override
                    ConfigFileHelper.setGameAutoLoad(this, coreDisplayName, romBaseName, true)
                } else {
                    // No save selected - disable auto-load
                    ConfigFileHelper.setGameAutoLoad(this, coreDisplayName, romBaseName, false)
                }
            }
            
            // 3. Get Internal Config Path
            val publicConfig = com.retroplayarch.browser.preferences.util.UserPreferences.getDefaultConfigPath(this)

            // 4. Launch (no statePath needed - auto-save handles it)
            RetroArchLauncher.launch(
                context = this,
                romPath = romPath,
                corePath = finalCorePath,
                statePath = null,
                configFile = publicConfig
            )
            
        } catch (e: Exception) {
            Toast.makeText(this, "Launch Failed: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }
    
    /**
     * Simplified Clean Game Launch
     * Used by PLAY button for fast, no-frills game launching without save state detection.
     * Skips save directory isolation overhead for maximum performance.
     */
    private fun launchCleanGame(romPath: String, coreName: String, corePath: String) {
        val systemName = intent.getStringExtra("EXTRA_SYSTEM") ?: ""
        
        // Validate inputs
        if (romPath.isEmpty()) {
            Toast.makeText(this, "Error: Missing game path", Toast.LENGTH_SHORT).show()
            return
        }

        // Check if we need to resolve the core (same logic as launchGame)
        if (corePath == "DETECTED" || corePath.isEmpty() || corePath.contains("DETECT")) {
            // Priority 1: Check if we have a default core saved for this system
            val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
            val defaultCorePath = prefs.getString("DEFAULT_CORE_$systemName", null)

            if (defaultCorePath != null && java.io.File(defaultCorePath).exists()) {
                val coreFileName = java.io.File(defaultCorePath).name
                Toast.makeText(this, "Launching with: $coreFileName", Toast.LENGTH_SHORT).show()
                proceedCleanLaunch(romPath, defaultCorePath)
            } else {
                // Priority 2: Ask user (Force Selector)
                showCoreSelectorDialog(systemName) { selectedPath ->
                    proceedCleanLaunch(romPath, selectedPath)
                }
            }
        } else {
            // Core is explicitly defined
            proceedCleanLaunch(romPath, corePath)
        }
    }
    
    /**
     * Minimal launch logic without save isolation
     */
    private fun proceedCleanLaunch(romPath: String, finalCorePath: String) {
        val f = java.io.File(finalCorePath)
        
        if (!f.exists()) {
            Toast.makeText(this, "Error: Core file not found: $finalCorePath", Toast.LENGTH_LONG).show()
            return
        }

        try {
            // RESTORED DEFAULT ARCHITECTURE (Clean Launch)
            
            // PHOENIX: Continue/New Game Dialog + Auto-Slot Strategy
            val coreFileName = java.io.File(finalCorePath).name
            val coreDisplayName = com.retroplayarch.browser.retroplay.save.CoreInfoHelper.getCoreDisplayName(this, coreFileName)
            val contentDirName = java.io.File(romPath).parentFile?.name ?: "Unknown"
            
            // Extract ROM base name
            val romFile = java.io.File(romPath)
            var romBaseName = romFile.nameWithoutExtension
            if (romBaseName.contains("#")) {
                romBaseName = romBaseName.substringAfter("#")
                if (romBaseName.contains(".")) {
                    romBaseName = romBaseName.substringBeforeLast(".")
                }
            }

            if (coreDisplayName != null) {
                // 1. Kiosk Injection (Content Directory Override)
                ConfigFileHelper.applyKioskToOverride(this, coreDisplayName, contentDirName)
                
                // 2. Check for Auto-Save
                val autoSavePath = ConfigFileHelper.getAutoSavePath(this, romPath, coreDisplayName)
                
                if (autoSavePath != null) {
                    // Auto-save exists - show dialog
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Sauvegarde Disponible")
                        .setMessage("Une sauvegarde automatique existe. Voulez-vous continuer?")
                        .setPositiveButton("Continuer") { _, _ ->
                            // Enable auto-load and launch
                            ConfigFileHelper.setGameAutoLoad(this, coreDisplayName, romBaseName, true)
                            performLaunch(romPath, finalCorePath)
                        }
                        .setNegativeButton("Nouvelle Partie") { _, _ ->
                            // Disable auto-load and launch
                            ConfigFileHelper.setGameAutoLoad(this, coreDisplayName, romBaseName, false)
                            performLaunch(romPath, finalCorePath)
                        }
                        .setCancelable(false)
                        .show()
                    return // Exit - dialog handles launch
                } else {
                    // No auto-save - proceed with clean launch
                    ConfigFileHelper.setGameAutoLoad(this, coreDisplayName, romBaseName, false)
                }
            }
            
            // 3. Direct Launch (no dialog needed)
            performLaunch(romPath, finalCorePath)
            
        } catch (e: Exception) {
            Toast.makeText(this, "Launch Failed: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }
    
    /**
     * Helper method to perform the actual launch (called by proceedCleanLaunch and dialog)
     */
    private fun performLaunch(romPath: String, corePath: String) {
        try {
            val publicConfig = com.retroplayarch.browser.preferences.util.UserPreferences.getDefaultConfigPath(this)
            
            RetroArchLauncher.launch(
                context = this,
                romPath = romPath,
                corePath = corePath,
                statePath = null,
                configFile = publicConfig
            )
        } catch (e: Exception) {
            Toast.makeText(this, "Launch Failed: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }

    
    // --- Save Menu Implementation ---
    
    // --- Save Menu Implementation ---
    
    // --- Save Menu Implementation ---
    
    private fun checkForSaves() {
        // ALWAYS enable Load button (Browser Mode)
        binding.pillLoad.visibility = android.view.View.VISIBLE
        binding.footerLoadButton.visibility = android.view.View.VISIBLE

        val intentCore = intent.getStringExtra("EXTRA_CORE") ?: ""
        val systemName = intent.getStringExtra("EXTRA_SYSTEM") ?: ""

        // Resolve Effective Core (Use User Preference if set)
        val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
        val defaultCorePath = prefs.getString("DEFAULT_CORE_$systemName", null)
        
        var effectiveCore = intentCore
        if (defaultCorePath != null && java.io.File(defaultCorePath).exists()) {
             effectiveCore = java.io.File(defaultCorePath).name
        }
        
        // --- INLINE QUICK SAVE DROPDOWN ---
        // Setup the new inline dropdown with the effective core
        setupQuickSaveDropdown(effectiveCore)
        // ----------------------------------

        val action = android.view.View.OnClickListener {
             showBrowserDialog(effectiveCore)
        }
        binding.pillLoad.setOnClickListener(action)
        binding.footerLoadButton.setOnClickListener(action)
    }

    // --- QUICK SAVE DROPDOWN LOGIC ---
    
    private fun setupQuickSaveDropdown(coreFileName: String) {
        val card = findViewById<android.view.View>(R.id.quick_save_card) ?: return
        val header = findViewById<android.view.View>(R.id.quick_save_header)
        val recycler = findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.quick_save_recycler)
        val title = findViewById<android.widget.TextView>(R.id.text_quick_save_title)
        val arrow = findViewById<android.widget.ImageView>(R.id.quick_save_arrow)

        val romPath = intent.getStringExtra("EXTRA_PATH") ?: ""
        
        // UPDATE: Use SaveHelper.scanGameSaves (Same as DETECTED tab) for consistency
        val scanRes = com.retroplayarch.browser.retroplay.save.SaveHelper.scanGameSaves(this, romPath, coreFileName)
        val mappedItems = mutableListOf<com.retroplayarch.browser.retroplay.save.QuickSaveHelper.QuickSaveItem>()
        
        // Helper to format display name (Ported from QuickSaveHelper logic)
        fun formatNameFallback(file: java.io.File): String {
            val name = file.name
            if (name.endsWith(".auto") || name.endsWith("auto")) return "Auto Save"
            
            val rawExt = name.substringAfterLast(".", "")
            if (rawExt.startsWith("state") && rawExt.length > 5) {
                return "Slot ${rawExt.substring(5)}"
            } else if (rawExt.toIntOrNull() != null) {
                return "Slot $rawExt"
            } else if (rawExt == "state") {
                return "Slot (Main)"
            }
            return name // Fallback to filename (e.g. for .srm)
        }

        // Map States
        // Map States (Already Sorted by SaveHelper: Auto -> Slot 0 -> Slot N)
        scanRes.first.states.forEach { s ->
            mappedItems.add(
                com.retroplayarch.browser.retroplay.save.QuickSaveHelper.QuickSaveItem(
                    s.file, 
                    // Use the slot string computed by SaveHelper (e.g. "Auto", "Slot 0")
                    s.slotString ?: formatNameFallback(s.file), 
                    s.date, 
                    s.slotString == "Auto",
                    s.screenshotPath  // Pass screenshot PNG path
                )
            )
        }
        
        // Map Saves (SRAM) - Included as requested ("same list")
        scanRes.first.saves.forEach { s ->
             mappedItems.add(
                com.retroplayarch.browser.retroplay.save.QuickSaveHelper.QuickSaveItem(
                    s.file, 
                    "Save (SRAM)", // Explicit label
                    s.date, 
                    false
                )
            )
        }
        
        // CRITICAL: TRUST SAVEHELPER SORTING (Auto -> Slot 0 -> Slot N)
        // Do NOT re-sort by date here, or we lose the slot logic.
        val results = mappedItems
        
        // Show Card (Contracted by default)
        card.visibility = android.view.View.VISIBLE
        recycler.visibility = android.view.View.GONE
        title.text = "Quick Load (${results.size} Available)"
        arrow.rotation = 0f

        // Disable click if empty? User didn't ask. But let's keep interactions clean.
        // If empty, let's grey it out slightly?
        if (results.isEmpty()) {
            card.alpha = 0.6f
            header.isEnabled = false // prevent expanding nothing
        } else {
            card.alpha = 1.0f
            header.isEnabled = true
        }

        // Setup Adapter
        recycler.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)
        recycler.adapter = QuickSaveAdapter(results) { item ->
             // Manual Launch
             val launchCorePath = getLaunchCorePath(coreFileName)
             proceedLaunch(romPath, launchCorePath, item.file.absolutePath)
        }

        // Toggle Listener
        header.setOnClickListener {
            val isVisible = recycler.visibility == android.view.View.VISIBLE
            if (isVisible) {
                // Collapse
                recycler.visibility = android.view.View.GONE
                arrow.animate().rotation(0f).setDuration(200).start()
            } else {
                // Expand
                recycler.visibility = android.view.View.VISIBLE
                arrow.animate().rotation(90f).setDuration(200).start()
            }
        }
    }
    
    // Helper to resolve full path from core filename (reused logic)
    private fun getLaunchCorePath(coreFileName: String): String {
         val coresDir = java.io.File(applicationInfo.dataDir, "cores")
         val potentialFile = java.io.File(coresDir, coreFileName)
         return if (potentialFile.exists()) potentialFile.absolutePath else coreFileName
    }

    private class QuickSaveAdapter(
        private val items: List<com.retroplayarch.browser.retroplay.save.QuickSaveHelper.QuickSaveItem>,
        private val onClick: (com.retroplayarch.browser.retroplay.save.QuickSaveHelper.QuickSaveItem) -> Unit
    ) : androidx.recyclerview.widget.RecyclerView.Adapter<QuickSaveAdapter.ViewHolder>() {

        class ViewHolder(view: android.view.View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
            val name: android.widget.TextView = view.findViewById(R.id.quick_save_name)
            val date: android.widget.TextView = view.findViewById(R.id.quick_save_date)
            val thumbnail: android.widget.ImageView = view.findViewById(R.id.quick_save_thumbnail)
            val iconOverlay: android.widget.ImageView = view.findViewById(R.id.quick_save_icon_overlay)
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val view = android.view.LayoutInflater.from(parent.context).inflate(R.layout.item_quick_save, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.name.text = item.displayName
            holder.date.text = java.text.SimpleDateFormat("MMM dd, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(item.date))
            
            // ===== THUMBNAIL LOGIC =====
            if (item.screenshotPath != null && java.io.File(item.screenshotPath).exists()) {
                // Load PNG screenshot with Glide
                holder.thumbnail.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                com.bumptech.glide.Glide.with(holder.itemView.context)
                    .load(item.screenshotPath)
                    .into(holder.thumbnail)
            } else {
                // Fallback: White Noise Animation
                holder.thumbnail.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                holder.thumbnail.setImageResource(R.drawable.anim_tv_noise)
                
                // Start animation
                val drawable = holder.thumbnail.drawable
                if (drawable is android.graphics.drawable.AnimationDrawable) {
                    drawable.start()
                }
            }
            
            // ===== ICON OVERLAY =====
            if (item.isAuto) {
                holder.iconOverlay.setImageResource(R.drawable.ic_settings_24) // Gear
            } else {
                holder.iconOverlay.setImageResource(R.drawable.ic_save_24) // Floppy
            }
            
            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount() = items.size
    }

    private class SimpleCoreSelectorAdapter(
        private val allCores: List<CoreInfo>,
        private val onSelected: (CoreInfo) -> Unit
    ) : androidx.recyclerview.widget.RecyclerView.Adapter<SimpleCoreSelectorAdapter.ViewHolder>() {
        
        private var filteredCores = allCores

        class ViewHolder(view: android.view.View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
            val name: android.widget.TextView = view.findViewById(R.id.text_core_name)
            val id: android.widget.TextView = view.findViewById(R.id.text_core_id)
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val view = android.view.LayoutInflater.from(parent.context).inflate(R.layout.item_core_simple, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val core = filteredCores[position]
            holder.name.text = core.displayName
            holder.id.text = core.id
            holder.itemView.setOnClickListener { onSelected(core) }
        }

        override fun getItemCount() = filteredCores.size

        fun filter(query: String) {
            filteredCores = if (query.isEmpty()) {
                allCores
            } else {
                allCores.filter { it.displayName.contains(query, ignoreCase = true) || it.id.contains(query, ignoreCase = true) }
            }
            notifyDataSetChanged()
        }
    }

    private fun showBrowserDialog(coreFileName: String) {
        val builder = AlertDialog.Builder(ContextThemeWrapper(this, R.style.Theme_KITT_Dialog))
        val dialogView = layoutInflater.inflate(R.layout.dialog_saves, null)
        
        // Define Views
        val tabLayout = dialogView.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tab_layout)
        val recyclerStates = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.recycler_states)
        val recyclerSram = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.recycler_sram)
        val recyclerDetected = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.recycler_detected)
        val textEmpty = dialogView.findViewById<android.widget.TextView>(R.id.text_empty_msg)

        val textDebugPath = dialogView.findViewById<android.widget.TextView>(R.id.text_debug_path)
        val btnBrowserUp = dialogView.findViewById<android.view.View>(R.id.btn_browser_up)
        val btnClose = dialogView.findViewById<android.view.View>(R.id.btn_close)
        
        builder.setView(dialogView)
        val dialog = builder.create()
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        
        // --- BROWSER STATE ---
        val roots = com.retroplayarch.browser.retroplay.save.SaveHelper.getBrowserRoots(this)
        val rootStateDir = roots.first
        val rootSaveDir = roots.second
        
        var currentStatesPath = rootStateDir
        var currentSavesPath = rootSaveDir
        
        fun getCleanPath(file: java.io.File, root: java.io.File, prefix: String): String {
             if (file.absolutePath == root.absolutePath) return "$prefix/"
             return file.absolutePath.replace(root.absolutePath, prefix)
        }
        
        // --- ADAPTER ACTIONS ---
        fun handleAction(item: com.retroplayarch.browser.retroplay.save.SaveHelper.BrowserItem, action: String, isStateTab: Boolean) {
             if (action == "DELETE") {
                 // Delete Logic
                  AlertDialog.Builder(this)
                    .setTitle("Delete File?")
                    .setMessage("Permanently delete ${item.name}?")
                    .setPositiveButton("Delete") { _, _ ->
                        if (item.file.delete()) {
                             // Refresh
                             if (isStateTab) {
                                 val items = com.retroplayarch.browser.retroplay.save.SaveHelper.browseDirectory(this, currentStatesPath, rootStateDir, listOf("state", "state.auto"))
                                 (recyclerStates.adapter as? BrowserAdapter)?.updateData(items)
                             } else {
                                 val items = com.retroplayarch.browser.retroplay.save.SaveHelper.browseDirectory(this, currentSavesPath, rootSaveDir, listOf("srm", "sav"))
                                 (recyclerSram.adapter as? BrowserAdapter)?.updateData(items)
                             }
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
             } else if (item.type == com.retroplayarch.browser.retroplay.save.SaveHelper.ItemType.FOLDER || item.type == com.retroplayarch.browser.retroplay.save.SaveHelper.ItemType.UP) {
                 // NAVIGATION
                 if (isStateTab) {
                     currentStatesPath = item.file
                     val items = com.retroplayarch.browser.retroplay.save.SaveHelper.browseDirectory(this, currentStatesPath, rootStateDir, listOf("state", "state.auto"))
                     (recyclerStates.adapter as? BrowserAdapter)?.updateData(items)
                 } else {
                     currentSavesPath = item.file
                     val items = com.retroplayarch.browser.retroplay.save.SaveHelper.browseDirectory(this, currentSavesPath, rootSaveDir, listOf("srm", "sav"))
                     (recyclerSram.adapter as? BrowserAdapter)?.updateData(items)
                     (recyclerSram.adapter as? BrowserAdapter)?.updateData(items)
                     textDebugPath.text = getCleanPath(currentSavesPath, rootSaveDir, "Saves")
                 }
                 
                 val currentRoot = if (isStateTab) rootStateDir else rootSaveDir
                 val currentPrefix = if (isStateTab) "States" else "Saves"
                 val currentP = if (isStateTab) currentStatesPath else currentSavesPath
                 textDebugPath.text = getCleanPath(currentP, currentRoot, currentPrefix)
             } else {
                 // LAUNCH FILE
                 val rawPath = intent.getStringExtra("EXTRA_PATH") ?: ""
                 val path = try { java.net.URLDecoder.decode(rawPath, "UTF-8") } catch (e: Exception) { rawPath }
                
                 val coresDir = java.io.File(applicationInfo.dataDir, "cores")
                 val potentialFile = java.io.File(coresDir, coreFileName)
                 val launchCorePath = if (potentialFile.exists()) potentialFile.absolutePath else coreFileName
                 
                 // If it's a STATE, pass it to auto-load.
                 // If it's a SAVE (SRAM), we launch normally (RetroArch finds it in the folder).
                 val statePath = if (item.type == com.retroplayarch.browser.retroplay.save.SaveHelper.ItemType.STATE) item.file.absolutePath else null
                 
                 if (item.type == com.retroplayarch.browser.retroplay.save.SaveHelper.ItemType.SAVE) {
                      Toast.makeText(this, "Save File detected: Launching...", Toast.LENGTH_SHORT).show()
                 }
                 
                 proceedLaunch(path, launchCorePath, statePath)
                 dialog.dismiss()
             }
        }

        val stateAdapter = BrowserAdapter(mutableListOf()) { item, action -> handleAction(item, action, true) }
        val saveAdapter = BrowserAdapter(mutableListOf()) { item, action -> handleAction(item, action, false) }
        val detectedAdapter = BrowserAdapter(mutableListOf()) { item, action -> handleAction(item, action, false) } // Treat as Save/State (isStateTab irrelevant for launch)
        
        recyclerStates.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)
        recyclerStates.adapter = stateAdapter
        
        recyclerSram.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)
        recyclerSram.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)
        recyclerSram.adapter = saveAdapter // Using BrowserAdapter for saves too

        recyclerDetected.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)
        recyclerDetected.adapter = detectedAdapter

        // Setup Tabs
        tabLayout.addTab(tabLayout.newTab().setText("States"))
        tabLayout.addTab(tabLayout.newTab().setText("Saves"))
        tabLayout.addTab(tabLayout.newTab().setText("DETECTED"))
        
        fun refreshTabs(position: Int) {
            // Helper to reset view state
            fun resetRecycler(rv: androidx.recyclerview.widget.RecyclerView) {
                rv.scrollToPosition(0)
                rv.requestLayout()
            }

            if (position == 0) {
                 recyclerStates.visibility = android.view.View.VISIBLE
                 recyclerSram.visibility = android.view.View.GONE
                 recyclerDetected.visibility = android.view.View.GONE // Fix: Ensure detected is hidden
                 
                 val items = com.retroplayarch.browser.retroplay.save.SaveHelper.browseDirectory(this, currentStatesPath, rootStateDir, listOf("state", "state.auto"))
                 stateAdapter.updateData(items)
                 textEmpty.text = if (items.isEmpty()) "Empty Directory" else ""
                 textEmpty.visibility = if (items.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
                 textDebugPath.text = getCleanPath(currentStatesPath, rootStateDir, "States")
                 val isRoot = currentStatesPath.absolutePath == rootStateDir.absolutePath
                 btnBrowserUp.alpha = if (isRoot) 0.3f else 1.0f
                 btnBrowserUp.isEnabled = !isRoot
                 resetRecycler(recyclerStates)
            } else if (position == 1) {
                 recyclerStates.visibility = android.view.View.GONE
                 recyclerSram.visibility = android.view.View.VISIBLE
                 recyclerDetected.visibility = android.view.View.GONE
                 
                 val items = com.retroplayarch.browser.retroplay.save.SaveHelper.browseDirectory(this, currentSavesPath, rootSaveDir, listOf("srm", "sav"))
                 saveAdapter.updateData(items)
                 textEmpty.text = if (items.isEmpty()) "Empty Directory" else ""
                 textEmpty.visibility = if (items.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
                 textDebugPath.text = getCleanPath(currentSavesPath, rootSaveDir, "Saves")
                 val isRoot = currentSavesPath.absolutePath == rootSaveDir.absolutePath
                 btnBrowserUp.alpha = if (isRoot) 0.3f else 1.0f
                 btnBrowserUp.isEnabled = !isRoot
                 resetRecycler(recyclerSram)
            } else {
                 // TAB 2: DETECTED (Smart Scan)
                 recyclerStates.visibility = android.view.View.GONE
                 recyclerSram.visibility = android.view.View.GONE
                 recyclerDetected.visibility = android.view.View.VISIBLE
                 btnBrowserUp.isEnabled = false
                 btnBrowserUp.alpha = 0.3f
                 textDebugPath.text = "Strict Smart Scan"
                 
                 val romPath = intent.getStringExtra("EXTRA_PATH") ?: ""
                 // We need to use the 'coreFileName' passed to showBrowserDialog
                 // UPDATE: Use dynamic selected core from spinner/prefs
                 val dynamicCore = getCurrentSelectedCore()
                 val scanRes = com.retroplayarch.browser.retroplay.save.SaveHelper.scanGameSaves(this, romPath, dynamicCore)
                 
                 // Flatted Results
                 val combinedItems = mutableListOf<com.retroplayarch.browser.retroplay.save.SaveHelper.BrowserItem>()
                 
                 // Add STATES
                 scanRes.first.states.forEach { s ->
                     combinedItems.add(
                        com.retroplayarch.browser.retroplay.save.SaveHelper.BrowserItem(
                            s.file, false, s.file.name, s.date, com.retroplayarch.browser.retroplay.save.SaveHelper.ItemType.STATE
                        )
                     )
                 }
                 
                 // Add SAVES
                 scanRes.first.saves.forEach { s ->
                     combinedItems.add(
                        com.retroplayarch.browser.retroplay.save.SaveHelper.BrowserItem(
                            s.file, false, s.file.name, s.date, com.retroplayarch.browser.retroplay.save.SaveHelper.ItemType.SAVE
                        )
                     )
                 }
                 
                 detectedAdapter.updateData(combinedItems)
                 textEmpty.text = if (combinedItems.isEmpty()) "No Saves Detected via Strict Scan" else ""
                 textEmpty.visibility = if (combinedItems.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
                 resetRecycler(recyclerDetected)
            }
        }
        
        // Navigation Logic
        fun navigateUp() {
            val isStateTab = tabLayout.selectedTabPosition == 0
            val currentPath = if (isStateTab) currentStatesPath else currentSavesPath
            val rootPath = if (isStateTab) rootStateDir else rootSaveDir
            
            if (currentPath.absolutePath != rootPath.absolutePath) {
                 val parent = currentPath.parentFile
                 if (parent != null && parent.absolutePath.startsWith(rootPath.absolutePath)) {
                     if (isStateTab) currentStatesPath = parent else currentSavesPath = parent
                     refreshTabs(tabLayout.selectedTabPosition)
                 }
            }
        }

        btnBrowserUp.setOnClickListener { navigateUp() }
        textDebugPath.setOnClickListener { navigateUp() }

        tabLayout.addOnTabSelectedListener(object : com.google.android.material.tabs.TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: com.google.android.material.tabs.TabLayout.Tab) {
                refreshTabs(tab.position)
            }
            override fun onTabUnselected(tab: com.google.android.material.tabs.TabLayout.Tab) {}
            override fun onTabReselected(tab: com.google.android.material.tabs.TabLayout.Tab) {
                // Refresh when user re-clicks the same tab (e.g., to update DETECTED scan)
                refreshTabs(tab.position)
            }
        })
        
        // Init
        refreshTabs(0)
        
        btnClose.setOnClickListener { dialog.dismiss() }
        dialog.show()
        dialog.window?.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
    }

    // Generic Browser Adapter
    class BrowserAdapter(
        private var items: MutableList<com.retroplayarch.browser.retroplay.save.SaveHelper.BrowserItem>,
        private val onAction: (com.retroplayarch.browser.retroplay.save.SaveHelper.BrowserItem, String) -> Unit
    ) : androidx.recyclerview.widget.RecyclerView.Adapter<BrowserAdapter.ViewHolder>() {

        inner class ViewHolder(view: android.view.View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
            val imgScreenshot: android.widget.ImageView = view.findViewById(R.id.state_screenshot)
            val txtTitle: android.widget.TextView = view.findViewById(R.id.state_title)
            val txtDate: android.widget.TextView = view.findViewById(R.id.state_date)
            val txtDirectory: android.widget.TextView = view.findViewById(R.id.state_directory)
            val btnDelete: android.view.View = view.findViewById(R.id.btn_delete_state)
            val container: android.view.View = view.findViewById(R.id.state_container) ?: view
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val view = android.view.LayoutInflater.from(parent.context).inflate(R.layout.item_save_state, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            
            holder.txtDate.text = if (item.date > 0) java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(item.date)) else ""
            
            when (item.type) {
                com.retroplayarch.browser.retroplay.save.SaveHelper.ItemType.FOLDER -> {
                    holder.txtTitle.text = item.name
                    holder.imgScreenshot.setImageResource(R.drawable.ic_folder_open_24)
                    holder.imgScreenshot.imageTintList = android.content.res.ColorStateList.valueOf(0xFFFFD600.toInt()) // Yellow
                    holder.imgScreenshot.scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE // Keep icon nominal size
                    (holder.imgScreenshot.parent as? androidx.cardview.widget.CardView)?.setCardBackgroundColor(android.graphics.Color.BLACK)
                    
                    holder.txtDirectory.visibility = android.view.View.GONE
                    holder.btnDelete.visibility = android.view.View.INVISIBLE
                }
                com.retroplayarch.browser.retroplay.save.SaveHelper.ItemType.UP -> {
                    holder.txtTitle.text = ".."
                    holder.imgScreenshot.setImageResource(R.drawable.ic_arrow_back_24)
                    holder.imgScreenshot.imageTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)
                    holder.imgScreenshot.scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE // Fix "trop gros"
                    (holder.imgScreenshot.parent as? androidx.cardview.widget.CardView)?.setCardBackgroundColor(android.graphics.Color.BLACK)

                    holder.txtDirectory.visibility = android.view.View.GONE
                    holder.btnDelete.visibility = android.view.View.INVISIBLE
                }
                else -> {
                    // FILE (Save or State)
                    holder.txtTitle.text = item.name
                    holder.txtDirectory.visibility = android.view.View.VISIBLE
                    if (item.type == com.retroplayarch.browser.retroplay.save.SaveHelper.ItemType.STATE) {
                         holder.txtDirectory.text = "STATE"
                         holder.txtDirectory.setTextColor(0xFF29B6F6.toInt()) // Light Blue
                    } else {
                         holder.txtDirectory.text = "SAVE" // Save File
                         holder.txtDirectory.setTextColor(0xFF66BB6A.toInt()) // Green
                    }
                    // holder.txtDirectory.setTextColor(android.graphics.Color.GRAY)
                    holder.btnDelete.visibility = android.view.View.VISIBLE
                    
                    // Screenshot Logic (If state has matching png)
                    holder.imgScreenshot.imageTintList = null
                    val pngPath = item.file.absolutePath.substringBeforeLast(".") + ".png"
                    if (java.io.File(pngPath).exists()) {
                         holder.imgScreenshot.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                         (holder.imgScreenshot.parent as? androidx.cardview.widget.CardView)?.setCardBackgroundColor(android.graphics.Color.BLACK)
                         com.bumptech.glide.Glide.with(holder.itemView.context).load(pngPath).into(holder.imgScreenshot)
                    } else {
                         // Use generic Save icon if no screenshot - "Conteneur Carré" style
                         holder.imgScreenshot.setImageResource(R.drawable.ic_save_24)
                         holder.imgScreenshot.imageTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE) // Icon White
                         holder.imgScreenshot.scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
                         
                         // Background Cyan
                         (holder.imgScreenshot.parent as? androidx.cardview.widget.CardView)?.setCardBackgroundColor(0xFF00E5FF.toInt())
                    }
                }
            }

            holder.container.setOnClickListener { onAction(item, "CLICK") }
            holder.btnDelete.setOnClickListener { onAction(item, "DELETE") }
        }

        override fun getItemCount(): Int = items.size
        
        fun updateData(newItems: List<com.retroplayarch.browser.retroplay.save.SaveHelper.BrowserItem>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }
    }

    private fun downloadThumbnailsForGame() {
        val displayName = intent.getStringExtra("EXTRA_TITLE") ?: ""

        val romPath = intent.getStringExtra("EXTRA_PATH") ?: ""
        val console = intent.getStringExtra("EXTRA_SYSTEM") ?: ""
        
        if (romPath.isEmpty() || console.isEmpty()) {
            Toast.makeText(this, "Missing game information", Toast.LENGTH_SHORT).show()
            return
        }
        
        // Extract basename without extension
        val cleanPath = if (romPath.contains("#")) romPath.substringBefore("#") else romPath
        val romFile = java.io.File(cleanPath)
        val romBaseName = romFile.nameWithoutExtension
        
        // Show confirmation dialog
        android.app.AlertDialog.Builder(this)
            .setTitle("Download Thumbnails")
            .setMessage("Download boxart and screenshot for \"$displayName\"?")
            .setPositiveButton("Download") { _, _ ->
                performThumbnailDownload(romBaseName, console, displayName)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
    
    private fun performThumbnailDownload(gameName: String, console: String, displayName: String) {
        val progressDialog = android.app.ProgressDialog(this)
        progressDialog.setTitle("Downloading Thumbnails")
        progressDialog.setMessage("Preparing...")
        progressDialog.setCancelable(false)
        progressDialog.show()
        
        // Download to RetroArch thumbnails directory
        val basePath = "/storage/emulated/0/retroplayarch/thumbnails/$console"
        
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    ThumbnailDownloader.downloadForGame(
                        context = this@PhoenixGameDetailsActivity,
                        consoleName = console,
                        gameName = gameName,
                        destinationDir = basePath,
                        types = setOf(
                            ThumbnailDownloader.ThumbnailType.BOXART,
                            ThumbnailDownloader.ThumbnailType.SCREENSHOT
                        ),
                        fallbackGameName = displayName
                    ) { status ->
                         // Progress callback loop (optional impl)
                    }
                }
                
                progressDialog.dismiss()
                
                if (result.hasAnyDownload) {
                    val message = "Downloaded:\n" + 
                                  (if (result.boxartDownloaded) "✓ Boxart\n" else "") +
                                  (if (result.screenshotDownloaded) "✓ Screenshot" else "")
                    
                    Toast.makeText(this@PhoenixGameDetailsActivity, message, Toast.LENGTH_LONG).show()
                    refreshImages()
                } else {
                    val errorMsg = result.error ?: "No thumbnails found for this game"
                    Toast.makeText(this@PhoenixGameDetailsActivity, errorMsg, Toast.LENGTH_LONG).show()
                }
                
            } catch (e: Exception) {
                progressDialog.dismiss()
                Toast.makeText(this@PhoenixGameDetailsActivity, "Download failed: ${e.message}", Toast.LENGTH_LONG).show()
                e.printStackTrace()
            }
        }
    }


    private fun loadSmartImage(target: android.widget.ImageView, candidates: java.util.ArrayList<String>?, fallbackPath: String) {
        val validFiles = candidates?.map { java.io.File(it) }?.filter { it.exists() && it.length() > 0 } ?: emptyList()
        
        if (validFiles.isNotEmpty()) {
             val requests = validFiles.map { com.bumptech.glide.Glide.with(this).load(it) }
             var finalRequest = requests[0]
             for (i in 1 until requests.size) { finalRequest = finalRequest.error(requests[i]) }
             
             finalRequest
                .transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade())
                .into(target)
        } else if (fallbackPath.isNotEmpty()) {
             val file = java.io.File(fallbackPath)
             if (file.exists() && file.length() > 0) {
                 com.bumptech.glide.Glide.with(this)
                    .load(file)
                    .transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade())
                    .into(target)
             }
        }
    }

    private fun updateFavoriteIcon(btn: com.google.android.material.button.MaterialButton, isFav: Boolean) {
        if (isFav) {
            btn.setIconResource(com.retroplayarch.R.drawable.ic_favorite_24)
            btn.setIconTintResource(com.retroplayarch.R.color.kitt_red)
        } else {
            btn.setIconResource(com.retroplayarch.R.drawable.ic_favorite_border_24)
            btn.setIconTintResource(com.retroplayarch.R.color.kitt_text_primary) // or default tint
        }
    }


    

    
    private var onManualLoadSuccess: ((List<com.retroplayarch.browser.retroplay.cheat.CheatManager.Cheat>) -> Unit)? = null

    private fun showCheatsDialog(system: String, game: String) {
        val activityContext = this
        val darkContext = android.view.ContextThemeWrapper(activityContext, R.style.Theme_KITT_Dialog)
        
        // Resolve Target Directory (Core-Specific or System)
        val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
        val defaultCorePath = prefs.getString("DEFAULT_CORE_$system", null)
        var targetDir = system
        
        if (defaultCorePath != null) {
            val file = java.io.File(defaultCorePath)
            if (file.exists()) {
                val coreId = file.nameWithoutExtension.replace("_libretro_android", "")
                targetDir = com.retroplayarch.browser.retroplay.CoreMapping.getCoreDisplayName(coreId)
            }
        }
        
        // DEBUG: Verify Target Directory
        android.util.Log.d("CheatDebug", "System: $system, DefaultCorePath: $defaultCorePath, TargetDir: $targetDir")
        
        // Inflate with Dark Context
        val dialogView = android.view.LayoutInflater.from(darkContext).inflate(R.layout.dialog_cheats, null)
        
        // UI Elements
        val tabLayout = dialogView.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tab_layout_cheats)
        val recyclerView = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.recycler_cheats)
        val btnAdd = dialogView.findViewById<android.widget.Button>(R.id.btn_add_cheat)
        val btnLoad = dialogView.findViewById<android.widget.Button>(R.id.btn_load_file) // Now "Browse Storage"
        val btnCancel = dialogView.findViewById<android.widget.Button>(R.id.btn_cancel)
        val btnSave = dialogView.findViewById<android.widget.Button>(R.id.btn_save_install)
        val title = dialogView.findViewById<android.widget.TextView>(R.id.text_dialog_title)
        val emptyText = dialogView.findViewById<android.widget.TextView>(R.id.text_empty_state)

        title.text = "Cheat Manager: $game"
        // Force Header Style
        title.setTextColor(0xFFFFFFFF.toInt())
        title.setBackgroundColor(0xFF212121.toInt())
        
        // Setup Tabs
        tabLayout.removeAllTabs()
        val tabSources = tabLayout.newTab().setText("Sources")
        val tabCollection = tabLayout.newTab().setText("My Collection")
        tabLayout.addTab(tabSources)
        tabLayout.addTab(tabCollection)
        
        // State
        var variants = com.retroplayarch.browser.retroplay.cheat.CheatManager.findCheatVariants(activityContext, system, game)
        
        // Load Active Collection (Strict: Only from Target/Core Directory)
        // If no file exists in Core Dir, Collection is Empty (User must Import from Sources)
        val refFile = com.retroplayarch.browser.retroplay.cheat.CheatManager.findReferenceCheatFile(activityContext, targetDir, game)
        
        val activeCheats = if (refFile != null) 
             com.retroplayarch.browser.retroplay.cheat.CheatManager.parseCheats(refFile, com.retroplayarch.browser.retroplay.cheat.CheatManager.CheatType.RETROARCH).toMutableList()
             else mutableListOf()

        // Helper for Empty State
        fun checkEmptyState() {
             val isSources = tabLayout.selectedTabPosition == 0
             val isEmpty = if (isSources) variants.isEmpty() else activeCheats.isEmpty()
             emptyText.visibility = if (isEmpty) android.view.View.VISIBLE else android.view.View.GONE
             if (isEmpty) {
                 emptyText.text = if (isSources) "No Cheat Files Found" else "No Active Cheats"
             }
        }

        // Adapters
        recyclerView.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(activityContext)
        
        // Collection Adapter
        val collectionAdapter = CheatAdapter(activeCheats) { updatedCheat ->
            val index = activeCheats.indexOfFirst { it.description == updatedCheat.description && it.code == updatedCheat.code }
            if (index != -1) activeCheats[index] = updatedCheat
        }
        collectionAdapter.onDeleteClick = { cheat ->
            activeCheats.remove(cheat)
            collectionAdapter.updateList(activeCheats)
            checkEmptyState()
        }

        // Sources Adapter
        val fileAdapter = CheatFileAdapter(variants) { file ->
             // On File Click -> Show Import Dialog
             showImportDialog(activityContext, file) { selectedCheats ->
                 // Import Logic
                 val startIdx = activeCheats.size
                 val imported = selectedCheats.mapIndexed { i, c -> 
                     c.copy(index = startIdx + i, type = com.retroplayarch.browser.retroplay.cheat.CheatManager.CheatType.RETROARCH) 
                 }
                 activeCheats.addAll(imported)
                 
                 // Switch to Collection Tab
                 tabLayout.selectTab(tabCollection)
                 android.widget.Toast.makeText(activityContext, "Imported ${imported.size} cheats", android.widget.Toast.LENGTH_SHORT).show()
             }
        }

        // Tab Listener
        tabLayout.addOnTabSelectedListener(object : com.google.android.material.tabs.TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: com.google.android.material.tabs.TabLayout.Tab) {
                if (tab.position == 0) {
                    // Sources
                    recyclerView.adapter = fileAdapter
                    btnAdd.visibility = android.view.View.GONE
                    btnLoad.visibility = android.view.View.VISIBLE // Browse Storage
                    btnSave.visibility = android.view.View.GONE
                    checkEmptyState()
                } else {
                    // Collection
                    collectionAdapter.updateList(activeCheats)
                    recyclerView.adapter = collectionAdapter
                    btnAdd.visibility = android.view.View.VISIBLE
                    btnLoad.visibility = android.view.View.GONE
                    btnSave.visibility = android.view.View.VISIBLE
                    checkEmptyState()
                }
            }
            override fun onTabUnselected(tab: com.google.android.material.tabs.TabLayout.Tab) {}
            override fun onTabReselected(tab: com.google.android.material.tabs.TabLayout.Tab) {}
        })

        // Initial State: Sources (User request: Direct to file list)
        recyclerView.adapter = fileAdapter
        btnAdd.visibility = android.view.View.GONE
        btnLoad.visibility = android.view.View.VISIBLE
        btnSave.visibility = android.view.View.GONE

        // Button Listeners
        btnCancel.setOnClickListener { 
            // Save logic is manual now, so cancel just dismisses
            // Wait, native RetroArch needs the file saved.
            // If we modified activeCheats without saving, changes are lost.
            // That's acceptable for "Cancel".
            // Ideally we should warn if unsaved? For now simple dismiss.
            (dialogView.parent as? android.view.ViewGroup)?.removeView(dialogView)
        }
        // Actually btnCancel is from dialog builder, override below.

        btnLoad.setOnClickListener {
             // Browse Storage Manual Fallback
             val initialDir = java.io.File(android.os.Environment.getExternalStorageDirectory(), "GameLibrary-Data/cheats/$system")
             FilePickerDialog(activityContext, initialDir.absolutePath) { selectedFile ->
                 // Same import logic
                 showImportDialog(activityContext, selectedFile) { selectedCheats ->
                     activeCheats.addAll(selectedCheats)
                     tabLayout.selectTab(tabCollection)
                 }
             }.showDialog()
        }
        
        btnAdd.setOnClickListener {
             showAddCheatDialog(activityContext) { desc, code ->
                 val newCheat = com.retroplayarch.browser.retroplay.cheat.CheatManager.Cheat(
                     index = activeCheats.size,
                     description = desc, code = code, enabled = true,
                     type = com.retroplayarch.browser.retroplay.cheat.CheatManager.CheatType.USER
                 )
                 activeCheats.add(newCheat)
                 collectionAdapter.updateList(activeCheats)
             }
        }

        btnSave.setOnClickListener {
            CoroutineScope(Dispatchers.Main).launch {
                val result = withContext(Dispatchers.IO) {
                    com.retroplayarch.browser.retroplay.cheat.CheatManager.installFinalList(activityContext, targetDir, game, activeCheats)
                }
                if (result != null && !result.startsWith("Error:")) {
                    android.widget.Toast.makeText(activityContext, "Saved to: $result", android.widget.Toast.LENGTH_LONG).show()
                } else {
                    android.widget.Toast.makeText(activityContext, "Save Failed: $result", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }

        // Builder uses same darkContext
        val dialog = androidx.appcompat.app.AlertDialog.Builder(darkContext)
            .setView(dialogView)
            .setCancelable(true)
            .create()
            
        // Use XML buttons
        btnCancel.visibility = android.view.View.VISIBLE
        btnCancel.setOnClickListener { dialog.dismiss() }
        
        dialog.show()
    }

    private fun showImportDialog(context: android.content.Context, file: java.io.File, onImport: (List<com.retroplayarch.browser.retroplay.cheat.CheatManager.Cheat>) -> Unit) {
        val cheats = com.retroplayarch.browser.retroplay.cheat.CheatManager.parseCheats(file, com.retroplayarch.browser.retroplay.cheat.CheatManager.CheatType.RETROARCH)
        if (cheats.isEmpty()) {
            android.widget.Toast.makeText(context, "No cheats found in file", android.widget.Toast.LENGTH_SHORT).show()
            return
        }

        val darkContext = android.view.ContextThemeWrapper(context, R.style.Theme_KITT_Dialog)

        // Custom Layout (Use darkContext)
        val layout = android.widget.LinearLayout(darkContext)
        layout.orientation = android.widget.LinearLayout.VERTICAL
        layout.setBackgroundColor(0xFF121212.toInt())
        
        // Custom Header
        val header = android.widget.TextView(darkContext)
        header.text = "Import from ${file.name}"
        header.textSize = 20f
        header.setTypeface(null, android.graphics.Typeface.BOLD)
        header.setTextColor(0xFFFFFFFF.toInt())
        header.setBackgroundColor(0xFF212121.toInt())
        header.setPadding(32, 32, 32, 32)
        layout.addView(header)
        
        // List
        val listView = android.widget.ListView(context)
        listView.choiceMode = android.widget.ListView.CHOICE_MODE_MULTIPLE
        val listParams = android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f)
        listView.layoutParams = listParams
        listView.setBackgroundColor(0xFF121212.toInt())
        listView.cacheColorHint = 0
        listView.divider = android.graphics.drawable.ColorDrawable(0xFF333333.toInt())
        listView.dividerHeight = 1
        
        val items = cheats.map { it.description }
        val checkedItems = BooleanArray(cheats.size) { false }
        
        val adapter = object : android.widget.ArrayAdapter<String>(context, android.R.layout.simple_list_item_multiple_choice, items) {
            override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
                val view = super.getView(position, convertView, parent) as android.widget.CheckedTextView
                view.setTextColor(0xFFFFFFFF.toInt())
                return view
            }
        }
        listView.adapter = adapter
        layout.addView(listView)
        
        // Buttons
        val buttonsLayout = android.widget.LinearLayout(darkContext)
        buttonsLayout.orientation = android.widget.LinearLayout.HORIZONTAL
        buttonsLayout.gravity = android.view.Gravity.END
        buttonsLayout.setPadding(16, 16, 16, 16)
        buttonsLayout.setBackgroundColor(0xFF202020.toInt())
        
        val btnCancel = android.widget.Button(darkContext)
        btnCancel.text = "CANCEL"
        btnCancel.setTextColor(0xFFFFFFFF.toInt())
        btnCancel.setBackgroundColor(0x00000000)
        
        val btnAll = android.widget.Button(darkContext)
        btnAll.text = "ALL"
        btnAll.setTextColor(0xFFFFFFFF.toInt())
        btnAll.setBackgroundColor(0x00000000)
        
        val btnImport = android.widget.Button(darkContext)
        btnImport.text = "IMPORT"
        btnImport.setTextColor(0xFFFFFFFF.toInt())
        btnImport.setBackgroundColor(0x00000000)
        
        buttonsLayout.addView(btnCancel)
        buttonsLayout.addView(btnAll)
        buttonsLayout.addView(btnImport)
        layout.addView(buttonsLayout)

        val dialog = androidx.appcompat.app.AlertDialog.Builder(darkContext)
            // No Title (Use Custom Header)
            .setView(layout)
            .create()
            
        btnCancel.setOnClickListener { dialog.dismiss() }
        
        btnAll.setOnClickListener {
            onImport(cheats)
            dialog.dismiss()
        }
        
        btnImport.setOnClickListener {
            val selected = mutableListOf<com.retroplayarch.browser.retroplay.cheat.CheatManager.Cheat>()
            val checkedPositions = listView.checkedItemPositions
            for (i in 0 until adapter.count) {
                if (checkedPositions.get(i)) {
                    selected.add(cheats[i])
                }
            }
            if (selected.isNotEmpty()) onImport(selected)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showAddCheatDialog(context: android.content.Context, onAdd: (String, String) -> Unit) {
        val darkContext = android.view.ContextThemeWrapper(context, R.style.Theme_KITT_Dialog)
        
        val layout = android.widget.LinearLayout(darkContext)
        layout.orientation = android.widget.LinearLayout.VERTICAL
        layout.setPadding(0, 0, 0, 0) // Reset padding for full width header
        layout.setBackgroundColor(0xFF121212.toInt())
        
        // Custom Header
        val header = android.widget.TextView(darkContext)
        header.text = "Add Custom Cheat"
        header.textSize = 20f
        header.setTypeface(null, android.graphics.Typeface.BOLD)
        header.setTextColor(0xFFFFFFFF.toInt())
        header.setBackgroundColor(0xFF212121.toInt())
        header.setPadding(32, 32, 32, 32)
        layout.addView(header)
        
        // Inputs Container (with padding)
        val inputContainer = android.widget.LinearLayout(context)
        inputContainer.orientation = android.widget.LinearLayout.VERTICAL
        inputContainer.setPadding(32, 32, 32, 32)
        
        val descInput = android.widget.EditText(context)
        descInput.hint = "Description (e.g. Infinite Lives)"
        descInput.setTextColor(0xFFFFFFFF.toInt())
        descInput.setHintTextColor(0xFF888888.toInt())
        inputContainer.addView(descInput)
        
        val codeInput = android.widget.EditText(context)
        codeInput.hint = "Code (e.g. 8009C6E4 03E7)"
        codeInput.setTextColor(0xFFFFFFFF.toInt())
        codeInput.setHintTextColor(0xFF888888.toInt())
        inputContainer.addView(codeInput)
        
        layout.addView(inputContainer)
        
        // Buttons
        val buttonsLayout = android.widget.LinearLayout(darkContext)
        buttonsLayout.orientation = android.widget.LinearLayout.HORIZONTAL
        buttonsLayout.gravity = android.view.Gravity.END
        buttonsLayout.setPadding(0, 16, 0, 0)
        buttonsLayout.setBackgroundColor(0xFF121212.toInt()) 
        
        val btnCancel = android.widget.Button(darkContext)
        btnCancel.text = "CANCEL"
        btnCancel.setTextColor(0xFFFFFFFF.toInt())
        btnCancel.setBackgroundColor(0x00000000)
        
        val btnAdd = android.widget.Button(darkContext)
        btnAdd.text = "ADD"
        btnAdd.setTextColor(0xFFFFFFFF.toInt())
        btnAdd.setBackgroundColor(0x00000000)
        
        buttonsLayout.addView(btnCancel)
        buttonsLayout.addView(btnAdd)
        layout.addView(buttonsLayout)
        
        val dialog = androidx.appcompat.app.AlertDialog.Builder(darkContext)
            // No Title
            .setView(layout)
            .create()
            
        btnCancel.setOnClickListener { dialog.dismiss() }
        btnAdd.setOnClickListener {
             val d = descInput.text.toString()
             val c = codeInput.text.toString()
             if (d.isNotBlank() && c.isNotBlank()) {
                 onAdd(d, c)
                 dialog.dismiss()
             }
        }
        
        dialog.show()
    }

    // Inner Source Adapter
    private class CheatFileAdapter(
        private val files: List<java.io.File>,
        private val onFileClick: (java.io.File) -> Unit
    ) : androidx.recyclerview.widget.RecyclerView.Adapter<CheatFileAdapter.ViewHolder>() {

        class ViewHolder(view: android.view.View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
            val text: android.widget.TextView = view.findViewById(android.R.id.text1)
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val view = android.view.LayoutInflater.from(parent.context)
                .inflate(android.R.layout.simple_list_item_1, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val file = files[position]
            holder.text.text = file.name
            holder.text.setTextColor(android.graphics.Color.WHITE) // Force visible on dark
            holder.itemView.setOnClickListener { onFileClick(file) }
        }

        override fun getItemCount() = files.size
    }

    // Inner Adapter Class
    inner class CheatAdapter(
        private val allCheats: MutableList<com.retroplayarch.browser.retroplay.cheat.CheatManager.Cheat>,
        private val onToggle: (com.retroplayarch.browser.retroplay.cheat.CheatManager.Cheat) -> Unit
    ) : androidx.recyclerview.widget.RecyclerView.Adapter<CheatAdapter.ViewHolder>() {
        
        private var displayList: List<com.retroplayarch.browser.retroplay.cheat.CheatManager.Cheat> = ArrayList()
        var onDeleteClick: ((com.retroplayarch.browser.retroplay.cheat.CheatManager.Cheat) -> Unit)? = null

        fun filterByType(type: com.retroplayarch.browser.retroplay.cheat.CheatManager.CheatType) {
            displayList = allCheats.filter { it.type == type }
            notifyDataSetChanged()
        }

        fun updateList(newList: List<com.retroplayarch.browser.retroplay.cheat.CheatManager.Cheat>) {
            displayList = newList
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val view = layoutInflater.inflate(R.layout.item_cheat, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val cheat = displayList[position]
            
            holder.desc.text = cheat.description
            holder.code.text = cheat.code
            
            // Fix Recycling Interaction
            holder.check.setOnCheckedChangeListener(null)
            holder.check.isChecked = cheat.enabled
            
            // Toggle
            holder.check.setOnCheckedChangeListener { _, isChecked ->
                cheat.enabled = isChecked
                onToggle(cheat)
            }
            
            // Delete visibility
            if (cheat.type == com.retroplayarch.browser.retroplay.cheat.CheatManager.CheatType.USER) {
                holder.deleteBtn.visibility = android.view.View.VISIBLE
                holder.deleteBtn.setOnClickListener { onDeleteClick?.invoke(cheat) }
            } else {
                holder.deleteBtn.visibility = android.view.View.GONE
            }
        }

        override fun getItemCount() = displayList.size

        inner class ViewHolder(view: android.view.View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
            val desc = view.findViewById<android.widget.TextView>(R.id.cheat_row_title)
            val code = view.findViewById<android.widget.TextView>(R.id.cheat_row_code)
            val check = view.findViewById<android.widget.CheckBox>(R.id.checkbox_cheat)
            val deleteBtn = view.findViewById<android.widget.ImageButton>(R.id.btn_delete_cheat)
        }
    }

    private fun showOverlaySelector() {
        val flatOverlays = com.retroplayarch.browser.retroplay.OverlayManager.listFlatOverlays(this)
        
        // Build Display List
        // Index 0 is always "Default (Neo-Retropad)"
        val displayItems = mutableListOf<String>()
        displayItems.add("Default (Neo-Retropad)")
        
        flatOverlays.forEach { displayItems.add(it.name) }
        
        val items = displayItems.toTypedArray()

        android.app.AlertDialog.Builder(this)
            .setTitle("Select Overlay")
            .setItems(items) { _, which ->
                val selectedFile: java.io.File = if (which == 0) {
                    // Default
                    com.retroplayarch.browser.retroplay.OverlayManager.getDefaultOverlayPath(this)
                } else {
                    // Flat Overlay (offset by 1)
                    flatOverlays[which - 1]
                }
                
                applyOverlay(selectedFile)
            }
            .setNeutralButton("Browse...") { _, _ ->
                // Open File Picker at 'overlays/gamepads'
                val rootDir = com.retroplayarch.browser.retroplay.OverlayManager.getOverlaysRootDir(this)
                com.retroplayarch.browser.retroplay.FilePickerDialog(this, rootDir.absolutePath, ".cfg") { pickedFile ->
                    applyOverlay(pickedFile)
                }.showDialog()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
    
    private fun applyOverlay(file: java.io.File) {
        if (com.retroplayarch.browser.retroplay.OverlayManager.setOverlay(this, file)) {
            android.widget.Toast.makeText(this, "Overlay Applied: ${file.name}", android.widget.Toast.LENGTH_SHORT).show()
        } else {
            android.widget.Toast.makeText(this, "Failed to apply overlay", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    
    // ========== Material You Dynamic Theming ==========
    
    /**
     * Extract color palette from game artwork and apply dynamic theme
     */
    private suspend fun loadDynamicTheme(artworkPath: String) {
        if (artworkPath.isEmpty()) return
        
        // Extract palette in background
        dynamicColorScheme = ThemeManager.extractPaletteFromArtwork(artworkPath)
        
        val scheme = dynamicColorScheme ?: return
        
        // Apply to window
        ThemeManager.applyDynamicTheme(this, scheme)
        
        // Apply to views on main thread
        withContext(Dispatchers.Main) {
            applyColorsToViews(scheme)
        }
    }
    
    /**
     * Apply dynamic color scheme to UI elements
     */
    private fun applyColorsToViews(scheme: ThemeManager.DynamicColorScheme) {
        try {
            // ===== HEADER =====
            binding.detailsHeader.setBackgroundColor(scheme.primaryDark)
            
            // Header buttons
            binding.headerBackButton.apply {
                backgroundTintList = ColorStateList.valueOf(scheme.secondary)
                iconTint = ColorStateList.valueOf(scheme.primary)
                strokeColor = ColorStateList.valueOf(scheme.primary)
            }
            
            binding.gameInfoButton.apply {
                backgroundTintList = ColorStateList.valueOf(scheme.secondary)
                iconTint = ColorStateList.valueOf(scheme.primary)
                strokeColor = ColorStateList.valueOf(scheme.primary)
            }
            
            binding.favoriteButton.apply {
                backgroundTintList = ColorStateList.valueOf(scheme.secondary)
                iconTint = ColorStateList.valueOf(scheme.primary)
                strokeColor = ColorStateList.valueOf(scheme.primary)
            }
            
            binding.headerEditButton.apply {
                backgroundTintList = ColorStateList.valueOf(scheme.secondary)
                iconTint = ColorStateList.valueOf(scheme.primary)
                strokeColor = ColorStateList.valueOf(scheme.primary)
            }
            
            binding.headerSettingsButton.apply {
                backgroundTintList = ColorStateList.valueOf(scheme.secondary)
                iconTint = ColorStateList.valueOf(scheme.primary)
                strokeColor = ColorStateList.valueOf(scheme.primary)
            }
            
            // Header title
            binding.headerTitle.setTextColor(scheme.primaryLight)
            
            // ===== CONTENT =====
            
            // Game title
            binding.gameTitle.setTextColor(scheme.primary)
            
            // Metadata text
            binding.gameGenre.setTextColor(scheme.primary)
            binding.gamePlayers.setTextColor(scheme.primary)
            binding.gameReleaseDate.setTextColor(scheme.primary)
            binding.gameDeveloper.setTextColor(scheme.primary)
            
            // ===== CARDS =====
            
            // Core selector card
            binding.coreSelectorCard.apply {
                setStrokeColor(scheme.primary)
                setCardBackgroundColor(scheme.surface)
            }
            binding.textSelectedCore.setTextColor(scheme.primary)
            
            // Quick Save card
            binding.quickSaveCard.apply {
                setStrokeColor(scheme.primary)
                setCardBackgroundColor(scheme.surface)
            }
            binding.textQuickSaveTitle.setTextColor(scheme.primary)
            
            // ===== BUTTONS =====
            
            // Play button (primary action)
            binding.playButton.apply {
                backgroundTintList = ColorStateList.valueOf(scheme.primary)
                setTextColor(scheme.onPrimary)
                iconTint = ColorStateList.valueOf(scheme.onPrimary)
                strokeColor = ColorStateList.valueOf(scheme.primary)
            }
            
            // Gallery button
            binding.viewGalleryButton.apply {
                backgroundTintList = ColorStateList.valueOf(scheme.secondary)
                setTextColor(scheme.primary)
                iconTint = ColorStateList.valueOf(scheme.primary)
                strokeColor = ColorStateList.valueOf(scheme.primary)
            }
            
            // Footer buttons
            binding.footerLoadButton.apply {
                backgroundTintList = ColorStateList.valueOf(scheme.secondary)
                setTextColor(scheme.primary)
                strokeColor = ColorStateList.valueOf(scheme.primary)
            }
            
            binding.footerCodesButton.apply {
                backgroundTintList = ColorStateList.valueOf(scheme.secondary)
                setTextColor(scheme.primary)
                strokeColor = ColorStateList.valueOf(scheme.primary)
            }
            
            // ===== PILL BUTTONS =====
            
            // Dual pill container
            binding.pillNative.setBackgroundColor(scheme.primary)
            binding.pillWasm.setBackgroundColor(scheme.accent)
            
        } catch (e: Exception) {
            android.util.Log.e("RetroPlay", "Error applying dynamic colors: ${e.message}")
            e.printStackTrace()
        }
    }
}
