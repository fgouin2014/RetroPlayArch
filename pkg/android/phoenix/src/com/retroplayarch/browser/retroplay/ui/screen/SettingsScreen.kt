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
import com.retroplayarch.browser.retroplay.ui.common.UiEvent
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

    // React to UI Events
    LaunchedEffect(viewModel.uiEvents) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                is UiEvent.ShowSnackbar -> {
                    val msg = event.message ?: event.messageRes?.let { context.getString(it) } ?: ""
                    if (msg.isNotEmpty()) {
                        scope.launch {
                            snackbarHostState.showSnackbar(msg)
                        }
                    }
                }
            }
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
                title = { Text(stringResource(R.string.settings_phoenix), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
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
            item { SettingsHeader(stringResource(R.string.section_general)) }
            item {
                SettingsCard(
                    title = stringResource(R.string.btn_scan_consoles),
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
                            Text(stringResource(R.string.item_kiosk_mode), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (uiState.isKioskModeEnabled) stringResource(R.string.item_kiosk_on) 
                                else stringResource(R.string.item_kiosk_off), 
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
                            Text(stringResource(R.string.item_show_failures), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (uiState.showFailuresEnabled) stringResource(R.string.item_show_failures_on) 
                                else stringResource(R.string.item_show_failures_off), 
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
            item { SettingsHeader(stringResource(R.string.section_network_services)) }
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
                            Text(stringResource(R.string.item_web_server), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (uiState.isWebServerEnabled) stringResource(R.string.item_web_server_on) 
                                else stringResource(R.string.item_web_server_off), 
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
            item { SettingsHeader(stringResource(R.string.section_library_phoenix)) }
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
                                Text(stringResource(R.string.btn_discover), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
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
                                Text(stringResource(R.string.btn_enrich), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold)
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
                                Text(stringResource(R.string.btn_scrape), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onTertiaryContainer, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Row 2: Maintenance Center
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
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(
                                    stringResource(R.string.btn_maintenance_center), 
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
            item { SettingsHeader(stringResource(R.string.section_compatibility_paths)) }
            item {
                SettingsCard(
                    title = stringResource(R.string.item_playlist_gen),
                    description = stringResource(R.string.item_playlist_gen_desc),
                    iconRes = R.drawable.ic_build_24,
                    onClick = { viewModel.showDialog(SettingsDialog.LEGACY_SCAN_OPTIONS) }
                )
                
                if (showLegacyScanOptions) {
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissDialog() },
                        title = { Text(stringResource(R.string.dialog_legacy_scan)) },
                        text = {
                            Column {
                                ListItem(
                                    headlineContent = { Text(stringResource(R.string.btn_scan_consoles)) },
                                    supportingContent = { Text(stringResource(R.string.desc_scan_consoles)) },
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
                                    headlineContent = { Text(stringResource(R.string.btn_scan_arcades)) },
                                    supportingContent = { Text(stringResource(R.string.desc_scan_arcades)) },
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
                                    headlineContent = { Text(stringResource(R.string.btn_scan_full)) },
                                    supportingContent = { Text(stringResource(R.string.desc_scan_full)) },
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
                                    headlineContent = { Text(stringResource(R.string.btn_repair_paths)) },
                                    supportingContent = { Text(stringResource(R.string.desc_repair_paths)) },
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
                            TextButton(onClick = { viewModel.dismissDialog() }) { Text(stringResource(R.string.close)) }
                        }
                    )
                }
            }
            
            item {
                SettingsCard(
                    title = stringResource(R.string.item_playlist_dir),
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
                    title = stringResource(R.string.item_thumbnails_dir),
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
                    title = stringResource(R.string.item_roms_dir),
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
            item { SettingsHeader(stringResource(R.string.section_system_updates)) }
            item {
                SettingsCard(
                    title = stringResource(R.string.drawer_online_updater),
                    description = stringResource(R.string.desc_scan_arcades), // Reusing similar description or specific
                    iconRes = R.drawable.ic_cloud_download_24,
                    onClick = onNavigateToUpdater
                )
            }
            item {
                SettingsCard(
                    title = stringResource(R.string.item_advanced_settings),
                    description = stringResource(R.string.item_advanced_settings_desc),
                    iconRes = R.drawable.ic_settings_24,
                    onClick = { navigateTo("com.retroplayarch.browser.mainmenu.MainMenuActivity") }
                )
            }
            item {
                SettingsCard(
                    title = stringResource(R.string.item_file_manager),
                    description = stringResource(R.string.item_file_manager_desc),
                    iconRes = R.drawable.ic_folder_open_24,
                    onClick = onNavigateToFileManager
                )
            }

            // --- TROUBLESHOOTING & MAINTENANCE ---
            item { SettingsHeader(stringResource(R.string.section_maintenance_diag)) }
            item {
                SettingsCard(
                    title = stringResource(R.string.item_db_explorer),
                    description = stringResource(R.string.item_db_explorer_desc),
                    iconRes = R.drawable.ic_storage_24,
                    onClick = onNavigateToDbExplorer
                )
            }
            item {
                SettingsCard(
                    title = stringResource(R.string.item_db_audit),
                    description = stringResource(R.string.item_db_audit_desc),
                    iconRes = R.drawable.ic_search_24,
                    onClick = { 
                        viewModel.debugDbPaths()
                        viewModel.showDialog(SettingsDialog.CONFIG_DUMP)
                    }
                )
            }
            item {
                SettingsCard(
                    title = stringResource(R.string.item_rebuild_web),
                    description = stringResource(R.string.item_rebuild_web_desc),
                    iconRes = R.drawable.ic_sync_24,
                    onClick = { viewModel.rebuildWebIndex() }
                )
            }
            item {
                SettingsCard(
                    title = stringResource(R.string.item_reset_library),
                    description = stringResource(R.string.item_reset_library_desc),
                    iconRes = R.drawable.ic_delete_24,
                    onClick = { viewModel.showDialog(SettingsDialog.RESET_OPTIONS) }
                )
                
                if (showResetOptions) {
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissDialog() },
                        title = { Text(stringResource(R.string.dialog_reset_options)) },
                        text = {
                            Column {
                                ListItem(
                                    headlineContent = { Text(stringResource(R.string.btn_clear_db_simple)) },
                                    supportingContent = { Text(stringResource(R.string.desc_clear_db_simple)) },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        viewModel.showDialog(SettingsDialog.CLEAR_DB_CONFIRM) 
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text(stringResource(R.string.btn_integrity_audit)) },
                                    supportingContent = { Text(stringResource(R.string.desc_integrity_audit)) },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        viewModel.dumpScanAudit(context)
                                        viewModel.showDialog(SettingsDialog.CONFIG_DUMP)
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text(stringResource(R.string.btn_master_reset)) },
                                    supportingContent = { Text(stringResource(R.string.desc_master_reset)) },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        viewModel.showDialog(SettingsDialog.RESET_CONFIRM_1) 
                                    }
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { viewModel.dismissDialog() }) { Text(stringResource(R.string.cancel)) }
                        }
                    )
                }
            }
            
            item {
                SettingsCard(
                    title = stringResource(R.string.item_diag_tools),
                    description = stringResource(R.string.item_diag_tools_desc),
                    iconRes = R.drawable.ic_build_24,
                    onClick = { viewModel.showDialog(SettingsDialog.DEBUG_MENU) }
                )
                
                if (showDebugMenu) {
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissDialog() },
                        title = { Text(stringResource(R.string.dialog_diag_tools)) },
                        text = {
                            Column {
                                ListItem(
                                    headlineContent = { Text(stringResource(R.string.btn_export_cfg)) },
                                    supportingContent = { Text(stringResource(R.string.desc_export_cfg)) },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        viewModel.showDialog(SettingsDialog.CONFIG_DUMP)
                                        viewModel.updateConfigDump(viewModel.dumpConfig())
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text(stringResource(R.string.btn_export_db)) },
                                    supportingContent = { Text(stringResource(R.string.desc_export_db)) },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                        viewModel.dumpDatabase()
                                    }
                                )
                                ListItem(
                                    headlineContent = { Text(stringResource(R.string.btn_last_session_logs)) },
                                    supportingContent = { Text(stringResource(R.string.desc_last_session_logs)) },
                                    modifier = Modifier.clickable { 
                                        viewModel.dismissDialog()
                                            val logFile = File(Environment.getExternalStorageDirectory(), "retroplayarch/logs/last_scan.txt")
                                            if (logFile.exists()) {
                                                viewModel.updateConfigDump(logFile.readText())
                                                viewModel.showDialog(SettingsDialog.CONFIG_DUMP)
                                            } else {
                                                viewModel.sendUiEvent(UiEvent.ShowSnackbar(messageRes = R.string.msg_no_logs, isError = true))
                                            }
                                    }
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { viewModel.dismissDialog() }) { Text(stringResource(R.string.close)) }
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
            title = { Text(stringResource(R.string.label_theme_selector)) },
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
        val title = if (uiState.isScanning) stringResource(R.string.status_scanning) else stringResource(R.string.status_maintenance)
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
            title = { Text(stringResource(R.string.label_scan_result)) },
            text = {
                val sb = StringBuilder()
                sb.append(stringResource(R.string.label_discovered_games, result.totalGames)).append("\n")
                if (result.errors.isNotEmpty() || result.skippedFiles.isNotEmpty()) {
                    sb.append(stringResource(R.string.label_issues, result.errors.size + result.skippedFiles.size)).append("\n")
                }
                Text(sb.toString())
            },
            confirmButton = {
                TextButton(onClick = { viewModel.clearScanResult() }) { Text(stringResource(R.string.ok)) }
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
                            .setTitle("Logs")
                            .setView(scrollView)
                            .setPositiveButton(context.getString(R.string.close), null)
                            .show()
                    }) { Text(stringResource(R.string.btn_details)) }
                }
            }
        )
    }

    // Repairing Progress Overlay (Hourglass)
    if (uiState.isRepairing) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.status_repairing)) },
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
                    Text(stringResource(R.string.cancel)) 
                }
            }
        )
    }

    // Repair Result Dialog
    uiState.repairResult?.let { (fixed, total) ->
        AlertDialog(
            onDismissRequest = { viewModel.clearRepairResult() },
            title = { Text(stringResource(R.string.label_repair_report)) },
            text = {
                Text(stringResource(R.string.msg_repair_complete, fixed, total))
            },
            confirmButton = {
                TextButton(onClick = { viewModel.clearRepairResult() }) { Text(stringResource(R.string.ok)) }
            }
        )
    }

    // Dump Status / Feedback
    if (showConfigDumpEnabled) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDialog() },
            title = { Text(stringResource(R.string.label_diag_journal)) },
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
            title = { Text(stringResource(R.string.dialog_reset_title)) },
            text = { Text(stringResource(R.string.dialog_reset_message)) },
            confirmButton = {
                TextButton(onClick = { viewModel.showDialog(SettingsDialog.RESET_CONFIRM_2) }) { Text(stringResource(R.string.yes)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDialog() }) { Text(stringResource(R.string.no)) }
            }
        )
    }

    // Flush Confirmation Dialog 2
    if (showFlushConfirm2) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDialog() },
            title = { Text(stringResource(R.string.dialog_confirm_rebuild_title)) },
            text = { Text(stringResource(R.string.dialog_confirm_rebuild_message)) },
            confirmButton = {
                TextButton(onClick = { 
                    viewModel.dismissDialog()
                    viewModel.masterReset()
                }) { 
                    Text(stringResource(R.string.btn_rebuild_all), color = MaterialTheme.colorScheme.error) 
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDialog() }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    // Restart Required Dialog
    if (uiState.needsRestart) {
        AlertDialog(
            onDismissRequest = { viewModel.clearRestartRequest() },
            title = { Text(stringResource(R.string.dialog_reconstruction_complete)) },
            text = { Text(stringResource(R.string.dialog_reconstruction_message)) },
            confirmButton = {
                TextButton(onClick = { 
                    viewModel.clearRestartRequest()
                    (context as? android.app.Activity)?.finishAffinity()
                }) { Text(stringResource(R.string.btn_ok_please)) }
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
