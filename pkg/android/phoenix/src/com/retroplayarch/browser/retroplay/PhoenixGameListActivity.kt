package com.retroplayarch.browser.retroplay

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import com.retroplayarch.databinding.ActivityGameListBinding
import com.retroplayarch.R
import com.retroplayarch.browser.mainmenu.MainMenuActivity
import com.retroplayarch.browser.retroplay.CoreManagerActivity
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.cancel
import com.retroplayarch.browser.retroplay.db.RDBManager

class PhoenixGameListActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGameListBinding
    private lateinit var alphabetManager: AlphabetManager
    
    // Hold all games for search purposes
    private var cachedAllGames: List<GameItem> = emptyList()
    
    // Pagination
    private var currentFilteredGames: List<GameItem> = emptyList()
    private var currentPage: Int = 0
    private val PAGE_SIZE = 20
    private val activityScope = CoroutineScope(Dispatchers.Main + Job())

    private val adapter = PhoenixGameAdapter(
        games = emptyList(),
        onItemClick = { game -> openGameDetails(game) },
        onPlayClick = { game -> launchGame(game) }
    )

    private var currentTheme: String = "red"

    override fun onCreate(savedInstanceState: Bundle?) {
        // Initial Theme Load
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        currentTheme = prefs.getString("selected_theme", "red") ?: "red"
        applyTheme()
        
        super.onCreate(savedInstanceState)
        
        binding = ActivityGameListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        setupAlphabetManager()
        setupRecyclerView()
        setupListeners()
        
        // Permission Check
        checkRuntimePermissions()
    }
    
    private val REQUEST_CODE_PERMISSIONS = 123
    
    private fun checkRuntimePermissions() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            val permissionsNeeded = mutableListOf<String>()
            val permissionsList = mutableListOf<String>()
            
            if (checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                permissionsList.add(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                permissionsNeeded.add("Read External Storage")
            }
            if (checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                permissionsList.add(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                permissionsNeeded.add("Write External Storage")
            }
            
            if (permissionsList.isNotEmpty()) {
                requestPermissions(permissionsList.toTypedArray(), REQUEST_CODE_PERMISSIONS)
            } else {
                loadPlaylists()
            }
        } else {
            loadPlaylists()
        }
    }
    
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_PERMISSIONS) {
            // Regardless of result, try to load. If failed, it will just show distinct emptiness or handle it gracefully-ish.
            // Ideally we show a dialog if denied, but for now let's just proceed.
            loadPlaylists()
        }
    }

    override fun onResume() {
        super.onResume()
        
        // Check for theme change
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val newTheme = prefs.getString("selected_theme", "red") ?: "red"
        
        if (newTheme != currentTheme) {
            recreate()
            return
        }
        
        // Removed forced loadPlaylists() to preserve scroll position.
        // Data is loaded in onCreate.
        // If specific refresh needed, use explicit triggers.
    }

    override fun onDestroy() {
        super.onDestroy()
        activityScope.cancel()
    }

    private fun setupAlphabetManager() {
        alphabetManager = AlphabetManager(
            this,
            binding.alphabetRow1,
            binding.alphabetRow2,
            binding.alphabetRow3
        ) { filteredGames ->
            // Callback when alphabet filter changes
            updateAdapter(filteredGames)
        }
    }

    private fun setupRecyclerView() {
        binding.recyclerView.layoutManager = GridLayoutManager(this, 2) 
        binding.recyclerView.adapter = adapter
    }

    private fun setupListeners() {
        binding.consoleConfigButton.setOnClickListener { view ->
            // Ensure Popup is Themed (Material Dark / KITT)
            val wrapper = android.view.ContextThemeWrapper(this, com.retroplayarch.R.style.Theme_KITT)
            val popup = android.widget.PopupMenu(wrapper, view)
            
            // Add Builtin Playlists (Favorites, History, etc.)
            val builtins = cachedAllGames.map { it.playlistName }
                .distinct()
                .filter { isBuiltinPlaylist(it) }
                .sorted()
            
            var order = 0
            builtins.forEach { name ->
                val title = if (name == "content_favorites") "Favorites" else if (name == "content_history") "History" else name
                popup.menu.add(100, order, order, title)
                order++
            }
            
            // Separator logic is implicit in groups or ordering
            popup.menu.add(0, 1, 10, "Settings")
            popup.menu.add(0, 2, 11, "Fix Playlists")
            popup.menu.add(0, 3, 12, "Select Overlay")

            popup.setOnMenuItemClickListener { menuItem ->
                if (menuItem.groupId == 100) {
                    // Builtin Selection
                    // Find actual name based on title (reverse mapping or index)
                    // Easier: map indexing
                    val name = builtins[menuItem.itemId]
                    filterByPlaylist(name)
                    true
                } else {
                    when (menuItem.itemId) {
                        1 -> {
                            startActivity(Intent(this, PhoenixSettingsActivity::class.java))
                            true
                        }
                        2 -> {
                            PlaylistManager.showRepairDialog(this) {
                                 loadPlaylists()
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
            }
            popup.show()
        }

        binding.favoritesButton.setOnClickListener {
             filterByPlaylist("content_favorites")
        }
        
        // Footer Favorites Filter (acts same as header button for consistency)
        binding.favoritesFilterButton.setOnClickListener {
             filterByPlaylist("content_favorites")
        }

        binding.searchToggleButton.setOnClickListener {
            if (binding.searchInputLayout.visibility == View.VISIBLE) {
                binding.searchInputLayout.visibility = View.GONE
                binding.searchInput.text.clear() // Clear search when closing
                // Restore logic is handled by text clearing which triggers watcher
            } else {
                binding.searchInputLayout.visibility = View.VISIBLE
            }
        }
        
        binding.consoleManagerButton.setOnClickListener { view ->
             showCoreMenu(view)
        }

        binding.consoleSelectorButton.setOnClickListener {
             showConsoleSelector()
        }
        
        binding.searchInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val query = s.toString().trim()
                performSearch(query)
            }
        })

        binding.searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH ||
                actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                
                val imm = getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                imm.hideSoftInputFromWindow(binding.searchInput.windowToken, 0)
                binding.searchInput.clearFocus()
                true
            } else {
                false
            }

        }

        // Pagination Listeners
        binding.paginationPrev.setOnClickListener {
            if (currentPage > 0) {
                currentPage--
                updatePaginationDisplay()
            }
        }

        binding.paginationNext.setOnClickListener {
             val totalPages = (currentFilteredGames.size + PAGE_SIZE - 1) / PAGE_SIZE
             if (currentPage < totalPages - 1) {
                 currentPage++
                 updatePaginationDisplay()
             }
        }
    }
        
    // State
    private var currentPlaylist: String = ""
    private val PREFS_NAME = "RetroPlayPrefs"
    private val KEY_LAST_PLAYLIST = "last_featured_playlist"

    private fun isBuiltinPlaylist(name: String): Boolean {
        return name == "content_favorites" || name == "content_history" || name.startsWith("content_")
    }

    private fun performSearch(query: String) {
        // Filter by current playlist first (strict, no "All" fallback)
        val baseList = cachedAllGames.filter { it.playlistName == currentPlaylist }
        
        if (query.isNotEmpty()) {
            // Search Mode: Hide alphabet, show matches directly from baseList
            binding.alphabetRow1.visibility = View.GONE
            binding.alphabetRow2.visibility = View.GONE
            binding.alphabetRow3.visibility = View.GONE
            
            val filtered = baseList.filter { it.title.contains(query, ignoreCase = true) }
            updateAdapter(filtered)
        } else {
            // Browse Mode: Show alphabet, use manager with baseList
            binding.alphabetRow1.visibility = View.VISIBLE
            binding.alphabetRow2.visibility = View.VISIBLE
            binding.alphabetRow3.visibility = View.VISIBLE
            
            alphabetManager.setup(baseList)
        }
    }

    private fun loadPlaylists() {
        binding.loadingProgress.visibility = View.VISIBLE
        
        activityScope.launch {
            val allGames = withContext(Dispatchers.IO) {
                val playlists = PlaylistManager.loadPlaylists(this@PhoenixGameListActivity)
                
                // Note: RDB System Loading moved to openGameDetails (Lazy Load) to prevent OOM/Startup Lag

                // Resolve Thumbnails Dir from retroarch.cfg
                val configPath = com.retroplayarch.browser.preferences.util.UserPreferences.getDefaultConfigPath(this@PhoenixGameListActivity)
                val config = com.retroplayarch.browser.preferences.util.ConfigFile(configPath)
                var thumbnailsDirRaw = config.getString("thumbnails_directory")
                var thumbnailsDir = if (thumbnailsDirRaw != null && thumbnailsDirRaw.isNotEmpty()) {
                    thumbnailsDirRaw.replace("\"", "").trim()
                } else {
                    android.os.Environment.getExternalStorageDirectory().absolutePath + "/retroplayarch/thumbnails"
                }
                
                playlists.flatMap { playlist -> 
                    playlist.items.map { item ->
                        val rawPath = if (item.path.contains("#")) item.path.substringBefore("#") else item.path
                        val cleanPath = rawPath.trim().replace("\r", "").replace("\n", "")
                        val romFile = File(cleanPath)
                        val romBaseName = romFile.nameWithoutExtension.trim()
                        val romDir = romFile.parentFile
                        
                        val safeRomName = romBaseName.replace("[&*/:`\"<>?\\\\|]".toRegex(), "_")
                        val safeLabel = item.label.replace("[&*/:`\"<>?\\\\|]".toRegex(), "_")
                        
                        val boxartCandidates = mutableListOf<String>()
                        val snapCandidates = mutableListOf<String>()
                        
                        // Priority 1: Check Local "media" folder
                        val searchDirs = listOfNotNull(romDir, romDir?.parentFile)
                        val extensions = listOf(".png", ".jpg", ".jpeg", ".PNG", ".JPG", ".JPEG")
                        val mediaFolders = listOf("media", "Media")
                        val boxFolders = listOf("box2d", "Box2D", "named_boxarts", "Named_Boxarts")
                        val snapFolders = listOf("screenshot", "screenshots", "snaps", "named_snaps")
                        
                        searchDirs.forEach { dir ->
                            mediaFolders.forEach { media ->
                                 boxFolders.forEach { box ->
                                     extensions.forEach { ext ->
                                         boxartCandidates.add("${dir.absolutePath}/$media/$box/$romBaseName$ext")
                                     }
                                 }
                                 snapFolders.forEach { snap ->
                                     extensions.forEach { ext ->
                                         snapCandidates.add("${dir.absolutePath}/$media/$snap/$romBaseName$ext")
                                     }
                                 }
                            }
                        }

                        // Priority 2: Check Configured Thumbnails Directory
                        val foldersToCheck = mutableListOf(playlist.name)
                        if (item.db_name.isNotEmpty()) {
                            val dbFolderName = item.db_name.removeSuffix(".lpl").removeSuffix(".rdb")
                            if (dbFolderName != playlist.name) {
                                foldersToCheck.add(dbFolderName)
                            }
                        }

                        // Soft-Match for Arcade
                        val arcadeKeywords = listOf("Arcade", "MAME", "FBNeo", "CPS", "NeoGeo")
                        if (arcadeKeywords.any { playlist.name.contains(it, ignoreCase = true) }) {
                            val commonFolders = listOf("MAME", "FinalBurn Neo", "Arcade")
                            foldersToCheck.addAll(commonFolders.filter { !foldersToCheck.contains(it) })
                        }
                        
                        foldersToCheck.forEach { folder ->
                            boxartCandidates.add("$thumbnailsDir/$folder/Named_Boxarts/$safeRomName.png")
                            boxartCandidates.add("$thumbnailsDir/$folder/Named_Boxarts/$safeLabel.png")
                            snapCandidates.add("$thumbnailsDir/$folder/Named_Snaps/$safeRomName.png")
                            snapCandidates.add("$thumbnailsDir/$folder/Named_Snaps/$safeLabel.png")
                        }
                        
                        // Core Inheritance Logic
                        var finalCorePath = item.core_path
                        var finalCoreName = item.core_name
                        
                        if ((finalCorePath == "DETECT" || finalCorePath.isEmpty()) && 
                            playlist.default_core_path != "DETECT" && 
                            playlist.default_core_path.isNotEmpty()) {
                            finalCorePath = playlist.default_core_path
                            finalCoreName = playlist.default_core_name
                        }

                        // Metadata is fetched Lazy on Click
                        GameItem(
                            title = item.label,
                            description = item.path,
                            path = item.path,
                            system = playlist.name,
                            corePath = finalCorePath,
                            coreName = finalCoreName,
                            crc32 = item.crc32,
                            dbName = item.db_name,
                            playlistName = playlist.name,
                            imagePath = boxartCandidates.firstOrNull() ?: "",
                            screenshotPath = snapCandidates.firstOrNull() ?: "",
                            thumbnailCandidates = boxartCandidates,
                            screenshotCandidates = snapCandidates
                        )
                    }
                }
            }

            // Back on Main Thread
            binding.loadingProgress.visibility = View.GONE
            cachedAllGames = allGames
            
            if (allGames.isEmpty()) {
                binding.emptyState.visibility = View.VISIBLE
                binding.gamesCount.text = "0 jeux"
            } else {
                binding.emptyState.visibility = View.GONE
                
                val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                val intentPlaylist = intent.getStringExtra("EXTRA_PLAYLIST")
                val lastPlaylist = intentPlaylist ?: prefs.getString(KEY_LAST_PLAYLIST, null)
                val availablePlaylists = allGames.map { it.playlistName }.distinct().sorted()
                
                // Prefer non-builtin if possible, unless last was builtin
                if (lastPlaylist != null && availablePlaylists.contains(lastPlaylist)) {
                    filterByPlaylist(lastPlaylist)
                } else {
                    // Find first non-builtin
                    val defaultPl = availablePlaylists.firstOrNull { !isBuiltinPlaylist(it) } ?: availablePlaylists.firstOrNull()
                    if (defaultPl != null) {
                        filterByPlaylist(defaultPl)
                    } else {
                        // All filtering failed (empty?)
                        // filterByPlaylist("All") - removed logic
                        // Show empty? or just nothing.
                    }
                }
            }
        }
    }

    private fun showConsoleSelector() {
        if (cachedAllGames.isEmpty()) {
             Toast.makeText(this, "No playlists loaded", Toast.LENGTH_SHORT).show()
             return
        }

        // Get unique playlists but EXCLUDE builtins from this selector
        val playlists = cachedAllGames.map { it.playlistName }
            .distinct()
            .filter { !isBuiltinPlaylist(it) }
            .sorted()
            
        if (playlists.isEmpty()) {
             // Maybe only favorites exist?
             Toast.makeText(this, "No console playlists found (Check Settings for Favorites)", Toast.LENGTH_LONG).show()
             return
        }
        
        val items = playlists.toTypedArray()
        
        // Find current selection index
        val selectedIndex = playlists.indexOf(currentPlaylist)

        android.app.AlertDialog.Builder(this)
            .setTitle("Select Console")
            .setSingleChoiceItems(items, selectedIndex) { dialog, which ->
                filterByPlaylist(items[which])
                dialog.dismiss() // Dismiss immediately on selection like a Spinner
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun filterByPlaylist(playlistName: String) {
        currentPlaylist = playlistName
        
        // Save selection
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_PLAYLIST, playlistName)
            .apply()
        
        // Update Selector Button Text (Pretty print Favorites)
        var displayName = playlistName
        if (playlistName == "content_favorites") displayName = "FAVORITES"
        else if (playlistName == "content_history") displayName = "HISTORY"
        
        binding.consoleSelectorButton.text = "${displayName.uppercase()} ▼"

        val filteredGames = cachedAllGames.filter { it.playlistName == playlistName }
        
        // Push filtered list to AlphabetManager
        alphabetManager.setup(filteredGames)
        
        // Reset Search if active? Or re-apply? 
        // User asked to "arrange search". Let's clear search on playlist change to avoid confusion.
        if (binding.searchInput.text.isNotEmpty()) {
             binding.searchInput.text.clear()
        }
    }
        private fun applyTheme() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val theme = prefs.getString("selected_theme", "red")
        
        when (theme) {
            "amber" -> setTheme(R.style.Theme_KITT_Amber)
            "green" -> setTheme(R.style.Theme_KITT_Matrix)
            "gray" -> setTheme(R.style.Theme_KITT_Grayscale)
            else -> setTheme(R.style.Theme_KITT)
        }
    }

    
    private fun updateAdapter(games: List<GameItem>) {
        binding.gamesCount.text = "${games.size} jeux"
        
        currentFilteredGames = games
        currentPage = 0 // Reset to first page on new filter
        updatePaginationDisplay()
    }

    private fun updatePaginationDisplay() {
        if (currentFilteredGames.isEmpty()) {
            adapter.updateData(emptyList())
            binding.paginationFooter.visibility = View.GONE
            return
        }

        binding.paginationFooter.visibility = View.VISIBLE
        
        val totalPages = (currentFilteredGames.size + PAGE_SIZE - 1) / PAGE_SIZE
        // Clamp currentPage just in case
        if (currentPage >= totalPages) currentPage = totalPages - 1
        if (currentPage < 0) currentPage = 0

        // Slice data
        val startIndex = currentPage * PAGE_SIZE
        val endIndex = kotlin.math.min(startIndex + PAGE_SIZE, currentFilteredGames.size)
        val pageItems = currentFilteredGames.subList(startIndex, endIndex)
        
        adapter.updateData(pageItems)

        // Update UI
        binding.paginationInfo.text = "Page ${currentPage + 1}/$totalPages"
        
        // Update Buttons state
        binding.paginationPrev.alpha = if (currentPage > 0) 1.0f else 0.5f
        binding.paginationPrev.isEnabled = currentPage > 0
        
        binding.paginationNext.alpha = if (currentPage < totalPages - 1) 1.0f else 0.5f
        binding.paginationNext.isEnabled = currentPage < totalPages - 1
        
        // Scroll to top
        binding.recyclerView.scrollToPosition(0)
    }

    // Launcher for Details Activity to handle Favorite refresh on return
    private val detailsLauncher = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            // Favorites changed! Reload data
            loadPlaylists()
        }
    }

    private fun openGameDetails(game: GameItem) {
        // Asynchronous Loading to prevent UI freeze
        activityScope.launch {
            binding.loadingProgress.visibility = View.VISIBLE
            
            // Resolve Core (System Logic)
            var resolvedCorePath = game.corePath
            val systemName = if (game.system.isNotEmpty()) game.system else game.playlistName
            
            if (resolvedCorePath == "DETECTED" || resolvedCorePath.isEmpty() || resolvedCorePath.contains("DETECT")) {
                 val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                 val defaultCorePath = prefs.getString("DEFAULT_CORE_$systemName", null)
                 if (defaultCorePath != null && java.io.File(defaultCorePath).exists()) {
                     resolvedCorePath = java.io.File(defaultCorePath).nameWithoutExtension
                 }
            }
            
            // --- METADATA FETCHING (Lazy Load) ---
            var developer = ""
            var publisher = ""
            var genre = ""
            var released = ""
            var players = ""
            var description = game.description

            withContext(Dispatchers.IO) {
                // Ensure RDB is loaded for this specific system
                RDBManager.loadSystem(this@PhoenixGameListActivity, systemName)
                
                // Check if CRC is valid. If not, calculate it on the fly.
                var finalCrc = game.crc32
                if (finalCrc.isEmpty() || finalCrc == "DETECT" || finalCrc == "00000000" || finalCrc == "0") {
                    try {
                        val file = File(game.path)
                        if (file.exists() && file.length() < 200 * 1024 * 1024) { // Increased limit for larger zips
                            val extension = file.extension.lowercase()
                            
                            if (extension == "zip" || extension == "7z") {
                                // ZIP/Archived handling
                                try {
                                    java.util.zip.ZipFile(file).use { zip ->
                                        val entries = zip.entries()
                                        while (entries.hasMoreElements()) {
                                            val entry = entries.nextElement()
                                            if (!entry.isDirectory) {
                                                // Use the first valid file's CRC
                                                // RetroArch usually matches the actual ROM file inside
                                                val entryCrc = entry.crc
                                                if (entryCrc != -1L) {
                                                    finalCrc = "%08X".format(entryCrc)
                                                    break
                                                }
                                            }
                                        }
                                    }
                                } catch (e: Exception) {
                                     // Fallback or bad zip
                                }
                            }
                            
                            // If still empty (not a zip or zip failed), calculate file CRC
                            if (finalCrc.isEmpty() || finalCrc == "DETECT" || finalCrc == "00000000" || finalCrc == "0") {
                                val buffer = ByteArray(8192)
                                val crc32 = java.util.zip.CRC32()
                                val bis = java.io.BufferedInputStream(java.io.FileInputStream(file))
                                var bytesRead: Int
                                while (bis.read(buffer).also { bytesRead = it } != -1) {
                                    crc32.update(buffer, 0, bytesRead)
                                }
                                bis.close()
                                finalCrc = "%08X".format(crc32.value)
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                
                val metadata = RDBManager.getMetadata(this@PhoenixGameListActivity, systemName, game.title, finalCrc)
                
                if (metadata != null) {
                    developer = metadata["developer"]?.toString() ?: ""
                    publisher = metadata["publisher"]?.toString() ?: ""
                    genre = metadata["genre"]?.toString() ?: ""
                    players = metadata["users"]?.toString() ?: ""
                    
                    val year = metadata["releaseyear"]?.toString() ?: ""
                    val month = metadata["releasemonth"]?.toString() ?: ""
                    released = if (year.isNotEmpty() && month.isNotEmpty()) "$year-$month" else year
                    
                    val desc = metadata["description"]?.toString()
                    if (desc != null && desc.isNotEmpty()) {
                        description = desc
                    }
                }
            }
            
            binding.loadingProgress.visibility = View.GONE

            val intent = Intent(this@PhoenixGameListActivity, PhoenixGameDetailsActivity::class.java).apply {
                putExtra("EXTRA_TITLE", game.title)
                putExtra("EXTRA_DESC", description) // Updated description
                putExtra("EXTRA_PATH", game.path)
                putExtra("EXTRA_CORE_PATH", game.corePath)
                putExtra("EXTRA_CORE", resolvedCorePath)
                putExtra("EXTRA_IMAGE_PATH", game.imagePath)
                putExtra("EXTRA_SCREENSHOT_PATH", game.screenshotPath)
                putExtra("EXTRA_THUMBNAIL_CANDIDATES", ArrayList(game.thumbnailCandidates))
                putExtra("EXTRA_SCREENSHOT_CANDIDATES", ArrayList(game.screenshotCandidates))
                putExtra("EXTRA_SYSTEM", game.system)
                putExtra("EXTRA_PLAYLIST_NAME", game.playlistName)
                // Metadata
                putExtra("EXTRA_DEVELOPER", developer)
                putExtra("EXTRA_PUBLISHER", publisher)
                putExtra("EXTRA_GENRE", genre)
                putExtra("EXTRA_RELEASED", released)
                putExtra("EXTRA_PLAYERS", players)
            }
            detailsLauncher.launch(intent)
        }
    }

    private fun showOverlaySelector() {
        val flatOverlays = OverlayManager.listFlatOverlays(this)
        
        // Build Display List
        // Index 0 is always "Default (Neo-Retropad)"
        val displayItems = mutableListOf<String>()
        displayItems.add("Default (Neo-Retropad)")
        
        flatOverlays.forEach { displayItems.add(it.name) }
        
        val items = displayItems.toTypedArray()

        android.app.AlertDialog.Builder(this)
            .setTitle("Select Overlay")
            .setItems(items) { _, which ->
                val selectedFile: File = if (which == 0) {
                    // Default
                    OverlayManager.getDefaultOverlayPath(this)
                } else {
                    // Flat Overlay (offset by 1)
                    flatOverlays[which - 1]
                }
                
                applyOverlay(selectedFile)
            }
            .setNeutralButton("Browse...") { _, _ ->
                // Open File Picker at 'overlays/gamepads'
                val rootDir = OverlayManager.getOverlaysRootDir(this)
                FilePickerDialog(this, rootDir.absolutePath, ".cfg") { pickedFile ->
                    applyOverlay(pickedFile)
                }.showDialog()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
    
    private fun applyOverlay(file: File) {
        if (OverlayManager.setOverlay(this, file)) {
            Toast.makeText(this, "Overlay Applied: ${file.name}", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Failed to apply overlay", Toast.LENGTH_SHORT).show()
        }
    }
    private fun launchGame(game: GameItem) {
        val romPath = game.path
        val corePath = game.corePath
        
        // System Name resolution (might be empty in GameItem depending on context, using playlistName as fallback)
        val systemName = if (game.system.isNotEmpty()) game.system else game.playlistName

        // Check if we need to resolve the core
        if (corePath == "DETECTED" || corePath.isEmpty() || corePath.contains("DETECT")) {
            // Priority 1: Check if we have a default core saved for this system
            val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            val defaultCorePath = prefs.getString("DEFAULT_CORE_$systemName", null)

            if (defaultCorePath != null && java.io.File(defaultCorePath).exists()) {
                val coreFileName = java.io.File(defaultCorePath).name
                Toast.makeText(this, "Launching with: $coreFileName", Toast.LENGTH_SHORT).show()
                proceedLaunch(romPath, defaultCorePath, systemName)
            } else {
                // Priority 2: Ask user (Force Selector)
                // Reuse details activity logic or simple toast for now if selector not implemented here
                // For list view, let's just show a Toast if no default core is set, redirecting to details
                Toast.makeText(this, "No default core set. Please open details to configure.", Toast.LENGTH_LONG).show()
                openGameDetails(game)
            }
        } else {
            // Core is explicitly defined in playlist
            proceedLaunch(romPath, corePath, systemName)
        }
    }

    private fun proceedLaunch(romPath: String, finalCorePath: String, systemName: String) {
        if (romPath.isEmpty() || finalCorePath.isEmpty()) {
            Toast.makeText(this, "Error: Missing game or core path", Toast.LENGTH_SHORT).show()
            return
        }
        
        // Verify Core Exists
        if (!java.io.File(finalCorePath).exists()) {
             val coresDir = java.io.File(applicationInfo.dataDir, "cores")
             val tryPath = java.io.File(coresDir, "${finalCorePath}_libretro_android.so")
             
             if (tryPath.exists()) {
                 proceedLaunch(romPath, tryPath.absolutePath, systemName)
                 return
             }
             
             Toast.makeText(this, "Error: Core file not found: $finalCorePath", Toast.LENGTH_LONG).show()
             return
        }

        try {
            // RESTORED DEFAULT ARCHITECTURE
            
            // PHOENIX: Continue/New Game Dialog + Auto-Slot Strategy
            // 1. Get Core Display Name (e.g. "Snes9x")
            val coreFileName = java.io.File(finalCorePath).name
            val coreDisplayName = com.retroplayarch.browser.retroplay.save.CoreInfoHelper.getCoreDisplayName(this, coreFileName)
            
            // 2. Get Content Directory Name (e.g. "Super Nintendo")
            val romFile = java.io.File(romPath)
            val contentDirName = romFile.parentFile?.name ?: "Unknown"
            
            // 3. Extract ROM base name
            var romBaseName = romFile.nameWithoutExtension
            if (romBaseName.contains("#")) {
                romBaseName = romBaseName.substringAfter("#")
                if (romBaseName.contains(".")) {
                    romBaseName = romBaseName.substringBeforeLast(".")
                }
            }

            // 4. Inject Kiosk to Override
            if (coreDisplayName != null) {
                ConfigFileHelper.applyKioskToOverride(this, coreDisplayName, contentDirName)
                
                // 5. Check for Auto-Save
                val autoSavePath = ConfigFileHelper.getAutoSavePath(this, romPath, coreDisplayName)
                
                if (autoSavePath != null) {
                    // Auto-save exists - show dialog
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Sauvegarde Disponible")
                        .setMessage("Une sauvegarde automatique existe. Voulez-vous continuer?")
                        .setPositiveButton("Continuer") { _, _ ->
                            // Enable auto-load and launch
                            ConfigFileHelper.setGameAutoLoad(this, coreDisplayName, romBaseName, true)
                            performGameLaunch(romPath, finalCorePath)
                        }
                        .setNegativeButton("Nouvelle Partie") { _, _ ->
                            // Disable auto-load and launch
                            ConfigFileHelper.setGameAutoLoad(this, coreDisplayName, romBaseName, false)
                            performGameLaunch(romPath, finalCorePath)
                        }
                        .setCancelable(false)
                        .show()
                    return // Exit - dialog handles launch
                } else {
                    // No auto-save - proceed with clean launch
                    ConfigFileHelper.setGameAutoLoad(this, coreDisplayName, romBaseName, false)
                }
            }
            
            // 6. Direct Launch (no dialog needed)
            performGameLaunch(romPath, finalCorePath)
            
        } catch (e: Exception) {
            Toast.makeText(this, "Launch Failed: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }
    
    /**
     * Helper method to perform the actual launch (called by launchGame and dialog)
     */
    private fun performGameLaunch(romPath: String, corePath: String) {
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

    private fun showCoreMenu(view: View) {
        if (currentPlaylist.isEmpty()) {
            Toast.makeText(this, "Select a playlist first", Toast.LENGTH_SHORT).show()
            return
        }

        // Get Current Default Core from LPL
        val currentDefault = PlaylistManager.getPlaylistDefaultCore(this, currentPlaylist)
        val hasDefault = currentDefault != null && currentDefault.first != "DETECT" && currentDefault.first.isNotEmpty()
        
        val currentCoreName = if (hasDefault) {
             currentDefault!!.second.ifEmpty { java.io.File(currentDefault!!.first).nameWithoutExtension }
        } else {
             "Auto-Detect"
        }

        val wrapper = android.view.ContextThemeWrapper(this, com.retroplayarch.R.style.Theme_KITT)
        val popup = android.widget.PopupMenu(wrapper, view)
        
        // Header
        popup.menu.add(0, 999, 0, "Current: $currentCoreName").apply { isEnabled = false }
        
        popup.menu.add(0, 1, 1, "Select Default Core...")
        popup.menu.add(0, 2, 2, "Download Cores...")
        
        if (hasDefault) {
            popup.menu.add(0, 3, 3, "Reset to Auto-Detect")
        }

        popup.setOnMenuItemClickListener { item ->
             when (item.itemId) {
                 1 -> showCoreSelectorForPlaylist()
                 2 -> startActivity(Intent(this, CoreManagerActivity::class.java).putExtra("EXTRA_SYSTEM_NAME", currentPlaylist))
                 3 -> resetPlaylistCore()
             }
             true
        }
        popup.show()
    }

    private fun resetPlaylistCore() {
        if (PlaylistManager.setPlaylistDefaultCore(this, currentPlaylist, "DETECT", "DETECT")) {
            Toast.makeText(this, "Reset to Auto-Detect", Toast.LENGTH_SHORT).show()
            loadPlaylists() // Reload to reflect changes
        } else {
             Toast.makeText(this, "Failed to update playlist", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showCoreSelectorForPlaylist() {
        val systemName = currentPlaylist
        if (systemName.isEmpty()) return

        val progress = android.app.ProgressDialog.show(this, "Scanning Cores", "Please wait...", true)
        
        // Use activityScope
        activityScope.launch {
            val allCores = withContext(Dispatchers.IO) {
                com.retroplayarch.browser.retroplay.CoreDownloader.getLocalDetailedCores(this@PhoenixGameListActivity)
            }
            
            // Filter logic: Standard + Fallback (CoreMapping)
            var candidates = allCores.filter { core -> 
                core.systems.any { it.contains(systemName, ignoreCase = true) }
            }
            
            // Implementing Robust Fallback (Plan Step 1091)
            if (candidates.isEmpty()) {
                val suggestedIds = CoreMapping.getCoresForConsole(systemName)
                candidates = allCores.filter { core ->
                     suggestedIds.contains(core.id) || suggestedIds.contains(core.id.replace("_libretro", ""))
                }
            }
            // Distinct
            val installedAndCompatible = candidates.distinctBy { it.id }
            
            val coresDir = java.io.File(applicationInfo.dataDir, "cores")
            
            progress.dismiss()
            
            if (installedAndCompatible.isEmpty()) {
                 android.app.AlertDialog.Builder(this@PhoenixGameListActivity)
                    .setTitle("No Cores Found")
                    .setMessage("No installed cores found for $systemName.\n\nOpen Core Manager?")
                    .setPositiveButton("Download") { _, _ -> 
                        val intent = Intent(this@PhoenixGameListActivity, CoreManagerActivity::class.java)
                        intent.putExtra("EXTRA_SYSTEM_NAME", systemName)
                        startActivity(intent)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
                // PHOENIX: Enhanced Selector with Search and Persistence
                val dialogView = layoutInflater.inflate(R.layout.layout_core_selector_with_options, null)
                val searchView = dialogView.findViewById<androidx.appcompat.widget.SearchView>(R.id.core_search)
                val recyclerView = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.core_list_recycler)
                val cbSystemDefault = dialogView.findViewById<android.widget.CheckBox>(R.id.checkbox_set_default_system)
                val cbGameOnly = dialogView.findViewById<android.widget.CheckBox>(R.id.checkbox_save_for_game)

                // In Playlist view, cbGameOnly is hidden as we are setting playlist default
                cbGameOnly.visibility = android.view.View.GONE
                cbSystemDefault.text = "Enregistrer comme défaut pour cette playlist"
                cbSystemDefault.isChecked = true

                val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(this@PhoenixGameListActivity)
                    .setView(dialogView)
                    .setNegativeButton("Annuler", null)
                    .create()

                val adapter = SimpleCoreSelectorAdapter(installedAndCompatible) { selectedCore ->
                    val absolutePath = java.io.File(coresDir, "${selectedCore.id}_libretro_android.so").absolutePath
                    val coreName = selectedCore.displayName

                    if (cbSystemDefault.isChecked) {
                        if (PlaylistManager.setPlaylistDefaultCore(this@PhoenixGameListActivity, systemName, absolutePath, coreName)) {
                            Toast.makeText(this@PhoenixGameListActivity, "Playlist default updated", Toast.LENGTH_SHORT).show()
                            loadPlaylists()
                        }
                    }
                    
                    // Also update app prefs for consistency
                    val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
                    prefs.edit().putString("DEFAULT_CORE_$systemName", absolutePath).apply()

                    dialog.dismiss()
                }

                recyclerView.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this@PhoenixGameListActivity)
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
}
