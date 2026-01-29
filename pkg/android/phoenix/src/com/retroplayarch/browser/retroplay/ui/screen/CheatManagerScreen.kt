package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retroplayarch.browser.retroplay.cheat.CheatManager

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CheatManagerScreen(
    viewModel: CheatViewModel = viewModel(),
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }

    // Theme (Reuse RetroPlayTheme structure if possible, but here we just use Material3 for the scaffold)
    Scaffold(
        topBar = {
            CheatTopBar(
                isSelectionMode = uiState.isSelectionMode,
                selectionCount = uiState.selectedIndices.size,
                searchQuery = uiState.searchQuery,
                onSearchChanged = { viewModel.search(it) },
                onCloseSelection = { viewModel.deselectAll() },
                onSelectAll = { viewModel.selectAll() },
                onDeleteSelected = { viewModel.batchDelete(context) },
                onEnableSelected = { viewModel.batchToggle(context, true) },
                onDisableSelected = { viewModel.batchToggle(context, false) },
                onBack = onNavigateBack,
                onAddClick = { showAddDialog = true }
            )
        },
        floatingActionButton = {
            if (!uiState.isSelectionMode) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Cheat", tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Section: User Cheats
                if (uiState.filteredUser.isNotEmpty()) {
                    item {
                        Text(
                            "My Cheats",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
                        )
                    }
                    items(uiState.filteredUser) { cheat ->
                        CheatRow(
                            cheat = cheat,
                            isSelected = uiState.selectedIndices.contains(cheat.index),
                            inSelectionMode = uiState.isSelectionMode,
                            onToggle = { viewModel.toggleCheat(context, cheat) },
                            onClick = {
                                if (uiState.isSelectionMode) {
                                    viewModel.toggleSelection(cheat.index)
                                } else {
                                    // TODO: Edit Dialog
                                }
                            },
                            onLongClick = { viewModel.toggleSelection(cheat.index) }
                        )
                    }
                }

                // Section: Reference Cheats
                if (uiState.filteredReference.isNotEmpty()) {
                    item {
                        Text(
                            "Reference (Read Only)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp)
                        )
                    }
                    items(uiState.filteredReference) { cheat ->
                         CheatRow(
                            cheat = cheat,
                            isSelected = uiState.selectedIndices.contains(cheat.index),
                            inSelectionMode = uiState.isSelectionMode,
                            onToggle = { viewModel.toggleCheat(context, cheat) },
                            onClick = {
                                if (uiState.isSelectionMode) {
                                    viewModel.toggleSelection(cheat.index)
                                }
                            },
                            onLongClick = { viewModel.toggleSelection(cheat.index) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddCheatDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { desc, code -> 
                viewModel.addCustomCheat(context, desc, code)
                showAddDialog = false
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CheatRow(
    cheat: CheatManager.Cheat,
    isSelected: Boolean,
    inSelectionMode: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val backgroundColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
    val borderColor = if (cheat.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(12.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Checkbox (Animated)
            AnimatedVisibility(
                visible = inSelectionMode,
                enter = expandHorizontally() + fadeIn(),
                exit = shrinkHorizontally() + fadeOut()
            ) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick() }
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cheat.description,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (cheat.code.isNotEmpty()) {
                    Text(
                        text = cheat.code,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            
            Spacer(modifier = Modifier.width(8.dp))
            
            Switch(
                checked = cheat.enabled,
                onCheckedChange = { onToggle() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheatTopBar(
    isSelectionMode: Boolean,
    selectionCount: Int,
    searchQuery: String,
    onSearchChanged: (String) -> Unit,
    onCloseSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onEnableSelected: () -> Unit,
    onDisableSelected: () -> Unit,
    onBack: () -> Unit,
    onAddClick: () -> Unit
) {
    if (isSelectionMode) {
        TopAppBar(
            title = { Text("$selectionCount Selected") },
            navigationIcon = {
                IconButton(onClick = onCloseSelection) {
                    Icon(Icons.Default.Close, contentDescription = "Close Selection")
                }
            },
            actions = {
                IconButton(onClick = onSelectAll) {
                    Icon(Icons.Default.SelectAll, contentDescription = "Select All")
                }
                IconButton(onClick = onEnableSelected) {
                    Icon(Icons.Default.Check, contentDescription = "Enable Selected")
                }
                IconButton(onClick = onDisableSelected) {
                    Icon(Icons.Default.Block, contentDescription = "Disable Selected")
                }
                IconButton(onClick = onDeleteSelected) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Selected", tint = MaterialTheme.colorScheme.error)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)
            )
        )
    } else {
        TopAppBar(
            title = { Text("Cheat Manager") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                // Expanded Search Bar? For now just an icon or inline if requested.
                // Keeping it simple for start
            },
             colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )
    }
}

@Composable
fun AddCheatDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var description by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add New Cheat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next
                    )
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Code (GameGenie/ProAction)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { 
                    if (description.isNotBlank() && code.isNotBlank()) {
                         onConfirm(description, code)
                    }
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
