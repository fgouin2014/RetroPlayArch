package com.retroplayarch.browser.retroplay

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.net.Uri
import android.widget.Toast
import java.io.File
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import com.retroplayarch.browser.retroplay.util.LanguageManager
import com.retroplayarch.browser.retroplay.util.LocaleHelper
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retroplayarch.browser.mainmenu.MainMenuActivity
import com.retroplayarch.browser.retroplay.ui.theme.RetroPlayTheme
import com.retroplayarch.browser.retroplay.ui.common.SystemItem
import com.retroplayarch.browser.retroplay.ui.screen.DashboardScreen
import com.retroplayarch.browser.retroplay.ui.screen.DashboardViewModel
import com.retroplayarch.browser.retroplay.ui.screen.GameDetailsScreen
import com.retroplayarch.browser.retroplay.ui.screen.GameDetailsViewModel
import com.retroplayarch.browser.retroplay.ui.screen.LibraryScreen
import com.retroplayarch.browser.retroplay.ui.screen.LibraryViewModel
import com.retroplayarch.browser.retroplay.ui.screen.SettingsScreen
import com.retroplayarch.browser.retroplay.ui.screen.SettingsViewModel
import com.retroplayarch.browser.retroplay.ui.screen.CoreManagerScreen
import com.retroplayarch.browser.retroplay.ui.screen.CoreManagerViewModel
import com.retroplayarch.browser.retroplay.ui.screen.OnlineUpdaterScreen
import com.retroplayarch.browser.retroplay.ui.screen.OnlineUpdaterViewModel
import com.retroplayarch.browser.retroplay.ui.screen.DbExplorerScreen
import com.retroplayarch.browser.filemanager.FileManagerScreen
import com.retroplayarch.browser.filemanager.FileManagerViewModel

/**
 * MainActivity - The new entry point for RetroPlayArch (Phoenix UI).
 */
class MainActivity : ComponentActivity() {

    private val viewModel: DashboardViewModel by viewModels()
    private var isPermissionRequestUserInitiated: Boolean = false
    private var isGameLaunched: Boolean = false

    override fun attachBaseContext(newBase: Context) {
        val languageManager = LanguageManager(newBase)
        val targetLocale = languageManager.getLocaleCode()

        // PHOENIX: Check current configuration locale before wrapping.
        // If it matches, we AVOID the redundant wrap which triggers SplitCompat's (Play Core) relaunch loop.
        val config = newBase.resources.configuration
        val currentLocale = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            if (!config.locales.isEmpty) config.locales[0].language else ""
        } else {
            @Suppress("DEPRECATION")
            config.locale?.language ?: ""
        }

