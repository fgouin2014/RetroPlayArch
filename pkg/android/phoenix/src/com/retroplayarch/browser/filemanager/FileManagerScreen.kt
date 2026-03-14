package com.retroplayarch.browser.filemanager

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import java.io.File
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retroplayarch.R
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileManagerScreen(
    viewModel: FileManagerViewModel = viewModel(),
    onBackClick: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val isSelectionMode = uiState.selectedFiles.isNotEmpty()
    
    val currentPath = if (uiState.selectedTab == 0) uiState.currentPathInternal else uiState.currentPathExternal
    val displayPath = currentPath.absolutePath.replace(viewModel.getInternalRoot().parent ?: "", "")
    
    var showRenameDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("") }
    var showOverflowMenu by remember { mutableStateOf(false) }
    
    // Error Handling
    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show()
            viewModel.clearError()
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(if (isSelectionMode) "${uiState.selectedFiles.size} Sélectionnés" else "Explorateur", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            if (!isSelectionMode) {
                                Text(displayPath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = if (isSelectionMode) { { viewModel.exitSelection() } } else onBackClick) {
                            Icon(if (isSelectionMode) Icons.Default.MoreVert else Icons.Default.ArrowBack, contentDescription = "Retour")
                        }
                    },
                    actions = {
                        if (isSelectionMode) {
                            Box {
                                IconButton(onClick = { showOverflowMenu = true }) {
                                    Icon(imageVector = Icons.Default.MoreVert, contentDescription = "Plus d'actions")
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false }
                                ) {
                                    if (uiState.selectedFiles.size == 1) {
                                        DropdownMenuItem(
                                            text = { Text("Renommer") },
                                            onClick = {
                                                showOverflowMenu = false
                                                newFileName = uiState.selectedFiles.first().name
                                                showRenameDialog = true
                                            },
                                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Copier") },
                                        onClick = {
                                            showOverflowMenu = false
                                            viewModel.copySelected()
                                        },
                                        leadingIcon = { Icon(painterResource(R.drawable.ic_content_copy_24), contentDescription = null) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Couper") },
                                        onClick = {
                                            showOverflowMenu = false
                                            viewModel.cutSelected()
                                        },
                                        leadingIcon = { Icon(painterResource(R.drawable.ic_content_cut_24), contentDescription = null) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Supprimer") },
                                        onClick = {
                                            showOverflowMenu = false
                                            viewModel.deleteSelected()
                                        },
                                        leadingIcon = { Icon(painterResource(R.drawable.ic_delete_24), contentDescription = null, tint = Color(0xFFFF5252)) }
                                    )
                                }
                            }
                        } else {
                            if (uiState.clipboardHasContent) {
                                IconButton(onClick = { viewModel.paste() }) {
                                    Icon(painter = painterResource(id = R.drawable.ic_content_paste_24), contentDescription = "Coller", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                )

                TabRow(selectedTabIndex = uiState.selectedTab) {
                    Tab(selected = uiState.selectedTab == 0, onClick = { viewModel.setTab(0) }, text = { Text("Interne") })
                    Tab(selected = uiState.selectedTab == 1, onClick = { viewModel.setTab(1) }, text = { Text("Externe") })
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (uiState.files.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Dossier vide", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (!viewModel.isRoot()) {
                        item {
                            FileItemRow(
                                item = FileItem(
                                    file = File(currentPath.parent ?: ""),
                                    isDirectory = true,
                                    name = "..",
                                    date = 0,
                                    size = 0
                                ),
                                isSelected = false,
                                onItemClick = { viewModel.navigateUp() },
                                onLongClick = {}
                            )
                        }
                    }
                    items(uiState.files) { item ->
                        FileItemRow(
                            item = item,
                            isSelected = uiState.selectedFiles.contains(item.file),
                            onItemClick = {
                                if (isSelectionMode) {
                                    viewModel.toggleSelection(item.file)
                                } else {
                                    if (item.isDirectory) {
                                        viewModel.navigateTo(item.file)
                                    } else {
                                        FileShareHelper.openFile(context, item.file)
                                    }
                                }
                            },
                            onLongClick = {
                                viewModel.toggleSelection(item.file)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Renommer") },
            text = {
                OutlinedTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    label = { Text("Nouveau nom") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { 
                    if (newFileName.isNotBlank()) {
                        viewModel.renameSelected(newFileName)
                        showRenameDialog = false
                    }
                }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemRow(
    item: FileItem,
    isSelected: Boolean,
    onItemClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    
    Surface(
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onItemClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val iconRes = when {
                item.isDirectory -> R.drawable.ic_folder_open_24
                item.file.extension.lowercase() in listOf("jpg", "jpeg", "png", "webp") -> R.drawable.ic_image_24
                item.file.extension.lowercase() in listOf("mp4", "mkv", "avi") -> R.drawable.ic_movie_24
                else -> R.drawable.ic_list_24
            }

            Box(contentAlignment = Alignment.BottomEnd) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = if (item.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp).background(Color.White, RoundedCornerShape(8.dp))
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row {
                    Text(
                        text = dateFormatter.format(Date(item.date)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!item.isDirectory) {
                        Text(
                            text = " • ${formatSize(item.size)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun formatSize(size: Long): String {
    return when {
        size < 1024 -> "$size B"
        size < 1024 * 1024 -> "${size / 1024} KB"
        else -> String.format("%.2f MB", size / (1024.0 * 1024.0))
    }
}
