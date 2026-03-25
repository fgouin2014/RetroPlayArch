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
import com.retroplayarch.browser.retroplay.ui.components.SettingsHeader
import com.retroplayarch.browser.retroplay.ui.components.SettingsCard
import com.retroplayarch.browser.retroplay.util.AppLanguage
import androidx.compose.ui.res.stringResource
import com.retroplayarch.browser.retroplay.DirectoryPicker
import com.retroplayarch.browser.retroplay.PlaylistManager
import com.retroplayarch.browser.retroplay.ui.dialog.RomDiscoveryDialog
import com.retroplayarch.browser.retroplay.ui.dialog.ScanEnrichmentDialog
import com.retroplayarch.browser.retroplay.ui.dialog.ScreenScraperEnrichmentDialog
import com.retroplayarch.browser.retroplay.ui.dialog.ReconcileDialog
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Language
import android.os.Build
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
    onNavigateToMaintenance: () -> Unit = {},
    onNavigate: (Class<*>) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val activeDialog by viewModel.activeDialog.collectAsState()
    
    // UI Helpers
    val showReconcileDialog = activeDialog == SettingsDialog.RECONCILE
    val showLanguageDialog = activeDialog == SettingsDialog.LANGUAGE_SELECTOR
    val showRomDiscoveryDialog = activeDialog == SettingsDialog.ROM_DISCOVERY
    val showMetadataEnrichmentDialog = activeDialog == SettingsDialog.METADATA_ENRICHMENT
    val showScreenScraperEnrichmentDialog = activeDialog == SettingsDialog.SCREEN_SCRAPER
    val showThemeDialog = activeDialog == SettingsDialog.THEME
    val showFlushConfirm1 = activeDialog == SettingsDialog.RESET_CONFIRM_1
    val showFlushConfirm2 = activeDialog == SettingsDialog.RESET_CONFIRM_2
    val showClearDbConfirm = activeDialog == SettingsDialog.CLEAR_DB_CONFIRM
    val showResetOptions = activeDialog == SettingsDialog.RESET_OPTIONS
    val showDirectoryPicker = activeDialog == SettingsDialog.DIRECTORY_PICKER
    val showLegacyScanOptions = activeDialog == SettingsDialog.LEGACY_SCAN_OPTIONS
    val showDebugMenu = activeDialog == SettingsDialog.DEBUG_MENU
    val showConfigDumpEnabled = activeDialog == SettingsDialog.CONFIG_DUMP
    
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    
    // Directory Picker Contextual State
    var pickerInitialPath by remember { mutableStateOf<String?>(null) }
    var onDirectorySelected by remember { mutableStateOf<((File) -> Unit)?>(null) }
    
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
        val message = uiState.completionMessage
        if (message != null) {
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
            viewModel.clearCompletionMessage()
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
                    description = uiState.installedCoresLabel,
                    iconRes = R.drawable.ic_cpu_24,
                    onClick = onNavigateToCores
                )
            }

            // --- INTERFACE ---
            item { SettingsHeader(stringResource(R.string.section_interface)) }
            item {
                SettingsCard(
                    title = stringResource(R.string.language),
                    description = uiState.currentLanguage.displayName,
                    iconRes = R.drawable.ic_settings_24, 
                    onClick = { viewModel.showDialog(SettingsDialog.LANGUAGE_SELECTOR) }
                )
            }
            item {
                SettingsCard(
                    title = stringResource(R.string.item_theme),
                    description = uiState.currentThemeLabel,
                    iconRes = R.drawable.ic_palette_24,
                    onClick = { viewModel.showDialog(SettingsDialog.THEME) }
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
                    // Row 1: The 3 Main Buttons (Découvrir, Enrichir, Scrapper)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Découvrir
                        Surface(
                            onClick = { viewModel.showDialog(SettingsDialog.ROM_DISCOVERY) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.weight(1f).height(100.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(32.dp))
                                Spacer(Modifier.height(8.dp))
                                Text("Découvrir", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
                            }
                        }
                        
                        // Enrichir
                        Surface(
                            onClick = { viewModel.showDialog(SettingsDialog.METADATA_ENRICHMENT) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.weight(1f).height(100.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(32.dp))
                                Spacer(Modifier.height(8.dp))
                                Text("Enrichir", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Scrapper
                        Surface(
                            onClick = { viewModel.showDialog(SettingsDialog.SCREEN_SCRAPER) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.weight(1f).height(100.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(painterResource(id = R.drawable.ic_cloud_download_24), contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(32.dp))
                                Spacer(Modifier.height(8.dp))
                                Text("Scrapper", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onTertiaryContainer, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Row 2: Maintenance Center (Same style as Découvrir)
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = onNavigateToMaintenance,
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth().height(80.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(), 
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.Build, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.width(16.dp))
                                Text(
                                    "Accéder au Centre de Maintenance", 
                                    style = MaterialTheme.typography.titleMedium, 
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
            
            // --- LIBRARY: HERITAGE / PATHS ---
            item { SettingsHeader("Compatibilité & Chemins") }
            item {
                SettingsCard(
                    title = "Générateur de Playlists (.lpl)",
                    description = "Scan classique (Console, Arcade, Réparation)",
                    iconRes = R.drawable.ic_build_24,
                    onClick = { viewModel.showDialog(SettingsDialog.LEGACY_SCAN_OPTIONS) }
                )
                
                if (showLegacyScanOptions) {
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissDialog() },
                        title = { Text("Playlists Rétro (Legacy)") },
                        text = {
                            Column {
                                ListItem(
                                    headlineContent = { Text("Scan Consoles") },
                                    supportingContent = { Text("SNES, Genesis, NES, etc.") },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        val defaultPath = "/storage/emulated/0/retroplayarch/roms"
                                        val prefs = context.getSharedPreferences("retroplay", android.content.Context.MODE_PRIVATE)
                                        val lastPath = prefs.getString("last_scan_path", defaultPath) ?: defaultPath
                                        pickerInitialPath = lastPath
                                        onDirectorySelected = { selectedFile ->
                                            prefs.edit().putString("last_scan_path", selectedFile.absolutePath).apply()
                                            viewModel.scanConsoles(selectedFile)
                                        }
                                        viewModel.showDialog(SettingsDialog.DIRECTORY_PICKER)
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Scan Arcades") },
                                    supportingContent = { Text("MAME, FBNeo, CPS") },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        val defaultPath = "/storage/emulated/0/retroplayarch/roms"
                                        val prefs = context.getSharedPreferences("retroplay", android.content.Context.MODE_PRIVATE)
                                        val lastPath = prefs.getString("last_scan_path", defaultPath) ?: defaultPath
                                        pickerInitialPath = lastPath
                                        onDirectorySelected = { selectedFile ->
                                            prefs.edit().putString("last_scan_path", selectedFile.absolutePath).apply()
                                            viewModel.scanArcades(selectedFile)
                                        }
                                        viewModel.showDialog(SettingsDialog.DIRECTORY_PICKER)
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Scan Complet") },
                                    supportingContent = { Text("Toute la bibliothèque") },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        val defaultPath = "/storage/emulated/0/retroplayarch/roms"
                                        val prefs = context.getSharedPreferences("retroplay", android.content.Context.MODE_PRIVATE)
                                        val lastPath = prefs.getString("last_scan_path", defaultPath) ?: defaultPath
                                        pickerInitialPath = lastPath
                                        onDirectorySelected = { selectedFile ->
                                            prefs.edit().putString("last_scan_path", selectedFile.absolutePath).apply()
                                            viewModel.startScan(selectedFile)
                                        }
                                        viewModel.showDialog(SettingsDialog.DIRECTORY_PICKER)
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Réparer les Chemins") },
                                    supportingContent = { Text("Vérifier entrées invalides") },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        pickerInitialPath = uiState.romsDir
                                        onDirectorySelected = { selectedFile ->
                                            viewModel.startRepair(selectedFile)
                                        }
                                        viewModel.showDialog(SettingsDialog.DIRECTORY_PICKER)
                                    }
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { viewModel.dismissDialog() }) { Text("FERMER") }
                        }
                    )
                }
            }
            
            item {
                SettingsCard(
                    title = "Répertoire des Playlists",
                    description = uiState.playlistDir,
                    iconRes = R.drawable.ic_list_24,
                    onClick = {
                        pickerInitialPath = uiState.playlistDir
                        onDirectorySelected = { selectedFile ->
                            viewModel.updateConfigValue("playlist_directory", selectedFile.absolutePath)
                        }
                        viewModel.showDialog(SettingsDialog.DIRECTORY_PICKER)
                    }
                )
            }
            item {
                SettingsCard(
                    title = "Répertoire des Miniatures",
                    description = uiState.thumbnailsDir,
                    iconRes = R.drawable.ic_image_24,
                    onClick = {
                        pickerInitialPath = uiState.thumbnailsDir
                        onDirectorySelected = { selectedFile ->
                            viewModel.updateConfigValue("thumbnails_directory", selectedFile.absolutePath)
                        }
                        viewModel.showDialog(SettingsDialog.DIRECTORY_PICKER)
                    }
                )
            }
            item {
                SettingsCard(
                    title = "Répertoire des ROMs",
                    description = uiState.romsDir,
                    iconRes = R.drawable.ic_games_24,
                    onClick = {
                        pickerInitialPath = uiState.romsDir
                        onDirectorySelected = { selectedFile ->
                            viewModel.updateRomsDir(selectedFile.absolutePath)
                        }
                        viewModel.showDialog(SettingsDialog.DIRECTORY_PICKER)
                    }
                )
            }

            // --- SYSTEM & UPDATES ---
            item { SettingsHeader("Système & Mises à Jour") }
            item {
                SettingsCard(
                    title = "Mise à Jour en Ligne",
                    description = "Cœurs, Assets, Triche, Bases de données",
                    iconRes = R.drawable.ic_cloud_download_24,
                    onClick = onNavigateToUpdater
                )
            }
            item {
                SettingsCard(
                    title = "Paramètres Avancés",
                    description = "Menu RetroArch natif",
                    iconRes = R.drawable.ic_settings_24,
                    onClick = { navigateTo("com.retroplayarch.browser.mainmenu.MainMenuActivity") }
                )
            }
            item {
                SettingsCard(
                    title = "Gestionnaire de Fichiers",
                    description = "Explorer le stockage interne",
                    iconRes = R.drawable.ic_folder_open_24,
                    onClick = onNavigateToFileManager
                )
            }

            // --- TROUBLESHOOTING & MAINTENANCE ---
            item { SettingsHeader("Maintenance & Diagnostic") }
            item {
                SettingsCard(
                    title = "Explorateur de Données (SQLite)",
                    description = "Vue technique et filtres avancés (Room)",
                    iconRes = R.drawable.ic_storage_24,
                    onClick = onNavigateToDbExplorer
                )
            }
            item {
                SettingsCard(
                    title = "Audit de la Base (Debug)",
                    description = "Identifier les chemins des 3324 jeux",
                    iconRes = R.drawable.ic_search_24,
                    onClick = { 
                        viewModel.debugDbPaths()
                        viewModel.showDialog(SettingsDialog.CONFIG_DUMP)
                    }
                )
            }
            item {
                SettingsCard(
                    title = "Régénérer Index Web",
                    description = "Recrée les fichiers statiques (OpenVGDB)",
                    iconRes = R.drawable.ic_sync_24,
                    onClick = { viewModel.rebuildWebIndex() }
                )
            }
            item {
                SettingsCard(
                    title = "Réinitialiser la Bibliothèque",
                    description = "Wipe DB, Cache ou Reset Total (Nuclear)",
                    iconRes = R.drawable.ic_delete_24,
                    onClick = { viewModel.showDialog(SettingsDialog.RESET_OPTIONS) }
                )
                
                if (showResetOptions) {
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissDialog() },
                        title = { Text("Options de Réinitialisation") },
                        text = {
                            Column {
                                ListItem(
                                    headlineContent = { Text("Vider la Base (Simple)") },
                                    supportingContent = { Text("Efface jeux et cache. Nécessite un re-scan.") },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        viewModel.showDialog(SettingsDialog.CLEAR_DB_CONFIRM) 
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Audit d'intégrité (Vérifier fichiers)") },
                                    supportingContent = { Text("Marque les jeux manquants sans les supprimer.") },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        viewModel.dumpScanAudit(context)
                                        viewModel.showDialog(SettingsDialog.CONFIG_DUMP)
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Master Reset (Nuclear)") },
                                    supportingContent = { Text("Efface TOUT (Playlists + DB) et reconstruit.") },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        viewModel.showDialog(SettingsDialog.RESET_CONFIRM_1) 
                                    }
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { viewModel.dismissDialog() }) { Text("ANNULER") }
                        }
                    )
                }
            }
            
            item {
                SettingsCard(
                    title = "Outils de Diagnostic",
                    description = "Sauvegarde de config, DB et logs système",
                    iconRes = R.drawable.ic_build_24,
                    onClick = { viewModel.showDialog(SettingsDialog.DEBUG_MENU) }
                )
                
                if (showDebugMenu) {
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissDialog() },
                        title = { Text("Outils Diagnostic") },
                        text = {
                            Column {
                                ListItem(
                                    headlineContent = { Text("Exporter RetroArch.cfg") },
                                    supportingContent = { Text("Dump du fichier de configuration") },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        viewModel.showDialog(SettingsDialog.CONFIG_DUMP)
                                        viewModel.updateConfigDump(viewModel.dumpConfig())
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Exporter Base Room (Dump)") },
                                    supportingContent = { Text("Vers /backups pour inspection externe") },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        viewModel.dumpDatabase()
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text("Logs de dernière session") },
                                    supportingContent = { Text("Consulter les logs de scan/enrichissement") },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        val logFile = File(Environment.getExternalStorageDirectory(), "retroplayarch/logs/last_scan.txt")
                                        if (logFile.exists()) {
                                            viewModel.updateConfigDump(logFile.readText())
                                            viewModel.showDialog(SettingsDialog.CONFIG_DUMP)
                                        } else {
                                            Toast.makeText(context, "Aucun log trouvé.", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { viewModel.dismissDialog() }) { Text("FERMER") }
                        }
                    )
                }
            }
        }
    }

    // --- DIALOGS (Professional Section) ---

    // Directory Picker
    if (showDirectoryPicker) {
        DirectoryPicker(
            initialPath = pickerInitialPath,
            onDismiss = { viewModel.dismissDialog() },
            onSelect = { selectedFile -> 
                viewModel.dismissDialog()
                onDirectorySelected?.invoke(selectedFile)
            }
        )
    }

    // Theme Selection
    if (showThemeDialog) {
        val themes = listOf("K.I.T.T. (Red)" to "red", "K.A.R.R. (Amber)" to "amber", "Matrix (Green)" to "green", "GLaDOS (Monochrome)" to "gray")
        AlertDialog(
            onDismissRequest = { viewModel.dismissDialog() },
            title = { Text("Sélectionner le thème") },
            text = {
                Column {
                    themes.forEach { (label, value) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { 
                                    viewModel.selectTheme(value)
                                    viewModel.dismissDialog()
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

    // Scanning/Processing Progress Overlay
    if (uiState.isScanning || uiState.isProcessing) {
        val title = if (uiState.isScanning) "Scan en cours..." else "Maintenance en cours..."
        val message = if (uiState.isScanning) uiState.scanProgressMessage else uiState.processingMessage
        val progress = if (uiState.isScanning) -1f else uiState.processingProgress

        AlertDialog(
            onDismissRequest = {},
            title = { Text(title) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    if (progress < 0f) {
                        CircularProgressIndicator()
                    } else {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(message, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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
    if (showConfigDumpEnabled) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDialog() },
            title = { Text("Journal / Diagnostic") },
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
                    TextButton(onClick = { viewModel.dismissDialog() }) { Text("OK") }
                }
            }
        )
    }

    // Flush Confirmation Dialog 1
    if (showFlushConfirm1) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDialog() },
            title = { Text("Master Reset Phoenix") },
            text = { Text("Voulez-vous réinitialiser complètement votre base de données et reconstruire vos index Phoenix ?") },
            confirmButton = {
                TextButton(onClick = { viewModel.showDialog(SettingsDialog.RESET_CONFIRM_2) }) { Text("OUI") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDialog() }) { Text("NON") }
            }
        )
    }

    // Flush Confirmation Dialog 2
    if (showFlushConfirm2) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDialog() },
            title = { Text("Confirmation de Reconstruction") },
            text = { Text("Cela va vider la base interne et relancer une détection complète. Êtes-vous sûr ?") },
            confirmButton = {
                TextButton(onClick = { 
                    viewModel.dismissDialog()
                    viewModel.masterReset()
                }) { 
                    Text("TOUT RECONSTRUIRE", color = MaterialTheme.colorScheme.error) 
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDialog() }) { Text("ANNULER") }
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
            onDismiss = { viewModel.dismissDialog() }
        )
    }
    
    if (showMetadataEnrichmentDialog) {
        ScanEnrichmentDialog(
            onDismiss = { viewModel.dismissDialog() }
        )
    }

    if (showScreenScraperEnrichmentDialog) {
        ScreenScraperEnrichmentDialog(
            onDismiss = { viewModel.dismissDialog() }
        )
    }

    if (showReconcileDialog) {
        ReconcileDialog(
            onDismiss = { viewModel.dismissDialog() },
            onReconcile = { systemFilter ->
                viewModel.dismissDialog()
                viewModel.reconcileAllMedia(systemFilter = systemFilter)
            }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDialog() },
            title = { Text(stringResource(R.string.language)) },
            text = {
                Column {
                    AppLanguage.values().forEach { language ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { 
                                    viewModel.selectLanguage(language)
                                    viewModel.dismissDialog()
                                    // Trigger activity recreation to apply locale
                                    (context as? android.app.Activity)?.recreate()
                                }
                                .padding(vertical = 12.dp)
                        ) {
                            RadioButton(
                                selected = uiState.currentLanguage == language,
                                onClick = null // Managed by Row click
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(language.displayName)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissDialog() }) { Text(stringResource(R.string.ok)) }
            }
        )
    }
}
