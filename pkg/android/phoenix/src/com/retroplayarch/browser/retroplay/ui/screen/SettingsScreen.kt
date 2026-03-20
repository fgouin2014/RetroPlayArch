package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import java.io.File
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retroplayarch.R
import com.retroplayarch.browser.retroplay.DirectoryPicker
import com.retroplayarch.browser.retroplay.PlaylistManager
import com.retroplayarch.browser.retroplay.ui.dialog.RomDiscoveryDialog
import com.retroplayarch.browser.retroplay.ui.dialog.ScanEnrichmentDialog
import com.retroplayarch.browser.retroplay.ui.dialog.ScreenScraperEnrichmentDialog
import com.retroplayarch.browser.retroplay.ui.dialog.ReconcileDialog
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Delete
import android.os.Environment
import android.widget.Toast
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = viewModel(),
    onBackClick: () -> Unit = {},
    onNavigateToCores: () -> Unit = {},
    onNavigateToFileManager: () -> Unit = {},
    onNavigateToUpdater: () -> Unit = {},
    onNavigateToDbExplorer: () -> Unit = {},
    onNavigate: (Class<*>) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showThemeDialog by remember { mutableStateOf(false) }
    var showFlushConfirm1 by remember { mutableStateOf(false) }
    var showFlushConfirm2 by remember { mutableStateOf(false) }
    var showClearDbConfirm by remember { mutableStateOf(false) }
    var showResetOptions by remember { mutableStateOf(false) }
    
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    
    // Directory Picker State
    var showDirectoryPicker by remember { mutableStateOf(false) }
    var pickerInitialPath by remember { mutableStateOf<String?>(null) }
    var onDirectorySelected by remember { mutableStateOf<((File) -> Unit)?>(null) }
    
    // LPL Decoupling Dialogs (Phase 43.3)
    var showRomDiscoveryDialog by remember { mutableStateOf(false) }
    var showMetadataEnrichmentDialog by remember { mutableStateOf(false) }
    var showScreenScraperEnrichmentDialog by remember { mutableStateOf(false) }
    var showReconcileDialog by remember { mutableStateOf(false) }
    
    var showConfigDump by remember { mutableStateOf<String?>(null) }

    // Navigation helper
    val navigateTo: (String) -> Unit = { className ->
        try {
            val clazz = Class.forName(className)
            onNavigate(clazz)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // React to background task completion
    LaunchedEffect(uiState.completionMessage) {
        uiState.completionMessage?.let { message ->
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
        }
    }

    Scaffold(
        snackbarHost = { 
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.padding(12.dp)
                )
            }
        },
        topBar = {
            TopAppBar(
                title = { Text("Paramètres Phoenix", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // --- GENERAL ---
            item { SettingsHeader("Général") }
            item {
                SettingsCard(
                    title = "Cœurs d'Émulation",
                    status = uiState.installedCoresLabel,
                    iconRes = R.drawable.ic_cpu_24,
                    onClick = onNavigateToCores
                )
            }

            // --- INTERFACE ---
            item { SettingsHeader("Interface") }
            item {
                SettingsCard(
                    title = "Thème de l'Interface",
                    status = uiState.currentThemeLabel,
                    iconRes = R.drawable.ic_palette_24,
                    onClick = { showThemeDialog = true }
                )
            }
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .clickable { viewModel.setKioskMode(!uiState.isKioskModeEnabled) }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_visibility_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mode Kiosk (Interface Restreinte)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (uiState.isKioskModeEnabled) "Activé (Menus RetroArch verrouillés)" 
                                else "Désactivé (Menus RetroArch complets)", 
                                style = MaterialTheme.typography.bodySmall, 
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.isKioskModeEnabled,
                            onCheckedChange = { viewModel.setKioskMode(it) }
                        )
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .clickable { viewModel.setShowFailures(!uiState.showFailuresEnabled) }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_visibility_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Afficher les échecs d'enrichissement", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (uiState.showFailuresEnabled) "Activé (Clones et ROMs inconnues visibles)" 
                                else "Désactivé (Nettoie votre bibliothèque)", 
                                style = MaterialTheme.typography.bodySmall, 
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.showFailuresEnabled,
                            onCheckedChange = { viewModel.setShowFailures(it) }
                        )
                    }
                }
            }

            // --- NETWORK & SERVICES ---
            item { SettingsHeader("Réseau & Services") }
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_cloud_download_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Serveur Web Phoenix", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (uiState.isWebServerEnabled) "Activé (http://localhost:8080)" 
                                else "Désactivé (Économies de batterie)", 
                                style = MaterialTheme.typography.bodySmall, 
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.isWebServerEnabled,
                            onCheckedChange = { viewModel.setWebServerEnabled(it) }
                        )
                    }
                }
            }

            // --- LIBRARY: NEW PHOENIX FLOW ---
            item { SettingsHeader("Bibliothèque (Scanner Phoenix)") }
            item {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Row 1: Discovery & Local Meta
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = { showRomDiscoveryDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(8.dp))
                                Text("Découvrir", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                        Surface(
                            onClick = { showMetadataEnrichmentDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Spacer(Modifier.height(8.dp))
                                Text("Enrichir", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                    
                    // Row 2: Online Scrape
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = { showScreenScraperEnrichmentDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(painterResource(id = R.drawable.ic_cloud_download_24), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(8.dp))
                                Text("Scrapper", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                        // Spacer for symmetry
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    // Row 3: Maintenance (Sync & Clean)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = { 
                                scope.launch { snackbarHostState.showSnackbar("Synchronisation lancée...") }
                                viewModel.forceSyncDatabase() 
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.2f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                                Spacer(Modifier.height(8.dp))
                                Text("Synchroniser", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                        Surface(
                            onClick = { 
                                scope.launch { snackbarHostState.showSnackbar("Audit d'intégrité lancé...") }
                                viewModel.removeOrphans() 
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.height(8.dp))
                                Text("Audit", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }

                    // Row 4: Recovery (Media Reconcile)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = { showReconcileDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp), 
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                Spacer(Modifier.width(12.dp))
                                Text("Réconcilier les Médias (Local)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                }
            }
            
            // --- LIBRARY: HERITAGE / PATHS ---
            item { SettingsHeader("Compatibilité & Chemins") }
            item {
                var showHeritageMenu by remember { mutableStateOf(false) }
                SettingsCard(
                    title = "Générateur de Playlists (.lpl)",
                    status = "Scan classique (Console, Arcade, Réparation)",
                    iconRes = R.drawable.ic_build_24,
                    onClick = { showHeritageMenu = true }
                )
                
                if (showHeritageMenu) {
                    AlertDialog(
                        onDismissRequest = { showHeritageMenu = false },
                        title = { Text("Playlists Rétro (Legacy)") },
                        text = {
                            Column {
                                ListItem(
                                    headlineContent = { Text("Scan Consoles") },
                                    supportingContent = { Text("SNES, Genesis, NES, etc.") },
                                    modifier = Modifier.clickable { 
                                        showHeritageMenu = false
                                        val defaultPath = "/storage/emulated/0/retroplayarch/roms"
                                        val prefs = context.getSharedPreferences("retroplay", android.content.Context.MODE_PRIVATE)
                                        val lastPath = prefs.getString("last_scan_path", defaultPath) ?: defaultPath
                                        pickerInitialPath = lastPath
                                        onDirectorySelected = { selectedFile ->
                                            prefs.edit().putString("last_scan_path", selectedFile.absolutePath).apply()
                                            viewModel.scanConsoles(selectedFile)
                                        }
                                        showDirectoryPicker = true
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Scan Arcades") },
                                    supportingContent = { Text("MAME, FBNeo, CPS") },
                                    modifier = Modifier.clickable { 
                                        showHeritageMenu = false
                                        val defaultPath = "/storage/emulated/0/retroplayarch/roms"
                                        val prefs = context.getSharedPreferences("retroplay", android.content.Context.MODE_PRIVATE)
                                        val lastPath = prefs.getString("last_scan_path", defaultPath) ?: defaultPath
                                        pickerInitialPath = lastPath
                                        onDirectorySelected = { selectedFile ->
                                            prefs.edit().putString("last_scan_path", selectedFile.absolutePath).apply()
                                            viewModel.scanArcades(selectedFile)
                                        }
                                        showDirectoryPicker = true
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Scan Complet") },
                                    supportingContent = { Text("Toute la bibliothèque") },
                                    modifier = Modifier.clickable { 
                                        showHeritageMenu = false
                                        val defaultPath = "/storage/emulated/0/retroplayarch/roms"
                                        val prefs = context.getSharedPreferences("retroplay", android.content.Context.MODE_PRIVATE)
                                        val lastPath = prefs.getString("last_scan_path", defaultPath) ?: defaultPath
                                        pickerInitialPath = lastPath
                                        onDirectorySelected = { selectedFile ->
                                            prefs.edit().putString("last_scan_path", selectedFile.absolutePath).apply()
                                            viewModel.startScan(selectedFile)
                                        }
                                        showDirectoryPicker = true
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Réparer les Chemins") },
                                    supportingContent = { Text("Vérifier entrées invalides") },
                                    modifier = Modifier.clickable { 
                                        showHeritageMenu = false
                                        pickerInitialPath = uiState.romsDir
                                        onDirectorySelected = { selectedFile ->
                                            viewModel.startRepair(selectedFile)
                                        }
                                        showDirectoryPicker = true
                                    }
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showHeritageMenu = false }) { Text("FERMER") }
                        }
                    )
                }
            }
            
            item {
                SettingsCard(
                    title = "Répertoire des Playlists",
                    status = uiState.playlistDir,
                    iconRes = R.drawable.ic_list_24,
                    onClick = {
                        pickerInitialPath = uiState.playlistDir
                        onDirectorySelected = { selectedFile ->
                            viewModel.updateConfigValue("playlist_directory", selectedFile.absolutePath)
                        }
                        showDirectoryPicker = true
                    }
                )
            }
            item {
                SettingsCard(
                    title = "Répertoire des Miniatures",
                    status = uiState.thumbnailsDir,
                    iconRes = R.drawable.ic_image_24,
                    onClick = {
                        pickerInitialPath = uiState.thumbnailsDir
                        onDirectorySelected = { selectedFile ->
                            viewModel.updateConfigValue("thumbnails_directory", selectedFile.absolutePath)
                        }
                        showDirectoryPicker = true
                    }
                )
            }
            item {
                SettingsCard(
                    title = "Répertoire des ROMs",
                    status = uiState.romsDir,
                    iconRes = R.drawable.ic_games_24,
                    onClick = {
                        pickerInitialPath = uiState.romsDir
                        onDirectorySelected = { selectedFile ->
                            viewModel.updateRomsDir(selectedFile.absolutePath)
                        }
                        showDirectoryPicker = true
                    }
                )
            }

            // --- SYSTEM & UPDATES ---
            item { SettingsHeader("Système & Mises à Jour") }
            item {
                SettingsCard(
                    title = "Mise à Jour en Ligne",
                    status = "Cœurs, Assets, Triche, Bases de données",
                    iconRes = R.drawable.ic_cloud_download_24,
                    onClick = onNavigateToUpdater
                )
            }
            item {
                SettingsCard(
                    title = "Paramètres Avancés",
                    status = "Menu RetroArch natif",
                    iconRes = R.drawable.ic_settings_24,
                    onClick = { navigateTo("com.retroplayarch.browser.mainmenu.MainMenuActivity") }
                )
            }
            item {
                SettingsCard(
                    title = "Gestionnaire de Fichiers",
                    status = "Explorer le stockage interne",
                    iconRes = R.drawable.ic_folder_open_24,
                    onClick = onNavigateToFileManager
                )
            }

            // --- TROUBLESHOOTING & MAINTENANCE ---
            item { SettingsHeader("Maintenance & Diagnostic") }
            item {
                SettingsCard(
                    title = "Explorateur de Données (SQLite)",
                    status = "Vue technique et filtres avancés (Room)",
                    iconRes = R.drawable.ic_storage_24,
                    onClick = onNavigateToDbExplorer
                )
            }
            item {
                SettingsCard(
                    title = "Audit de la Base (Debug)",
                    status = "Identifier les chemins des 3324 jeux",
                    iconRes = R.drawable.ic_search_24,
                    onClick = { viewModel.debugDbPaths() }
                )
            }
            item {
                SettingsCard(
                    title = "Régénérer Index Web",
                    status = "Recrée les fichiers statiques (OpenVGDB)",
                    iconRes = R.drawable.ic_sync_24,
                    onClick = { viewModel.rebuildWebIndex() }
                )
            }
            item {
                SettingsCard(
                    title = "Réinitialiser la Bibliothèque",
                    status = "Wipe DB, Cache ou Reset Total (Nuclear)",
                    iconRes = R.drawable.ic_delete_24,
                    onClick = { showResetOptions = true }
                )
                
                if (showResetOptions) {
                    AlertDialog(
                        onDismissRequest = { showResetOptions = false },
                        title = { Text("Options de Réinitialisation") },
                        text = {
                            Column {
                                ListItem(
                                    headlineContent = { Text("Vider la Base (Simple)") },
                                    supportingContent = { Text("Efface jeux et cache. Nécessite un re-scan.") },
                                    modifier = Modifier.clickable { 
                                        showResetOptions = false
                                        showClearDbConfirm = true 
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Audit d'intégrité (Vérifier fichiers)") },
                                    supportingContent = { Text("Marque les jeux manquants sans les supprimer.") },
                                    modifier = Modifier.clickable { 
                                        showResetOptions = false
                                        viewModel.removeOrphans()
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Master Reset (Nuclear)") },
                                    supportingContent = { Text("Efface TOUT (Playlists + DB) et reconstruit.") },
                                    modifier = Modifier.clickable { 
                                        showResetOptions = false
                                        showFlushConfirm1 = true 
                                    }
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showResetOptions = false }) { Text("ANNULER") }
                        }
                    )
                }
            }
            
            item {
                var showDebugMenu by remember { mutableStateOf(false) }
                SettingsCard(
                    title = "Outils de Diagnostic",
                    status = "Sauvegarde de config, DB et logs système",
                    iconRes = R.drawable.ic_build_24,
                    onClick = { showDebugMenu = true }
                )
                
                if (showDebugMenu) {
                    AlertDialog(
                        onDismissRequest = { showDebugMenu = false },
                        title = { Text("Outils Diagnostic") },
                        text = {
                            Column {
                                ListItem(
                                    headlineContent = { Text("Exporter RetroArch.cfg") },
                                    supportingContent = { Text("Dump du fichier de configuration") },
                                    modifier = Modifier.clickable { 
                                        showDebugMenu = false
                                        showConfigDump = viewModel.dumpConfig()
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Exporter Base Room (Dump)") },
                                    supportingContent = { Text("Vers /backups pour inspection externe") },
                                    modifier = Modifier.clickable { 
                                        showDebugMenu = false
                                        viewModel.dumpDatabase()
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Logs de dernière session") },
                                    supportingContent = { Text("Consulter les logs de scan/enrichissement") },
                                    modifier = Modifier.clickable { 
                                        showDebugMenu = false
                                        // Logic to show last scan log if exists
                                        val logFile = File(Environment.getExternalStorageDirectory(), "retroplayarch/logs/last_scan.txt")
                                        if (logFile.exists()) {
                                            val logContent = logFile.readText()
                                            val scrollView = android.widget.ScrollView(context)
                                            val textView = android.widget.TextView(context)
                                            textView.text = logContent
                                            textView.setPadding(30, 20, 30, 20)
                                            textView.textSize = 12f
                                            scrollView.addView(textView)
                                            android.app.AlertDialog.Builder(context)
                                                .setTitle("Journal de Scan")
                                                .setView(scrollView)
                                                .setPositiveButton("OK", null)
                                                .show()
                                        } else {
                                            Toast.makeText(context, "Aucun log trouvé.", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showDebugMenu = false }) { Text("FERMER") }
                        }
                    )
                }
            }
        }
    }

    // --- DIALOGS ---

    if (showDirectoryPicker) {
        DirectoryPicker(
            initialPath = pickerInitialPath,
            onDismiss = { showDirectoryPicker = false },
            onSelect = { selectedFile -> 
                showDirectoryPicker = false
                onDirectorySelected?.invoke(selectedFile)
            }
        )
    }

    showConfigDump?.let { dump ->
        AlertDialog(
            onDismissRequest = { showConfigDump = null },
            title = { Text("Config Dump") },
            text = { Text(dump) },
            confirmButton = {
                TextButton(onClick = { showConfigDump = null }) { Text("OK") }
            }
        )
    }

    // Theme Selection Dialog
    if (showThemeDialog) {
        val themes = listOf("K.I.T.T. (Red)" to "red", "K.A.R.R. (Amber)" to "amber", "Matrix (Green)" to "green", "GLaDOS (Monochrome)" to "gray")
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Sélectionner le thème") },
            text = {
                Column {
                    themes.forEach { (label, value) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { 
                                    viewModel.selectTheme(value)
                                    showThemeDialog = false
                                    // Trigger activity recreate if needed, but Compose should react to state
                                }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = uiState.currentThemeValue == value, onClick = null)
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    // Scanning Progress Overlay
    if (uiState.isScanning) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Scan en cours...") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(uiState.scanProgressMessage, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            },
            confirmButton = {}
        )
    }

    // Scan Result Dialog
    uiState.scanResult?.let { result ->
        AlertDialog(
            onDismissRequest = { viewModel.clearScanResult() },
            title = { Text("Résultat du Scan") },
            text = {
                val sb = StringBuilder()
                sb.append("Jeux découverts : ${result.totalGames}\n")
                if (result.errors.isNotEmpty() || result.skippedFiles.isNotEmpty()) {
                    sb.append("Problèmes : ${result.errors.size + result.skippedFiles.size}\n")
                }
                Text(sb.toString())
            },
            confirmButton = {
                TextButton(onClick = { viewModel.clearScanResult() }) { Text("OK") }
            },
            dismissButton = {
                if (result.errors.isNotEmpty() || result.skippedFiles.isNotEmpty()) {
                    TextButton(onClick = {
                        val allLogs = result.errors + result.skippedFiles
                        val scrollView = android.widget.ScrollView(context)
                        val textView = android.widget.TextView(context)
                        textView.text = allLogs.joinToString("\n")
                        textView.setPadding(30, 20, 30, 20)
                        textView.textSize = 12f
                        scrollView.addView(textView)
                        
                        android.app.AlertDialog.Builder(context)
                            .setTitle("Logs du Scan")
                            .setView(scrollView)
                            .setPositiveButton("Fermer", null)
                            .show()
                    }) { Text("DÉTAILS") }
                }
            }
        )
    }

    // Repairing Progress Overlay (Hourglass)
    if (uiState.isRepairing) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Réparation en cours...") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(uiState.repairStatus, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { viewModel.cancelRepair() }) { 
                    Text("ANNULER") 
                }
            }
        )
    }

    // Repair Result Dialog
    uiState.repairResult?.let { (fixed, total) ->
        AlertDialog(
            onDismissRequest = { viewModel.clearRepairResult() },
            title = { Text("Bilan de la Réparation") },
            text = {
                Text("Terminé ! $fixed entrées corrigées sur un total de $total analysées.")
            },
            confirmButton = {
                TextButton(onClick = { viewModel.clearRepairResult() }) { Text("OK") }
            }
        )
    }

    // Dump Status / Feedback
    if (uiState.dumpMessage.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { viewModel.clearDumpStatus() },
            title = { Text("Export de la Base de Données") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    if (uiState.isDumping) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                    }
                    
                    if (uiState.dumpMessage.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .heightIn(max = 400.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                uiState.dumpMessage,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (!uiState.isDumping) {
                    TextButton(onClick = { viewModel.clearDumpStatus() }) { Text("OK") }
                }
            }
        )
    }

    // Flush Confirmation Dialog 1
    if (showFlushConfirm1) {
        AlertDialog(
            onDismissRequest = { showFlushConfirm1 = false },
            title = { Text("Master Reset Phoenix") },
            text = { Text("Voulez-vous réinitialiser complètement votre base de données et reconstruire vos index Phoenix ?") },
            confirmButton = {
                TextButton(onClick = { 
                    showFlushConfirm1 = false
                    showFlushConfirm2 = true 
                }) { Text("OUI") }
            },
            dismissButton = {
                TextButton(onClick = { showFlushConfirm1 = false }) { Text("NON") }
            }
        )
    }

    // Flush Confirmation Dialog 2
    if (showFlushConfirm2) {
        AlertDialog(
            onDismissRequest = { showFlushConfirm2 = false },
            title = { Text("Confirmation de Reconstruction") },
            text = { Text("Cela va vider la base interne, effacer le cache et relancer une détection complète. Êtes-vous sûr ?") },
            confirmButton = {
                TextButton(onClick = { 
                    showFlushConfirm2 = false
                    viewModel.masterReset()
                }) { 
                    Text("TOUT RECONSTRUIRE", color = MaterialTheme.colorScheme.error) 
                }
            },
            dismissButton = {
                TextButton(onClick = { showFlushConfirm2 = false }) { Text("ANNULER") }
            }
        )
    }

    // Restart Required Dialog
    if (uiState.needsRestart) {
        AlertDialog(
            onDismissRequest = { viewModel.clearRestartRequest() },
            title = { Text("Reconstruction terminée") },
            text = { Text("Le Master Reset est terminé. L'application va maintenant se fermer pour finaliser les changements et rafraîchir la mémoire.") },
            confirmButton = {
                TextButton(onClick = { 
                    viewModel.clearRestartRequest()
                    (context as? android.app.Activity)?.finishAffinity()
                }) { Text("OK (S'IL VOUS PLAÎT)") }
            }
        )
    }
    
    // LPL Decoupling - Phase 43.3: Scanner Dialogs
    if (showRomDiscoveryDialog) {
        RomDiscoveryDialog(
            onDismiss = { showRomDiscoveryDialog = false }
        )
    }
    
    if (showMetadataEnrichmentDialog) {
        ScanEnrichmentDialog(
            onDismiss = { showMetadataEnrichmentDialog = false }
        )
    }

    if (showScreenScraperEnrichmentDialog) {
        ScreenScraperEnrichmentDialog(
            onDismiss = { showScreenScraperEnrichmentDialog = false }
        )
    }

    if (showReconcileDialog) {
        ReconcileDialog(
            onDismiss = { showReconcileDialog = false },
            onReconcile = { systemFilter ->
                scope.launch { snackbarHostState.showSnackbar("Réconciliation des médias lancée...") }
                viewModel.reconcileMedia(systemFilter)
            }
        )
    }
}

@Composable
fun SettingsHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
    )
}

@Composable
fun SettingsCard(
    title: String,
    status: String,
    iconRes: Int,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