        if (currentLocale == targetLocale || targetLocale == "default") {
            android.util.Log.d("PhoenixUI", "attachBaseContext: Locale already matches target '$targetLocale'. Skipping wrap.")
            super.attachBaseContext(newBase)
        } else {
            android.util.Log.i("PhoenixUI", "attachBaseContext: Wrapping for locale '$targetLocale' (was '$currentLocale')")
            val context = LocaleHelper.wrap(newBase, targetLocale)
            super.attachBaseContext(context)
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.all { it.value }
        
        // Android 11+ Safety: If MANAGE_EXTERNAL_STORAGE is granted, we have full access
        // regardless of what the runtime permission result says.
        val hasManagerAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else false

        android.util.Log.d("PhoenixUI", "Permissions result: allGranted=$allGranted, hasManagerAccess=$hasManagerAccess")
        
        if (allGranted || hasManagerAccess) {
            viewModel.refresh()
        } else {
            // Check if at least some were granted (e.g. Media but not Notifications)
            val storageGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissions[Manifest.permission.READ_MEDIA_IMAGES] == true || 
                permissions[Manifest.permission.READ_MEDIA_VIDEO] == true
            } else {
                permissions[Manifest.permission.READ_EXTERNAL_STORAGE] == true
            }
            
            if (storageGranted) {
                viewModel.refresh()
            } else if (isPermissionRequestUserInitiated) {
                // Only show Toast if the user explicitly clicked the button
                Toast.makeText(this, "Permissions required to load games and thumbnails", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val startTime = System.currentTimeMillis()
        android.util.Log.i("PHOENIX_BENCH", "[START] MainActivity onCreate")
        super.onCreate(savedInstanceState)
        android.util.Log.d("PhoenixUI", "MainActivity onCreate")
        
        val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)

        // Ensure RetroArch config has the correct paths for this package
        // PHOENIX: Guarded by VersionCode to prevent infinite relaunch loop (ActivityThread onCoreSettingsChange)
        val currentVersion = try { packageManager.getPackageInfo(packageName, 0).versionCode } catch (e: Exception) { 0 }
        val lastSyncVersion = prefs.getInt("last_asset_sync_version", -1)
        
        if (currentVersion != lastSyncVersion) {
            // PHOENIX V4.7: Delayed Maintenance (Wait 25s for total system stability)
            lifecycleScope.launch(Dispatchers.IO) {
                kotlinx.coroutines.delay(25000)
                android.util.Log.i("PhoenixUI", "Maintenance started (Delayed 25s)")
                com.retroplayarch.browser.preferences.util.UserPreferences.updateConfigFile(this@MainActivity)
                com.retroplayarch.browser.retroplay.util.AssetHelper.syncLogoAssets(this@MainActivity)
                com.retroplayarch.browser.retroplay.util.AssetHelper.syncKioskConfig(this@MainActivity)
                com.retroplayarch.browser.retroplay.util.AssetHelper.syncOverlayAssets(this@MainActivity)
                
                prefs.edit().putInt("last_asset_sync_version", currentVersion).apply()
            }
        } else {
            android.util.Log.d("PhoenixUI", "Startup optimization: Skipping asset sync (Version $currentVersion is up to date)")
        }

        // Start Phoenix Web Server (Conditional)
        val isWebServerEnabled = prefs.getBoolean("web_server_enabled", false)
        if (isWebServerEnabled) {
            val serverIntent = Intent(this, com.retroplayarch.browser.retroplay.service.WebServerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serverIntent)
            } else {
                startService(serverIntent)
            }
        }

        // PHOENIX: Background Cache Warmer (DELAYED 10s)
        lifecycleScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(10000)
            android.util.Log.d("PhoenixUI", "Warming up directory caches (Delayed 10s)")
            com.retroplayarch.browser.retroplay.save.CoreInfoHelper.getInfoDirectoryPath(this@MainActivity)
            GameDataManager.getThumbnailsDirectory(this@MainActivity)
        }
        
        // Initial check
        checkAndRequestPermissions()

