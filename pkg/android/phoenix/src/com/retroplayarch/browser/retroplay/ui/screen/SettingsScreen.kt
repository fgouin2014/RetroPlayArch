package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.foundation.clickable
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
import com.retroplayarch.browser.retroplay.ui.dialog.MetadataEnrichmentDialog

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
    
    // Directory Picker State
    var showDirectoryPicker by remember { mutableStateOf(false) }
    var pickerInitialPath by remember { mutableStateOf<String?>(null) }
    var onDirectorySelected by remember { mutableStateOf<((File) -> Unit)?>(null) }
    
    // LPL Decoupling Dialogs (Phase 43.3)
    var showRomDiscoveryDialog by remember { mutableStateOf(false) }
    var showMetadataEnrichmentDialog by remember { mutableStateOf(false) }
    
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

    Scaffold(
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

            // --- LIBRARY & PATHS ---
            item { SettingsHeader("Bibliothèque & Chemins") }
            item {
                SettingsCard(
                    title = "Scan Consoles",
                    status = "Scanner uniquement les consoles (SNES, etc.)",
                    iconRes = R.drawable.ic_gamepad_24,
                    onClick = {
                        val defaultPath = "/storage/emulated/0/GameLibrary-Data/roms"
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
            }
            item {
                SettingsCard(
                    title = "Scan Arcades",
                    status = "Scanner MAME, FBNeo, CPS, etc.",
                    iconRes = R.drawable.ic_games_24,
                    onClick = {
                        val defaultPath = "/storage/emulated/0/GameLibrary-Data/roms"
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
            }
            item {
                SettingsCard(
                    title = "Scan Complet (Tout)",
                    status = "Scanner toute la bibliothèque",
                    iconRes = R.drawable.ic_storage_24,
                    onClick = {
                        val defaultPath = "/storage/emulated/0/GameLibrary-Data/roms"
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
            }
            item {
                SettingsCard(
                    title = "Réparer les Playlists",
                    status = "Corriger les chemins et entrées invalides",
                    iconRes = R.drawable.ic_build_24,
                    onClick = {
                        pickerInitialPath = uiState.romsDir
                        onDirectorySelected = { selectedFile ->
                            viewModel.startRepair(selectedFile)
                        }
                        showDirectoryPicker = true
                    }
                )
            }
            
            // LPL Decoupling - Phase 43.3: Modular Scanner UI
            item {
                SettingsCard(
                    title = "Découvrir les ROMs",
                    status = "Scanner un répertoire pour de nouveaux ROM files",
                    iconRes = R.drawable.ic_search_24,
                    onClick = { showRomDiscoveryDialog = true }
                )
            }
            item {
                SettingsCard(
                    title = "Enrichir les Métadonnées",
                    status = "Ajouter metadata RDB/OpenVGDB aux ROMs découverts",
                    iconRes = R.drawable.ic_sync_24,
                    onClick = { showMetadataEnrichmentDialog = true }
                )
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

            // --- TROUBLESHOOTING ---
            item { SettingsHeader("Dépannage") }
            item {
                SettingsCard(
                    title = "Export Config Dump",
                    status = "Sauvegarder retroarch.cfg pour debug",
                    iconRes = R.drawable.ic_code_24,
                    onClick = {
                        showConfigDump = viewModel.dumpConfig()
                    }
                )
            }
            item {
                SettingsCard(
                    title = "Synchroniser la Base de Données",
                    status = "Forcer la mise à jour des métadonnées (Boutons Arcade, etc.)",
                    iconRes = R.drawable.ic_sync_24,
                    onClick = { viewModel.forceSyncDatabase() }
                )
            }
            item {
                SettingsCard(
                    title = "Inspecter la Base de Données",
                    status = "Vue technique de la collection (Room/SQLite)",
                    iconRes = R.drawable.ic_storage_24,
                    onClick = onNavigateToDbExplorer
                )
            }
            item {
                SettingsCard(
                    title = "Exporter la Base de Données Room",
                    status = "Dump externe vers /retroplayarch/backups",
                    iconRes = R.drawable.ic_save_24,
                    onClick = { viewModel.dumpDatabase() }
                )
            }
            item {
                SettingsCard(
                    title = "Master Reset (Reconstruction)",
                    status = "Wipe DB + Cache + Full Re-Sync (Irréversible)",
                    iconRes = R.drawable.ic_build_24,
                    onClick = { showFlushConfirm1 = true }
                )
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
                sb.append("Total des jeux identifiés : ${result.totalGames}\n")
                sb.append("Nouveaux jeux ajoutés : ${result.newGames}\n")
                sb.append("Playlists mises à jour : ${result.updatedPlaylists}\n")
                if (result.errors.isNotEmpty() || result.skippedFiles.isNotEmpty()) {
                    sb.append("\nProblèmes trouvés : ${result.errors.size + result.skippedFiles.size}")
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
                    Text(uiState.dumpMessage, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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
        MetadataEnrichmentDialog(
            onDismiss = { showMetadataEnrichmentDialog = false }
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
