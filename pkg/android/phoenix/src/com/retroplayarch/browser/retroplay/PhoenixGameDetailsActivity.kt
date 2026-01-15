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

class PhoenixGameDetailsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGameDetailsModernBinding
    private var currentTheme: String? = null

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

        binding.gameTitle.setText(title)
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
            launchGame(path, coreName, intent.getStringExtra("EXTRA_CORE_PATH") ?: "")
        }
        
        // Top Pills: Red (dummy), Green (launch game)
        binding.pillWasm.setOnClickListener {
            Toast.makeText(this, "🔴 Pill - Dummy", Toast.LENGTH_SHORT).show()
        }
        
        binding.pillNative.setOnClickListener {
            launchGame(path, coreName, intent.getStringExtra("EXTRA_CORE_PATH") ?: "")
        }
        
        // Footer buttons (no Play button)
        binding.footerLoadButton.setOnClickListener {
            Toast.makeText(this, "📂 CHARGER - Not yet implemented", Toast.LENGTH_SHORT).show()
        }
        
        // Setup Core Selector Card
        binding.coreSelectorCard.setOnClickListener {
             showCoreSelectorDialog(systemName)
        }
        updateCoreSelectorUI(systemName)
    }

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
    }

    private fun updateCoreSelectorUI(systemName: String) {
        val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
        val defaultCorePath = prefs.getString("DEFAULT_CORE_$systemName", null)
        
        if (defaultCorePath != null && java.io.File(defaultCorePath).exists()) {
            val coreFile = java.io.File(defaultCorePath)
            // Try to make it pretty
            val prettyName = com.retroplayarch.browser.retroplay.CoreMapping.getCoreDisplayName(coreFile.nameWithoutExtension.replace("_libretro_android", ""))
            binding.textSelectedCore.text = prettyName
        } else {
            binding.textSelectedCore.text = "Auto-Detect / Select Core..."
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

        // Use CoreDownloader to find installed cores compatible with this system
        // Running on UI thread but checking files is fast enough for small lists, 
        // ideally should be async but keeping simple for now as CoreDownloader.getAvailableCores reads JSON.
        // Actually, getAvailableCores might be slow. Let's do a quick Thread or simple scan.
        // Using existing logic for now.
        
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
                val displayNames = installedAndCompatible.map { it.displayName }.toTypedArray()
                
                android.app.AlertDialog.Builder(this@PhoenixGameDetailsActivity)
                    .setTitle("Select Core for $systemName")
                    .setItems(displayNames) { _, which ->
                        val selectedCore = installedAndCompatible[which]
                        val absolutePath = java.io.File(coresDir, "${selectedCore.id}_libretro_android.so").absolutePath
                        
                        // Save Preference
                        getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
                            .edit()
                            .putString("DEFAULT_CORE_$systemName", absolutePath)
                            .apply()
                            
                        updateCoreSelectorUI(systemName)
                        
                        onSelection?.invoke(absolutePath) ?: run {
                            Toast.makeText(this@PhoenixGameDetailsActivity, "Default Core set to: ${selectedCore.displayName}", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNeutralButton("Manage Cores...") { _, _ ->
                         val intent = android.content.Intent(this@PhoenixGameDetailsActivity, CoreManagerActivity::class.java)
                         intent.putExtra("EXTRA_SYSTEM_NAME", systemName)
                         startActivity(intent)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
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
            val retroClass = Class.forName("com.retroplayarch.browser.retroactivity.RetroActivityFuture")
            val intent = android.content.Intent(this, retroClass)
            
            // Standard RetroArch Extras
            // Standard RetroArch Extras
            intent.putExtra("ROM", romPath)
            intent.putExtra("LIBRETRO", finalCorePath)
            
            // Direct Save State Loading (User Requested Method)
            if (statePath != null) {
                intent.putExtra("SAVESTATE", statePath)
                // We do NOT use "savestate_auto_load" in config because SAVESTATE extra handles it natively
            }
            
            // Prepare Overrides
            val overrides = mutableMapOf<String, String>()
            // No longer injecting allow_save overrides via config here, relying on Native handling.

            // Kiosk Mode Injection
            val kioskConfig = ConfigFileHelper.createKioskConfig(this, overrides)
            intent.putExtra("CONFIGFILE", kioskConfig)
            
            intent.putExtra("IME", android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD))
            intent.putExtra("DATADIR", applicationInfo.dataDir)
            intent.putExtra("APK", applicationInfo.sourceDir)
            intent.putExtra("SDCARD", android.os.Environment.getExternalStorageDirectory().absolutePath)
            intent.putExtra("EXTERNAL", android.os.Environment.getExternalStorageDirectory().absolutePath + "/Android/data/" + packageName + "/files")
            
            // Dynamic Config Injection: Point cheats to the system-specific folder
            try {
                val systemName = intent.getStringExtra("EXTRA_SYSTEM") ?: ""
                if (systemName.isNotEmpty()) {
                    val configPath = kioskConfig
                    val config = com.retroplayarch.browser.preferences.util.ConfigFile(configPath)
                    
                    val cheatsDir = java.io.File(applicationInfo.dataDir, "cheats/$systemName")
                    config.setString("cheat_database_path", cheatsDir.absolutePath)
                    config.setBoolean("apply_cheats_after_load", true) 
                    config.setBoolean("cheat_settings_enable", true)
                    config.write(configPath)
                }
            } catch (e: Exception) {
                e.printStackTrace() 
            }

            startActivity(intent)
        } catch (e: ClassNotFoundException) {
            Toast.makeText(this, "Error: RetroActivity not found", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        } catch (e: Exception) {
            Toast.makeText(this, "Launch Failed: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }
    
    // --- Save Menu Implementation ---
    
    // --- Save Menu Implementation ---
    
    // --- Save Menu Implementation ---
    
    private fun checkForSaves() {
        val rawPath = intent.getStringExtra("EXTRA_PATH") ?: return
        val path = try { java.net.URLDecoder.decode(rawPath, "UTF-8") } catch (e: Exception) { rawPath }
        val intentCore = intent.getStringExtra("EXTRA_CORE") ?: ""
        val systemName = intent.getStringExtra("EXTRA_SYSTEM") ?: ""

        // Resolve Effective Core (Use User Preference if set)
        val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
        val defaultCorePath = prefs.getString("DEFAULT_CORE_$systemName", null)
        
        var effectiveCore = intentCore
        if (defaultCorePath != null && java.io.File(defaultCorePath).exists()) {
             effectiveCore = java.io.File(defaultCorePath).name
             android.util.Log.d("RetroSaveHelper", "Using Preferred Core: $effectiveCore")
        } else {
             android.util.Log.d("RetroSaveHelper", "Using Value from Playlist: $effectiveCore")
        }
        
        CoroutineScope(Dispatchers.IO).launch {
            val result = com.retroplayarch.browser.retroplay.save.SaveHelper.scanGameSaves(this@PhoenixGameDetailsActivity, path, effectiveCore)
            val savesData = result.first
            val debugLog = result.second
            
            withContext(Dispatchers.Main) {
                // ALWAYS visible for debugging
                binding.pillLoad.visibility = android.view.View.VISIBLE
                binding.footerLoadButton.visibility = android.view.View.VISIBLE
                
                val action = android.view.View.OnClickListener {
                    if (savesData.states.isNotEmpty() || savesData.saves.isNotEmpty()) {
                        showSaveDialog(savesData, effectiveCore)
                    } else {
                        // Show Debug Dialog
                        AlertDialog.Builder(ContextThemeWrapper(this@PhoenixGameDetailsActivity, R.style.Theme_KITT_Dialog))
                            .setTitle("No Saves Found")
                            .setMessage("Core Used: $effectiveCore\n\nDebug Info:\n" + debugLog.joinToString("\n"))
                            .setPositiveButton("OK", null)
                            .show()
                    }
                }
                binding.pillLoad.setOnClickListener(action)
                binding.footerLoadButton.setOnClickListener(action)
            }
        }
    }

    private fun showSaveDialog(gameSaves: com.retroplayarch.browser.retroplay.save.SaveHelper.GameSaves, coreFileName: String) {
        val builder = AlertDialog.Builder(ContextThemeWrapper(this, R.style.Theme_KITT_Dialog))
        val dialogView = layoutInflater.inflate(R.layout.dialog_saves, null)
        
        // Define Views
        val tabLayout = dialogView.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tab_layout)
        val recyclerStates = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.recycler_states)
        val recyclerSram = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.recycler_sram)
        val textEmpty = dialogView.findViewById<android.widget.TextView>(R.id.text_empty_msg)
        val btnClose = dialogView.findViewById<android.view.View>(R.id.btn_close)
        
        // Setup Dialog
        builder.setView(dialogView)
        val dialog = builder.create()
        
        // Full Screen
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        
        // Adapters
        val stateAdapter = SaveStateAdapter(gameSaves.states.toMutableList()) { state, action ->
            if (action == "LOAD") {
                val rawPath = intent.getStringExtra("EXTRA_PATH") ?: ""
                val path = try { java.net.URLDecoder.decode(rawPath, "UTF-8") } catch (e: Exception) { rawPath }
                val finalCorePath = intent.getStringExtra("EXTRA_CORE_PATH") ?: ""
                proceedLaunch(path, finalCorePath, state.file.absolutePath)
                dialog.dismiss()
            }
        }
        
        val sramAdapter = SramAdapter(gameSaves.saves.toMutableList()) { saveFile, action ->
            if (action == "DELETE") {
                AlertDialog.Builder(this)
                    .setTitle("Delete Save?")
                    .setMessage("This will permanently delete ${saveFile.file.name}")
                    .setPositiveButton("Delete") { _, _ ->
                        if (saveFile.file.delete()) {
                            android.widget.Toast.makeText(this, "Deleted", android.widget.Toast.LENGTH_SHORT).show()
                            // Ideally refresh list here, but dismiss is safer for sync
                            dialog.dismiss()
                        } else {
                            android.widget.Toast.makeText(this, "Failed to delete", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
        
        recyclerStates.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)
        recyclerStates.adapter = stateAdapter
        
        recyclerSram.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)
        recyclerSram.adapter = sramAdapter

        // Setup Tabs
        tabLayout.addTab(tabLayout.newTab().setText("States (${gameSaves.states.size})"))
        tabLayout.addTab(tabLayout.newTab().setText("Saves (${gameSaves.saves.size})"))
        
        tabLayout.addOnTabSelectedListener(object : com.google.android.material.tabs.TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: com.google.android.material.tabs.TabLayout.Tab) {
                if (tab.position == 0) {
                    // States
                    recyclerStates.visibility = android.view.View.VISIBLE
                    recyclerSram.visibility = android.view.View.GONE
                    textEmpty.visibility = if (stateAdapter.itemCount == 0) android.view.View.VISIBLE else android.view.View.GONE
                    if (stateAdapter.itemCount == 0) textEmpty.text = "No Save States Found"
                } else {
                    // Saves
                    recyclerStates.visibility = android.view.View.GONE
                    recyclerSram.visibility = android.view.View.VISIBLE
                    textEmpty.visibility = if (sramAdapter.itemCount == 0) android.view.View.VISIBLE else android.view.View.GONE
                    if (sramAdapter.itemCount == 0) textEmpty.text = "No Save Files Found"
                }
            }
            override fun onTabUnselected(tab: com.google.android.material.tabs.TabLayout.Tab) {}
            override fun onTabReselected(tab: com.google.android.material.tabs.TabLayout.Tab) {}
        })
        
        // Init State
        if (gameSaves.states.isEmpty() && gameSaves.saves.isNotEmpty()) {
            tabLayout.getTabAt(1)?.select()
        } else {
            // Default logic to invoke listener
            // Manually firing visibility for initial state 0
            recyclerStates.visibility = android.view.View.VISIBLE
            recyclerSram.visibility = android.view.View.GONE
            textEmpty.visibility = if (gameSaves.states.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
            if (gameSaves.states.isEmpty()) textEmpty.text = "No Save States Found"
        }

        btnClose.setOnClickListener {
            dialog.dismiss()
        }
        
        dialog.show()
        // Force Full Screen
        dialog.window?.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
    }
    
    // Inner Adapter Class for States
    class SaveStateAdapter(
        private var items: MutableList<com.retroplayarch.browser.retroplay.save.SaveHelper.SaveState>,
        private val onAction: (com.retroplayarch.browser.retroplay.save.SaveHelper.SaveState, String) -> Unit
    ) : androidx.recyclerview.widget.RecyclerView.Adapter<SaveStateAdapter.ViewHolder>() {

        inner class ViewHolder(view: android.view.View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
            val imgScreenshot: android.widget.ImageView = view.findViewById(R.id.state_screenshot)
            val txtTitle: android.widget.TextView = view.findViewById(R.id.state_title)
            val txtDate: android.widget.TextView = view.findViewById(R.id.state_date)
            val btnDelete: android.view.View = view.findViewById(R.id.btn_delete_state)
            val container: android.view.View = view.findViewById(R.id.state_container) ?: view
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val view = android.view.LayoutInflater.from(parent.context).inflate(R.layout.item_save_state, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.txtTitle.text = "${item.slotString} (${item.file.name})"
            holder.txtDate.text = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(item.date))
            
            if (item.screenshotPath != null) {
                com.bumptech.glide.Glide.with(holder.itemView.context)
                    .load(item.screenshotPath)
                    .into(holder.imgScreenshot)
                holder.imgScreenshot.imageTintList = null
            } else {
                holder.imgScreenshot.setImageResource(R.drawable.ic_image_24) // Fallback
            }
            
            holder.container.setOnClickListener { onAction(item, "LOAD") }
            holder.btnDelete.setOnClickListener { onAction(item, "DELETE") }
        }

        override fun getItemCount() = items.size
    }

    // Inner Adapter Class for SRAM (Saves)
    class SramAdapter(
        private var items: MutableList<com.retroplayarch.browser.retroplay.save.SaveHelper.SaveFile>,
        private val onAction: (com.retroplayarch.browser.retroplay.save.SaveHelper.SaveFile, String) -> Unit
    ) : androidx.recyclerview.widget.RecyclerView.Adapter<SramAdapter.ViewHolder>() {

        inner class ViewHolder(view: android.view.View) : androidx.recyclerview.widget.RecyclerView.ViewHolder(view) {
            val imgScreenshot: android.widget.ImageView = view.findViewById(R.id.state_screenshot)
            val txtTitle: android.widget.TextView = view.findViewById(R.id.state_title)
            val txtDate: android.widget.TextView = view.findViewById(R.id.state_date)
            val btnDelete: android.view.View = view.findViewById(R.id.btn_delete_state)
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val view = android.view.LayoutInflater.from(parent.context).inflate(R.layout.item_save_state, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.txtTitle.text = item.file.name
            holder.txtDate.text = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(item.date))
            
            // Generic Icon
            holder.imgScreenshot.setImageResource(R.drawable.ic_save_24)
            holder.imgScreenshot.imageTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#B0BEC5"))
            
            holder.btnDelete.setOnClickListener { onAction(item, "DELETE") }
            // No load click
        }

        override fun getItemCount() = items.size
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
}