        setContent {
            val themePreset = androidx.compose.runtime.remember { 
                androidx.compose.runtime.mutableStateOf(prefs.getString("selected_theme", "red") ?: "red") 
            }

            // Listener for theme changes (from Settings)
            androidx.compose.runtime.DisposableEffect(Unit) {
                val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
                    if (key == "selected_theme") {
                        themePreset.value = p.getString(key, "red") ?: "red"
                    }
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }

            RetroPlayTheme(themePreset = themePreset.value) {
                val navController = rememberNavController()
                
                // Track First Frame (Benchmark)
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    android.util.Log.i("PHOENIX_BENCH", "[READY] UI Rendered and Interactive in ${System.currentTimeMillis() - startTime}ms")
                }
                
                NavHost(
                    navController = navController,
                    startDestination = "dashboard",
                    enterTransition = { fadeIn(animationSpec = tween(300)) },
                    exitTransition = { fadeOut(animationSpec = tween(300)) },
                    popEnterTransition = { fadeIn(animationSpec = tween(300)) },
                    popExitTransition = { fadeOut(animationSpec = tween(300)) }
                ) {
                    composable("dashboard") {
                        DashboardScreen(
                            dashboardViewModel = viewModel,
                            onSettingsClick = {
                                navController.navigate("settings")
                            },
                            onManualSync = {
                                // PHOENIX: Trigger permission check with UI if needed
                                checkAndRequestPermissions(userInitiated = true)
                                viewModel.manualSync()
                            },
                            onSystemClick = { systemItem ->
                                if (systemItem.parentSystem != null) {
                                    // Virtual System (e.g. Capcom under FBNeo)
                                    navController.navigate("library/${systemItem.parentSystem}?manufacturer=${systemItem.filterValue}")
                                } else {
                                    // Regular System
                                    navController.navigate("library/${systemItem.name}")
                                }
                            },
                            onGameClick = { game ->
                                android.util.Log.d("PhoenixUI", "Dashboard Game clicked (Direct Launch): ${game.name}")
                                // Direct Launch as requested (Recents/Favorites)
                                // PHOENIX: Pass lastStatePath if available to support Resume
                                launchGame(game, game.lastStatePath)
                            },
                            onShowGameDetails = { game ->
                                android.util.Log.d("PhoenixUI", "Show Details Request: ${game.name}")
                                val encodedPath = android.net.Uri.encode(game.path)
                                navController.navigate("game_details/$encodedPath")
                            },
                            onGlobalSearch = { query ->
                                navController.navigate("library/Any?search=$query&global=true&search_open=true")
                            },
                            onGenreClick = { genre ->
                                navController.navigate("library/Any?global=true&genre=$genre")
                            },
                            onOrphanGamesClick = {
                                navController.navigate("library/Any?manufacturer=UNKNOWN_ORPHAN&global=true")
                            },
                            onInstallCoreClick = { system ->
                                navController.navigate("cores?system=$system")
                            }
                        )
                    }
                    
                    composable(
                        "library/{systemName}?search={search}&global={global}&search_open={search_open}&genre={genre}&manufacturer={manufacturer}",
                        arguments = listOf(
                            navArgument("systemName") { type = NavType.StringType },
                            navArgument("search") { 
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                            navArgument("global") {
                                type = NavType.BoolType
                                defaultValue = false
                            },
                            navArgument("search_open") {
                                type = NavType.BoolType
                                defaultValue = false
                            },
                            navArgument("genre") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                            navArgument("manufacturer") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { backStackEntry ->
                        val systemName = backStackEntry.arguments?.getString("systemName") ?: ""
                        val manufacturer = backStackEntry.arguments?.getString("manufacturer")
                        LibraryScreen(
                            systemName = systemName,
                            initialManufacturer = manufacturer,
                            onBackClick = { 
                                navController.popBackStack("dashboard", inclusive = false) 
                            },
                            onSystemSelected = { systemItem -> 
                                val route = if (systemItem.parentSystem != null) {
                                    "library/${systemItem.parentSystem}?manufacturer=${android.net.Uri.encode(systemItem.filterValue ?: "")}"
                                } else {
                                    "library/${systemItem.name}"
                                }
                                navController.navigate(route) {
                                    popUpTo("dashboard")
                                }
                            },
                            onSettingsClick = { navController.navigate("settings") },
                            onGameClick = { game ->
                                val encodedPath = android.net.Uri.encode(game.path)
                                navController.navigate("game_details/$encodedPath")
                            },
                            onCoresClick = { consoleName ->
                                navController.navigate("cores?system=$consoleName")
                            }
                        )
                    }
                    
                    composable(
                        "game_details/{gamePath}",
                        arguments = listOf(
                            navArgument("gamePath") { type = NavType.StringType }
                        )
                    ) { backStackEntry ->
                        val gamePath = backStackEntry.arguments?.getString("gamePath") ?: ""
                        val detailsViewModel: GameDetailsViewModel = viewModel()
                        
                        androidx.compose.runtime.LaunchedEffect(gamePath) {
                            detailsViewModel.loadGameByPath(this@MainActivity, gamePath)
                        }

                        val uiState by detailsViewModel.uiState.collectAsState()

                        if (uiState.game != null) {
                            val game = uiState.game!!
                            GameDetailsScreen(
                                game = game,
                                viewModel = detailsViewModel,
                                onBackClick = { 
                                    navController.popBackStack() 
                                },
                                onLaunchGame = { g, statePath ->
                                    // FORCE CORE: Pass the user-visible core from GameDetails logic
                                    launchGame(g, statePath, forceCore = g.corePath, detailsViewModel = detailsViewModel)
                                },
                                onInstallCoreClick = {
                                    navController.navigate("cores?system=${game.system}")
                                },
                                onManageCheatsClick = { g ->
                                    val sys = android.net.Uri.encode(g.system)
                                    val title = android.net.Uri.encode(g.name)
                                    val path = android.net.Uri.encode(g.path)
                                    navController.navigate("cheat_manager/$sys/$title?path=$path")
                                },
                                onSettingsClick = {
                                    navController.navigate("settings")
                                },
                                onConfigEditorClick = { path ->
                                    val encodedPath = java.net.URLEncoder.encode(path, "UTF-8").replace("+", "%20")
                                    navController.navigate("config_editor?path=$encodedPath")
                                }
                            )
                        } else if (uiState.isLoading) {
                            // Optionally show a mini loader here, but GameDetailsScreen might handle it
                            com.retroplayarch.browser.retroplay.ui.components.PhoenixLoadingScreen()
                        }
                    }

                    composable("settings") {
                        SettingsScreen(
                            onBackClick = { navController.popBackStack() },
                            onNavigateToCores = { navController.navigate("cores") },
                            onNavigateToFileManager = { navController.navigate("file_manager") },
                            onNavigateToUpdater = { navController.navigate("online_updater") },
                            onNavigateToDbExplorer = { navController.navigate("db_explorer") },
                            onNavigateToMaintenance = { navController.navigate("maintenance_center") },
                            onNavigate = { clazz ->
                                startActivity(Intent(this@MainActivity, clazz))
                            }
                        )
                    }

                    composable("maintenance_center") {
                        val settingsViewModel: SettingsViewModel = viewModel()
                        com.retroplayarch.browser.retroplay.ui.screen.MaintenanceCenterScreen(
                            viewModel = settingsViewModel,
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    composable(
                        "cores?system={system}",
                        arguments = listOf(navArgument("system") { 
                            type = NavType.StringType
                            nullable = true 
                        })
                    ) { backStackEntry ->
                        val system = backStackEntry.arguments?.getString("system")
                        val coreViewModel: CoreManagerViewModel = viewModel()
                        LaunchedEffect(system) {
                            coreViewModel.setSystemFilter(system)
                        }
                        CoreManagerScreen(
                            viewModel = coreViewModel,
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    composable("file_manager") {
                        FileManagerScreen(
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    composable("online_updater") {
                        OnlineUpdaterScreen(
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    composable("db_explorer") {
                    // Start the Inspector as a separate Activity
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        try {
                             val intent = android.content.Intent(this@MainActivity, com.retroplayarch.browser.debug.DatabaseInspectorActivity::class.java)
                             intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                             startActivity(intent)
                             // Pop back immediately to avoid empty screen in backstack, 
                             // but keep dashboard active
                             navController.popBackStack() 
                        } catch (e: Exception) {
                            android.util.Log.e("MainActivity", "Failed to launch Inspector", e)
                        }
                    }
                }
      composable(
                        "cheat_manager/{system}/{game}?path={path}",
                        arguments = listOf(
                            navArgument("system") { type = NavType.StringType },
                            navArgument("game") { type = NavType.StringType },
                            navArgument("path") { type = NavType.StringType }
                        )
                    ) { backStackEntry ->
                        val system = backStackEntry.arguments?.getString("system") ?: ""
                        val game = backStackEntry.arguments?.getString("game") ?: ""
                        val path = backStackEntry.arguments?.getString("path") ?: ""
                        
                        // Manual scope/init since we don't use Hilt
                        val cheatViewModel: com.retroplayarch.browser.retroplay.ui.screen.CheatViewModel = viewModel()
                        
                        LaunchedEffect(system, game, path) {
                            cheatViewModel.initialize(this@MainActivity, system, game, path)
                        }
                        
                        com.retroplayarch.browser.retroplay.ui.screen.CheatManagerScreen(
                            viewModel = cheatViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        "config_editor?path={path}",
                        arguments = listOf(
                            navArgument("path") { 
                                type = NavType.StringType
                                nullable = true
                            }
                        )
                    ) { backStackEntry ->
                        val configPath = backStackEntry.arguments?.getString("path") ?: ""
                        
                        com.retroplayarch.browser.retroplay.ui.screen.ConfigEditorScreen(
                            filePath = configPath,
                            onBackClick = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    private fun launchGame(
        game: com.retroplayarch.browser.retroplay.GameItem, 
        statePath: String? = null, 
        forceCore: String? = null,
        detailsViewModel: com.retroplayarch.browser.retroplay.ui.screen.GameDetailsViewModel? = null
    ) {
        lifecycleScope.launch {
            android.util.Log.d("PhoenixUI", "Launching game: ${game.name}")
            
            // PHOENIX V4.2: Resource Arbitration.
            // STOP all background scans and clear memory before launching the emulator.
            viewModel.prepareForGameLaunch()
            
            // PHOENIX: Also wait for any pending writes in GameDetails (e.g. core change)
            detailsViewModel?.prepareForGameLaunch()
            
            android.util.Log.d("PhoenixUI", "  ROM Path: ${game.path}")
            
            // TRACK PLAY HISTORY: Update Phoenix DB before firing the intent
            try {
                isGameLaunched = true
                val repository = com.retroplayarch.browser.retroplay.repository.GameRepository(this@MainActivity)
                repository.trackGameLaunch(game.path)
                com.retroplayarch.browser.retroplay.GameDataManager.invalidatePlaylistCache("content_history")
                android.util.Log.i("PhoenixUI", "  Play history tracked and cache invalidated for: ${game.path}")
            } catch (e: Exception) {
                android.util.Log.e("PhoenixUI", "Failed to track game launch", e)
            }

            // RESOLVE CORE:
            // 1. Force Core: Explicit selection from Game Details (Highest Priority)
            // 2. System Default: User Preference for this system (Medium Priority)
            // 3. Game Item Core: Database (Lowest Priority / Auto-Detected)
            
            val finalCorePath = if (forceCore != null && forceCore.isNotEmpty()) {
                android.util.Log.i("PhoenixUI", "  Using Forced Core (User Selection): $forceCore")
                forceCore
            } else {
                val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
                // PHOENIX: Use technical playlistName instead of generic system to avoid Nintendo mix/collisions
                val systemKey = game.playlistName.ifEmpty { game.system }
                val defaultCorePath = prefs.getString("DEFAULT_CORE_$systemKey", null)
                
                // Should we respect isUserModified here too?
                val isModified = game.isUserModified
                
                if (defaultCorePath != null && File(defaultCorePath).exists() && !isModified) {
                    android.util.Log.i("PhoenixUI", "  Using Preferred Core (Playlist): $defaultCorePath")
                    defaultCorePath
                } else if (game.corePath.isNotEmpty()) {
                    android.util.Log.d("PhoenixUI", "  Using Item Core (Database): ${game.corePath}")
                    game.corePath
                } else {
                    // PHOENIX: Smart System Fallback for newly scanned/discovered games
                    val recommendedId = com.retroplayarch.browser.retroplay.CoreMapping.getRecommendedCore(game.system)
                    
                    // ARCHITECTURE FIX: Immediately resolve ID to absolute path
                    var resolved = if (recommendedId != null) com.retroplayarch.browser.retroplay.CoreDownloader.findCorePath(this@MainActivity, recommendedId) else null
                    
                    // ARCADE SEARCH & RESCUE: If recommended Arcade core is missing, try alternatives
                    if (resolved == null && (game.system == "MAME" || game.system == "Arcade" || game.playlistName.contains("Arcade", ignoreCase = true))) {
                        val arcadeFallbacks = listOf("fbneo", "mame2003_plus", "mame2003", "mame2010", "mame")
                        for (fallbackId in arcadeFallbacks) {
                            if (fallbackId == recommendedId) continue
                            val fallbackPath = com.retroplayarch.browser.retroplay.CoreDownloader.findCorePath(this@MainActivity, fallbackId)
                            if (fallbackPath != null) {
                                android.util.Log.i("PhoenixUI", "  Recommended Arcade core '$recommendedId' missing. Found fallback: $fallbackId")
                                resolved = fallbackPath
                                break
                            }
                        }
                    }

                    if (resolved != null) {
                        android.util.Log.i("PhoenixUI", "  Using Smart Fallback (Resolved): $resolved")
                        resolved
                    } else if (recommendedId != null) {
                        android.util.Log.w("PhoenixUI", "  Recommended core '$recommendedId' not found on disk. Sending raw ID as last resort.")
                        recommendedId
                    } else {
                        android.util.Log.w("PhoenixUI", "  No Core assigned and no Recommendation found for system: ${game.system}")
                        ""
                    }
                }

            }
            
            // RESOLVE CORE NAME (Display/Overlay identity)
            val finalCoreName = if (finalCorePath.contains("/") || finalCorePath.contains("\\")) {
                com.retroplayarch.browser.retroplay.ConfigFileHelper.getCoreId(this@MainActivity, finalCorePath)
            } else if (finalCorePath.isNotEmpty()) {
                finalCorePath // It's an ID
            } else {
                game.coreName
            }
            
            android.util.Log.d("PhoenixUI", "  State Path: $statePath")
            
            try {
                com.retroplayarch.browser.retroplay.RetroArchLauncher.launch(
                    context = this@MainActivity,
                    romPath = game.path,
                    corePath = finalCorePath,
                    coreName = finalCoreName,
                    statePath = statePath
                )
                // PHOENIX: Add dynamic shortcut to stop emulation
                com.retroplayarch.browser.retroplay.util.ShortcutHelper.addStopShortcut(this@MainActivity)
            } catch (e: Exception) {
                android.util.Log.e("PhoenixUI", "Launch failed with exception", e)
                Toast.makeText(this@MainActivity, "Launch Failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private var hasAttemptedInitialLoad = false

    override fun onResume() {
        super.onResume()
        android.util.Log.d("PhoenixUI", "MainActivity onResume")
        
        // PHOENIX: Quick Sync if returning from a game launch
        if (isGameLaunched) {
            isGameLaunched = false
            android.util.Log.i("PhoenixUI", "  Returning from game. Triggering Quick Sync.")
            lifecycleScope.launch {
                com.retroplayarch.browser.retroplay.GameDataManager.quickSyncHistory(this@MainActivity)
                // Force a ViewModel refresh to catch potential OOM recovery or DB changes
                viewModel.refresh()
            }
        }

        // Ensure the Stop shortcut is removed when back in Main UI
        com.retroplayarch.browser.retroplay.util.ShortcutHelper.removeStopShortcut(this)
        
        // PHOENIX: Smart Refresh logic
        // Only trigger initial load once if empty. 
        // Subsequent refreshes should be user-initiated or triggered by specific events.
        val state = viewModel.uiState.value
        if (!state.isLoading && state.systems.isEmpty() && !hasAttemptedInitialLoad) {
            android.util.Log.d("PhoenixUI", "MainActivity: Systems empty, triggering initial load")
            hasAttemptedInitialLoad = true
            checkAndRequestPermissions(silent = true)
        }
    }

    override fun onRestart() {
        super.onRestart()
        android.util.Log.d("PhoenixUI", "MainActivity onRestart")
    }

    private fun checkAndRequestPermissions(silent: Boolean = false, userInitiated: Boolean = false) {
        this.isPermissionRequestUserInitiated = userInitiated
        
        // Special check for Android 11+ (API 30+) - Complete Storage Access
        val hasAllFiles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!hasAllFiles) {
                if (silent && !userInitiated) return // Don't annoy in onResume if already denied

                android.util.Log.d("PhoenixUI", "Requesting MANAGE_EXTERNAL_STORAGE")
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    intent.data = Uri.parse("package:$packageName")
                    startActivity(intent)
                    Toast.makeText(this, "Veuillez autoriser l'accès à tous les fichiers pour charger votre bibliothèque", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    startActivity(intent)
                }
                return 
            }
        }

        val permissions = mutableListOf<String>()
        
        if (!hasAllFiles) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
                    permissions.add(Manifest.permission.READ_MEDIA_IMAGES)
                }
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED) {
                    permissions.add(Manifest.permission.READ_MEDIA_VIDEO)
                }
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    permissions.add(Manifest.permission.READ_MEDIA_AUDIO)
                }
            } else {
                // Only add these if we don't have MANAGE_EXTERNAL_STORAGE or if on older Android
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                    permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                    permissions.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }
        }
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Optional: POST_NOTIFICATIONS for background enrichment updates
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (permissions.isNotEmpty()) {
            val onlyOptionalMissing = permissions.all { it == Manifest.permission.POST_NOTIFICATIONS }
            
            if (silent && !userInitiated) {
                if (onlyOptionalMissing || hasAllFiles) {
                    android.util.Log.d("PhoenixUI", "Core permissions granted. Refreshing UI silently.")
                    viewModel.refresh()
                }
                return
            }
            android.util.Log.d("PhoenixUI", "Requesting permissions: $permissions")
            requestPermissionLauncher.launch(permissions.toTypedArray())
        } else {
            android.util.Log.d("PhoenixUI", "All permissions already granted. Refreshing UI.")
            viewModel.refresh()
        }
    }
}
