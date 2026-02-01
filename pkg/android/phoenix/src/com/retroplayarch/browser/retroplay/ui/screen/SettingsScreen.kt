package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.foundation.clickable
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
import com.retroplayarch.browser.retroplay.DirectoryPickerDialog
import com.retroplayarch.browser.retroplay.PlaylistManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = viewModel(),
    onBackClick: () -> Unit = {},
    onNavigateToCores: () -> Unit = {},
    onNavigateToFileManager: () -> Unit = {},
    onNavigateToUpdater: () -> Unit = {},
    onNavigate: (Class<*>) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showThemeDialog by remember { mutableStateOf(false) }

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
                    title = "Scanner la Bibliothèque",
                    status = "Rechercher des jeux sur le stockage",
                    iconRes = R.drawable.ic_storage_24,
                    onClick = {
                        val defaultPath = "/storage/emulated/0/GameLibrary-Data/roms"
                        val prefs = context.getSharedPreferences("retroplay", android.content.Context.MODE_PRIVATE)
                        val lastPath = prefs.getString("last_scan_path", defaultPath) ?: defaultPath
                        
                        DirectoryPickerDialog(context, lastPath) { selectedFile ->
                            prefs.edit().putString("last_scan_path", selectedFile.absolutePath).apply()
                            viewModel.startScan(selectedFile)
                        }.showDialog()
                    }
                )
            }
            item {
                SettingsCard(
                    title = "Réparer les Playlists",
                    status = "Corriger les chemins et entrées invalides",
                    iconRes = R.drawable.ic_build_24,
                    onClick = {
                        DirectoryPickerDialog(context, uiState.romsDir) { selectedFile ->
                            viewModel.startRepair(selectedFile)
                        }.showDialog()
                    }
                )
            }
            item {
                SettingsCard(
                    title = "Répertoire des Playlists",
                    status = uiState.playlistDir,
                    iconRes = R.drawable.ic_list_24,
                    onClick = {
                        DirectoryPickerDialog(context, uiState.playlistDir) { selectedFile ->
                            viewModel.updateConfigValue("playlist_directory", selectedFile.absolutePath)
                        }.showDialog()
                    }
                )
            }
            item {
                SettingsCard(
                    title = "Répertoire des Miniatures",
                    status = uiState.thumbnailsDir,
                    iconRes = R.drawable.ic_image_24,
                    onClick = {
                        DirectoryPickerDialog(context, uiState.thumbnailsDir) { selectedFile ->
                            viewModel.updateConfigValue("thumbnails_directory", selectedFile.absolutePath)
                        }.showDialog()
                    }
                )
            }
            item {
                SettingsCard(
                    title = "Répertoire des ROMs",
                    status = uiState.romsDir,
                    iconRes = R.drawable.ic_games_24,
                    onClick = {
                        DirectoryPickerDialog(context, uiState.romsDir) { selectedFile ->
                            viewModel.updateRomsDir(selectedFile.absolutePath)
                        }.showDialog()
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
                        val result = viewModel.dumpConfig()
                        android.app.AlertDialog.Builder(context)
                            .setTitle("Config Dump")
                            .setMessage(result)
                            .setPositiveButton("OK", null)
                            .show()
                    }
                )
            }
        }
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
                sb.append("Jeux trouvés : ${result.addedGames}\n")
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
