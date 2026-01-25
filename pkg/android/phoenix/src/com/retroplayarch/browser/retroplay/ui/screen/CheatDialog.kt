package com.retroplayarch.browser.retroplay.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retroplayarch.browser.retroplay.cheat.CheatManager
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheatDialog(
    systemName: String,
    gameName: String,
    onDismiss: () -> Unit,
    viewModel: CheatViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.initialize(context, systemName, gameName)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("FERMER") }
        },
        title = {
            Column {
                Text("🛡️ Codes de Triche", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(gameName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(450.dp)) {
                // --- NEW: Search Bar ---
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = { viewModel.search(it) },
                    placeholder = { Text("Rechercher un code...") },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    colors = TextFieldDefaults.outlinedTextFieldColors(
                        unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                    )
                )

                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                        Text("BIBLIOTHÈQUE", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) {
                        Text("MES CODES", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (uiState.isLoading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    when (selectedTab) {
                        0 -> ReferenceCheatTab(uiState, viewModel)
                        1 -> UserCheatTab(uiState, viewModel, onAddClick = { showAddDialog = true })
                    }
                }
            }
        }
    )

    if (showAddDialog) {
        AddCheatDialog(
            onConfirm = { desc, code -> 
                viewModel.addCustomCheat(context, desc, code)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }
}

@Composable
fun ReferenceCheatTab(uiState: CheatUiState, viewModel: CheatViewModel) {
    val context = LocalContext.current
    
    Column {
        if (uiState.referenceCheats.isEmpty() && uiState.availableVariants.isNotEmpty()) {
            Text(
                "Aucun fichier actif. Choisissez un fichier dans la base de données RetroArch :",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            LazyColumn {
                items(uiState.availableVariants) { variant ->
                    OutlinedCard(
                        onClick = { viewModel.installVariant(context, variant) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Text(variant.nameWithoutExtension, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        } else if (uiState.referenceCheats.isEmpty() || (uiState.searchQuery.isNotEmpty() && uiState.filteredReference.isEmpty())) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (uiState.searchQuery.isEmpty()) "Aucun code trouvé pour ce système." else "Aucun résultat pour \"${uiState.searchQuery}\"", 
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(uiState.filteredReference) { cheat ->
                    CheatRow(cheat, onToggle = { viewModel.toggleCheat(context, cheat) })
                }
            }
        }
    }
}

@Composable
fun UserCheatTab(uiState: CheatUiState, viewModel: CheatViewModel, onAddClick: () -> Unit) {
    val context = LocalContext.current
    
    Column {
        Button(
            onClick = onAddClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("NOUVEAU CODE")
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (uiState.userCheats.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Tes propres codes apparaîtront ici.", style = MaterialTheme.typography.bodySmall)
            }
        } else if (uiState.searchQuery.isNotEmpty() && uiState.filteredUser.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Aucun résultat pour \"${uiState.searchQuery}\"", style = MaterialTheme.typography.bodySmall)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(uiState.filteredUser) { cheat ->
                    CheatRow(
                        cheat, 
                        onToggle = { viewModel.toggleCheat(context, cheat) },
                        onDelete = { viewModel.deleteUserCheat(context, cheat.index) }
                    )
                }
            }
        }
    }
}

@Composable
fun CheatRow(
    cheat: CheatManager.Cheat,
    onToggle: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(12.dp),
        onClick = onToggle
    ) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(cheat.description, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                Text(cheat.code, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                }
            }
            
            Switch(checked = cheat.enabled, onCheckedChange = { onToggle() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCheatDialog(onConfirm: (String, String) -> Unit, onDismiss: () -> Unit) {
    var description by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajouter un Code") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    placeholder = { Text("ex: Munitions Infinies") },
                    modifier = Modifier.fillMaxWidth()
                )
                TextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Code") },
                    placeholder = { Text("ex: 800F8BAA 0064") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if(description.isNotEmpty() && code.isNotEmpty()) onConfirm(description, code) },
                enabled = description.isNotEmpty() && code.isNotEmpty()
            ) {
                Text("AJOUTER")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ANNULER") }
        }
    )
}
