package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retroplayarch.browser.retroplay.ui.theme.RetroPlayTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceCenterScreen(
    viewModel: SettingsViewModel = viewModel(),
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState(initial = SettingsUiState())

    RetroPlayTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Centre de Maintenance") },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Retour")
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
                item {
                    MaintenanceCard(
                        title = "🏷️ Réparer les Régions (Global)",
                        description = "Analyse tous les jeux de la bibliothèque pour extraire les régions (USA, Europe, etc.) des noms de fichiers.",
                        icon = Icons.Default.Language,
                        buttonText = "Lancer l'analyse",
                        onAction = { viewModel.repairRegionsGlobal(context) }
                    )
                }

                item {
                    MaintenanceCard(
                        title = "🖼️ Réconcilier les Médias",
                        description = "Recherche les images locales (Manuels, Boîtes) et recrée les liens dans la base de données si elles existent.",
                        icon = Icons.Default.Collections,
                        buttonText = "Synchroniser les médias",
                        onAction = { viewModel.reconcileAllMedia(context) }
                    )
                }

                item {
                    MaintenanceCard(
                        title = "🔍 Recherche de Doublons (MD5)",
                        description = "Identifie les jeux identiques ayant des noms de fichiers différents en comparant leurs signatures numériques.",
                        icon = Icons.Default.Compare,
                        buttonText = "Chercher les doublons",
                        onAction = { viewModel.findDuplicates(context) }
                    )
                }

                item {
                    MaintenanceCard(
                        title = "🔄 Synchroniser les Playlists (.lpl)",
                        description = "Exporte les données de Phoenix vers les fichiers de playlist RetroArch pour une compatibilité totale.",
                        icon = Icons.Default.Sync,
                        buttonText = "Exporter (Phoenix -> LPL)",
                        onAction = { viewModel.syncAllPlaylists(context) }
                    )
                }

                item {
                    MaintenanceCard(
                        title = "📥 Importer depuis RetroArch (.lpl)",
                        description = "Met à jour la base de données Phoenix en important les modifications effectuées dans les fichiers de playlist standard (.lpl).",
                        icon = Icons.Default.Download,
                        buttonText = "Importer (LPL -> Phoenix)",
                        onAction = { viewModel.forceSyncDatabase() }
                    )
                }

                item {
                    MaintenanceCard(
                        title = "⚡ Recalculer les MD5",
                        description = "Calcule les signatures numériques manquantes pour les jeux qui n'en ont pas encore. Requis pour le scraping.",
                        icon = Icons.Default.Bolt,
                        buttonText = "Calculer les MD5",
                        onAction = { viewModel.calculateMissingMd5s(context) }
                    )
                }

                item {
                    MaintenanceCard(
                        title = "🚀 Optimisation de la Base",
                        description = "Exécute une commande VACUUM pour compacter la base de données et améliorer les performances de navigation.",
                        icon = Icons.Default.Speed,
                        buttonText = "Optimiser (VACUUM)",
                        onAction = { viewModel.optimizeDatabase(context) }
                    )
                }

                item {
                    MaintenanceCard(
                        title = "🧹 Nettoyage de la Base (Orphelins)",
                        description = "Supprime les entrées de la bibliothèque Phoenix pour les jeux dont les fichiers ROM n'existent plus physiquement sur votre stockage.",
                        icon = Icons.Default.DeleteSweep,
                        buttonText = "Nettoyer la base",
                        onAction = { viewModel.removeOrphans() }
                    )
                }

                item {
                    MaintenanceCard(
                        title = "🗑️ Nettoyer les Médias Orphelins",
                        description = "Supprime les images dans vos dossiers de vignettes qui ne sont plus liées à aucun jeu présent dans votre bibliothèque.",
                        icon = Icons.Default.DeleteSweep,
                        buttonText = "Nettoyer les images",
                        onAction = { viewModel.cleanOrphanedMedia(context) }
                    )
                }
            }
        }

        // Progress Overlay
        if (uiState.isProcessing) {
            AlertDialog(
                onDismissRequest = { },
                title = { Text("Opération en cours") },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                        Text(uiState.processingMessage)
                        if (uiState.processingProgress > 0) {
                            LinearProgressIndicator(
                                progress = uiState.processingProgress,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            )
                        }
                    }
                },
                confirmButton = { }
            )
        }
    }
}

@Composable
fun MaintenanceCard(
    title: String,
    description: String,
    icon: ImageVector,
    buttonText: String,
    onAction: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAction,
                modifier = Modifier.align(Alignment.End),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(buttonText)
            }
        }
    }
}
