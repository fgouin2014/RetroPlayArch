package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retroplayarch.browser.retroplay.config.ConfigEditorViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigEditorScreen(
    filePath: String,
    onBackClick: () -> Unit,
    viewModel: ConfigEditorViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(filePath) {
        if (uiState.filePath != filePath) {
            viewModel.loadConfig(filePath)
        }
    }
    
    LaunchedEffect(uiState.saveSuccess) {
        if (uiState.saveSuccess) {
            scope.launch {
                snackbarHostState.showSnackbar("Configuration sauvegardée")
            }
            viewModel.clearSaveSuccess()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { 
                    Column {
                        Text("Éditeur de Config", style = MaterialTheme.typography.titleMedium)
                        Text(
                            java.io.File(filePath).name, 
                            style = MaterialTheme.typography.labelSmall, 
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, "Retour")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.saveConfig() }) {
                        Icon(Icons.Default.Save, "Sauvegarder")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, "Ajouter une clé")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            // Search Bar
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = { viewModel.updateSearch(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                placeholder = { Text("Rechercher une clé...") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true
            )

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (uiState.filteredEntries.isEmpty() && uiState.searchQuery.isEmpty()) {
                 // Empty State
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.Description, 
                            contentDescription = null, 
                            modifier = Modifier.size(64.dp), 
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=0.5f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Aucune configuration spécifique.", 
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Ajoutez une clé pour surcharger le global.", 
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(uiState.filteredEntries) { entry ->
                        ConfigEntryRow(
                            entry = entry,
                            onValueChange = { newValue -> viewModel.updateEntry(entry.key, newValue) }
                        )
                        Divider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                    }
                }
            }
        }
    }
    
    if (showAddDialog) {
        AddKeyDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { key, value ->
                viewModel.updateEntry(key, value)
                showAddDialog = false
            }
        )
    }
}

@Composable
fun AddKeyDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var key by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajouter une clé") },
        text = {
            Column {
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("Clé (ex: video_scale)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("Valeur") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (key.isNotEmpty()) onConfirm(key, value) },
                enabled = key.isNotEmpty()
            ) {
                Text("AJOUTER")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("ANNULER")
            }
        }
    )
}

@Composable
fun ConfigEntryRow(
    entry: ConfigEditorViewModel.ConfigEntry,
    onValueChange: (String) -> Unit
) {
    var showEditDialog by remember { mutableStateOf(false) }

    ListItem(
        headlineContent = { 
            Text(entry.key, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) 
        },
        supportingContent = { 
            Text(entry.value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) 
        },
        trailingContent = {
            if (entry.type == ConfigEditorViewModel.EntryType.BOOLEAN) {
                Switch(
                    checked = entry.value == "true",
                    onCheckedChange = { onValueChange(it.toString()) }
                )
            }
        },
        modifier = Modifier.clickable {
            if (entry.type != ConfigEditorViewModel.EntryType.BOOLEAN) {
                showEditDialog = true
            }
        }
    )

    if (showEditDialog) {
        EditValueDialog(
            entry = entry,
            onDismiss = { showEditDialog = false },
            onConfirm = { 
                onValueChange(it)
                showEditDialog = false
            }
        )
    }
}

@Composable
fun EditValueDialog(
    entry: ConfigEditorViewModel.ConfigEntry,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(entry.value) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modifier ${entry.key}") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        }
    )
}
