package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.retroplayarch.R
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.retroplayarch.browser.retroplay.save.SaveHelper
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveBrowserDialog(
    gamePath: String,
    gameTitle: String,
    coreFileName: String,
    onDismiss: () -> Unit,
    viewModel: SaveBrowserViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.initialize(context, gamePath, coreFileName)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_close)) }
        },
        title = {
            Column {
                Text(stringResource(R.string.dialog_saves_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(gameTitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(420.dp)) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                        Text(stringResource(R.string.tab_game), modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) {
                        Text(stringResource(R.string.tab_explorer), modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (uiState.isLoading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    when (selectedTab) {
                        0 -> GameSpecificTab(uiState, viewModel)
                        1 -> ExplorerTab(uiState, viewModel)
                    }
                }
            }
        }
    )
}

@Composable
fun GameSpecificTab(uiState: SaveBrowserUiState, viewModel: SaveBrowserViewModel) {
    val context = LocalContext.current
    
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (uiState.gameStates.isEmpty() && uiState.gameSaves.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.msg_no_saves), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        items(uiState.gameStates) { state ->
            FileItemRow(
                name = state.slotString,
                details = "${state.directoryLabel}",
                date = state.date,
                image = state.screenshotPath,
                onDelete = { viewModel.deleteFile(context, state.file) },
                onBackup = { viewModel.createBackup(state.file) }
            )
        }

        items(uiState.gameSaves) { save ->
            FileItemRow(
                name = save.file.name,
                details = stringResource(R.string.label_sram_save),
                date = save.date,
                icon = Icons.Default.Description,
                onDelete = { viewModel.deleteFile(context, save.file) },
                onBackup = { viewModel.createBackup(save.file) }
            )
        }
    }
}

@Composable
fun ExplorerTab(uiState: SaveBrowserUiState, viewModel: SaveBrowserViewModel) {
    val context = LocalContext.current
    
    Column {
        // Breadcrumb / Up
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            IconButton(
                onClick = { viewModel.navigateUp(context) },
                enabled = uiState.currentPath?.absolutePath != uiState.rootPath?.absolutePath
            ) {
                Icon(Icons.Default.ArrowUpward, contentDescription = "Up")
            }
            Text(
                uiState.currentPath?.name ?: "...",
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(uiState.currentFolderItems) { item ->
                val icon = when (item.type) {
                    SaveHelper.ItemType.FOLDER -> Icons.Default.Folder
                    SaveHelper.ItemType.STATE -> Icons.Default.Save
                    else -> Icons.Default.Description
                }
                
                FileItemRow(
                    name = item.name,
                    details = if (item.isDirectory) stringResource(R.string.label_folder) else stringResource(R.string.label_file),
                    date = item.date,
                    icon = icon,
                    onClick = if (item.isDirectory) { { viewModel.loadDirectory(context, item.file) } } else null,
                    onDelete = if (!item.isDirectory) { { viewModel.deleteFile(context, item.file) } } else null,
                    onBackup = if (!item.isDirectory) { { viewModel.createBackup(item.file) } } else null
                )
            }
        }
    }
}

@Composable
fun FileItemRow(
    name: String,
    details: String,
    date: Long,
    image: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onBackup: (() -> Unit)? = null
) {
    val dateFormat = remember { SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault()) }
    
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        shape = RoundedCornerShape(12.dp),
        onClick = onClick ?: {}
    ) {
        Row(
            modifier = Modifier.padding(8.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (image != null) {
                Card(modifier = Modifier.size(60.dp, 40.dp), shape = RoundedCornerShape(4.dp)) {
                    AsyncImage(
                        model = image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(40.dp).padding(8.dp), tint = MaterialTheme.colorScheme.primary)
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$details • ${dateFormat.format(Date(date))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (onBackup != null) {
                IconButton(onClick = onBackup) {
                    Icon(Icons.Default.Backup, contentDescription = stringResource(R.string.btn_backup), modifier = Modifier.size(20.dp))
                }
            }

            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
