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
import kotlinx.coroutines.withContext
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
    private var currentRoute: String? = null
    private var gameDetailsViewModelReference: GameDetailsViewModel? = null
    private var navController: androidx.navigation.NavController? = null

    override fun attachBaseContext(newBase: Context) {
        val languageManager = LanguageManager(newBase)
        val context = LocaleHelper.wrap(newBase, languageManager.getLocaleCode())
        super.attachBaseContext(context)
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
        super.onCreate(savedInstanceState)
        android.util.Log.d("PhoenixUI", "MainActivity onCreate")
        
        // Ensure RetroArch config has the correct paths for this package
        // PHOENIX: Load in background to prevent frame skipping in Dashboard
        // PHOENIX: Smart Asset Sync Throttling
        val prefs = getSharedPreferences("RetroPlayPrefs", MODE_PRIVATE)
        lifecycleScope.launch(Dispatchers.IO) {
            // PHOENIX: Smart Asset Sync (Internal versioning in AssetHelper handles throttling)
            android.util.Log.d("PhoenixUI", "Validating Assets (Smart Sync)")
            com.retroplayarch.browser.preferences.util.UserPreferences.updateConfigFile(this@MainActivity)
            com.retroplayarch.browser.retroplay.util.AssetHelper.syncLogoAssets(this@MainActivity)
            com.retroplayarch.browser.retroplay.util.AssetHelper.syncKioskConfig(this@MainActivity)
            com.retroplayarch.browser.retroplay.util.AssetHelper.syncOverlayAssets(this@MainActivity)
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
        
        // Initial check
        checkAndRequestPermissions()

        setContent {
            val controller = rememberNavController()
            this.navController = controller
            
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
                
                // PHOENIX: Track current route for smart onResume/Refresh logic
                androidx.compose.runtime.DisposableEffect(controller) {
                    val listener = androidx.navigation.NavController.OnDestinationChangedListener { _, destination, _ ->
                        currentRoute = destination.route
                        android.util.Log.d("PhoenixUI", "Navigation -> $currentRoute")
                    }
                    controller.addOnDestinationChangedListener(listener)
                    onDispose { controller.removeOnDestinationChangedListener(listener) }
                }

                NavHost(
                    navController = controller,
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
                                controller.navigate("settings")
                            },
                            onManualSync = {
                                // PHOENIX: Trigger permission check with UI if needed
                                checkAndRequestPermissions(userInitiated = true)
                                viewModel.manualSync()
                            },
                            onSystemClick = { systemItem ->
                                if (systemItem.parentSystem != null) {
                                    val filter = android.net.Uri.encode(systemItem.filterValue ?: "")
                                    controller.navigate("library/${systemItem.parentSystem}?manufacturer=$filter")
                                } else {
                                    controller.navigate("library/${systemItem.name}")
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
                                controller.navigate("game_details/$encodedPath")
                            },
                            onGlobalSearch = { query ->
                                controller.navigate("library/Any?search=$query&global=true&search_open=true")
                            },
                            onGenreClick = { genre ->
                                controller.navigate("library/Any?global=true&genre=$genre")
                            },
                            onOrphanGamesClick = {
                                controller.navigate("library/Any?manufacturer=UNKNOWN_ORPHAN&global=true")
                            },
                            onInstallCoreClick = { system ->
                                controller.navigate("cores?system=$system")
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
                                controller.popBackStack("dashboard", inclusive = false) 
                            },
                            onSystemSelected = { systemItem -> 
                                val route = if (systemItem.parentSystem != null) {
                                    "library/${systemItem.parentSystem}?manufacturer=${android.net.Uri.encode(systemItem.filterValue ?: "")}"
                                } else {
                                    "library/${systemItem.name}"
                                }
                                controller.navigate(route) {
                                    popUpTo("dashboard")
                                }
                            },
                            onSettingsClick = { controller.navigate("settings") },
                            onGameClick = { game ->
                                val encodedPath = android.net.Uri.encode(game.path)
                                controller.navigate("game_details/$encodedPath")
                            },
                            onCoresClick = { consoleName ->
                                controller.navigate("cores?system=$consoleName")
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
                        
                        // PHOENIX: Store reference for selective onResume refresh
                        androidx.compose.runtime.DisposableEffect(detailsViewModel) {
                            gameDetailsViewModelReference = detailsViewModel
                            onDispose { gameDetailsViewModelReference = null }
                        }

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
                                    controller.popBackStack() 
                                },
                                onLaunchGame = { g, statePath ->
                                    // FORCE CORE: Pass the user-visible core from GameDetails logic
                                    launchGame(g, statePath, forceCore = g.corePath)
                                },
                                onInstallCoreClick = {
                                    controller.navigate("cores?system=${game.system}")
                                },
                                onManageCheatsClick = { g ->
                                    val sys = android.net.Uri.encode(g.system)
                                    val title = android.net.Uri.encode(g.name)
                                    val path = android.net.Uri.encode(g.path)
                                    controller.navigate("cheat_manager/$sys/$title?path=$path")
                                },
                                onSettingsClick = {
                                    controller.navigate("settings")
                                },
                                onConfigEditorClick = { path ->
                                    val encodedPath = java.net.URLEncoder.encode(path, "UTF-8").replace("+", "%20")
                                    controller.navigate("config_editor?path=$encodedPath")
                                }
                            )
                        } else if (uiState.isLoading) {
                            // Optionally show a mini loader here, but GameDetailsScreen might handle it
                            com.retroplayarch.browser.retroplay.ui.components.PhoenixLoadingScreen()
                        }
                    }

                    composable("settings") {
                        SettingsScreen(
                            onBackClick = { controller.popBackStack() },
                            onNavigateToCores = { controller.navigate("cores") },
                            onNavigateToFileManager = { controller.navigate("file_manager") },
                            onNavigateToUpdater = { controller.navigate("online_updater") },
                            onNavigateToDbExplorer = { controller.navigate("db_explorer") },
                            onNavigateToMaintenance = { controller.navigate("maintenance_center") },
                            onNavigate = { clazz ->
                                startActivity(Intent(this@MainActivity, clazz))
                            }
                        )
                    }

                    composable("maintenance_center") {
                        val settingsViewModel: SettingsViewModel = viewModel()
                        com.retroplayarch.browser.retroplay.ui.screen.MaintenanceCenterScreen(
                            viewModel = settingsViewModel,
                            onBackClick = { controller.popBackStack() }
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
                            onBackClick = { controller.popBackStack() }
                        )
                    }

                    composable("file_manager") {
                        FileManagerScreen(
                            onBackClick = { controller.popBackStack() }
                        )
                    }

                    composable("online_updater") {
                        OnlineUpdaterScreen(
                            onBackClick = { controller.popBackStack() }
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
                             controller.popBackStack() 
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
                            onNavigateBack = { controller.popBackStack() }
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
                            onBackClick = { controller.popBackStack() }
                        )
                    }
               }
            }
        }
    }

    private fun launchGame(game: com.retroplayarch.browser.retroplay.GameItem, statePath: String?, forceCore: String? = null) {
        // PHOENIX: Launch in background to prevent UI freeze during config generation
        lifecycleScope.launch {
            android.util.Log.d("PhoenixUI", "Launching game: ${game.name}")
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
                    if (recommendedId != null) {
                        android.util.Log.i("PhoenixUI", "  Using Smart Fallback (Recommended): $recommendedId")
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
        android.util.Log.d("PhoenixUI", "MainActivity onResume (Route: $currentRoute)")
        
        // PHOENIX V142: Emergency Route Discovery
        // If currentRoute is null (Activity relaunch), we poll the NavController directly.
        val effectiveRoute = currentRoute ?: navController?.currentBackStackEntry?.destination?.route
        
        // PHOENIX: Quick Sync if returning from a game launch
        if (isGameLaunched || effectiveRoute?.startsWith("game_details") == true) {
            val wasLaunched = isGameLaunched
            isGameLaunched = false
            android.util.Log.i("PhoenixUI", "  Returning from game. Targeted Sync (Route: $effectiveRoute).")
            lifecycleScope.launch(Dispatchers.IO) {
                com.retroplayarch.browser.retroplay.GameDataManager.quickSyncHistory(this@MainActivity)
                
                withContext(Dispatchers.Main) {
                    if (effectiveRoute?.startsWith("game_details") == true) {
                        android.util.Log.d("PhoenixUI", "  on Details Screen: Triggering light refresh.")
                        gameDetailsViewModelReference?.refreshLight(this@MainActivity)
                    } else if (wasLaunched) {
                        android.util.Log.d("PhoenixUI", "  on Dashboard: Triggering full refresh.")
                        viewModel.refresh()
                    }
                }
            }
        }

        // Ensure the Stop shortcut is removed when back in Main UI
        com.retroplayarch.browser.retroplay.util.ShortcutHelper.removeStopShortcut(this)
        
        // PHOENIX: Smart Refresh logic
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
                    android.util.Log.d("PhoenixUI", "Core permissions granted. Smart Refresh.")
                    if (currentRoute == "dashboard") {
                        viewModel.refresh()
                    }
                }
                return
            }
            android.util.Log.d("PhoenixUI", "Requesting permissions: $permissions")
            requestPermissionLauncher.launch(permissions.toTypedArray())
        } else {
            android.util.Log.d("PhoenixUI", "All permissions already granted. Smart Refresh.")
            if (currentRoute == "dashboard") {
                viewModel.refresh()
            }
        }
    }
}
