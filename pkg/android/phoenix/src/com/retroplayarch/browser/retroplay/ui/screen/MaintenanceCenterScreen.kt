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
import androidx.compose.ui.res.stringResource
import com.retroplayarch.R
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
                    title = { Text(stringResource(R.string.maintenance_center)) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back))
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
                        title = stringResource(R.string.maintenance_repair_regions_title),
                        description = stringResource(R.string.maintenance_repair_regions_desc),
                        icon = Icons.Default.Language,
                        buttonText = stringResource(R.string.maintenance_repair_regions_btn),
                        onAction = { viewModel.repairRegionsGlobal(context) }
                    )
                }

                item {
                    MaintenanceCard(
                        title = stringResource(R.string.maintenance_reconcile_media_title),
                        description = stringResource(R.string.maintenance_reconcile_media_desc),
                        icon = Icons.Default.Collections,
                        buttonText = stringResource(R.string.maintenance_reconcile_media_btn),
                        onAction = { viewModel.reconcileAllMedia(context) }
                    )
                }

                item {
                    MaintenanceCard(
                        title = stringResource(R.string.maintenance_find_duplicates_title),
                        description = stringResource(R.string.maintenance_find_duplicates_desc),
                        icon = Icons.Default.Compare,
                        buttonText = stringResource(R.string.maintenance_find_duplicates_btn),
                        onAction = { viewModel.findDuplicates(context) }
                    )
                }

                item {
                    MaintenanceCard(
                        title = stringResource(R.string.maintenance_sync_lpl_title),
                        description = stringResource(R.string.maintenance_sync_lpl_desc),
                        icon = Icons.Default.Sync,
                        buttonText = stringResource(R.string.maintenance_sync_lpl_btn),
                        onAction = { viewModel.syncAllPlaylists(context) }
                    )
                }

                item {
                    MaintenanceCard(
                        title = stringResource(R.string.maintenance_import_lpl_title),
                        description = stringResource(R.string.maintenance_import_lpl_desc),
                        icon = Icons.Default.Download,
                        buttonText = stringResource(R.string.maintenance_import_lpl_btn),
                        onAction = { viewModel.forceSyncDatabase() }
                    )
                }

                item {
                    MaintenanceCard(
                        title = stringResource(R.string.maintenance_calc_md5_title),
                        description = stringResource(R.string.maintenance_calc_md5_desc),
                        icon = Icons.Default.Bolt,
                        buttonText = stringResource(R.string.maintenance_calc_md5_btn),
                        onAction = { viewModel.calculateMissingMd5s(context) }
                    )
                }

                item {
                    MaintenanceCard(
                        title = stringResource(R.string.maintenance_optimize_db_title),
                        description = stringResource(R.string.maintenance_optimize_db_desc),
                        icon = Icons.Default.Speed,
                        buttonText = stringResource(R.string.maintenance_optimize_db_btn),
                        onAction = { viewModel.optimizeDatabase(context) }
                    )
                }

                item {
                    MaintenanceCard(
                        title = stringResource(R.string.maintenance_remove_orphans_title),
                        description = stringResource(R.string.maintenance_remove_orphans_desc),
                        icon = Icons.Default.DeleteSweep,
                        buttonText = stringResource(R.string.maintenance_remove_orphans_btn),
                        onAction = { viewModel.removeOrphans() }
                    )
                }

                item {
                    MaintenanceCard(
                        title = stringResource(R.string.maintenance_clean_media_title),
                        description = stringResource(R.string.maintenance_clean_media_desc),
                        icon = Icons.Default.DeleteSweep,
                        buttonText = stringResource(R.string.maintenance_clean_media_btn),
                        onAction = { viewModel.cleanOrphanedMedia(context) }
                    )
                }
            }
        }

        // Progress Overlay
        if (uiState.isProcessing) {
            AlertDialog(
                onDismissRequest = { },
                title = { Text(stringResource(R.string.maintenance_operation_in_progress)) },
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
