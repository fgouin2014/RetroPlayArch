package com.retroplayarch.browser.retroplay.ui.dialog

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.retroplayarch.browser.retroplay.PlaylistManager

@Composable
fun ReconcileDialog(
    onDismiss: () -> Unit,
    onReconcile: (String?) -> Unit
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var selectedSystem by remember { mutableStateOf<String?>(null) }
    
    // Load systems from DB
    val systems = remember {
        val db = com.retroplayarch.browser.retroplay.db.GameDatabase.getDatabase(context)
        // We run this on a background thread in a real app, but for a simple list it's okay for now
        // or we use a ViewModel. Let's keep it simple for the dialog.
        runBlocking { db.gameDao().getDistinctSystems() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Réconciliation des Médias") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Associer vos images locales (.png) aux jeux de la base de données sans re-télécharger.")
                
                Box {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val displayName = when (selectedSystem) {
                            null -> "All"
                            "ALL_CONSOLES" -> "All Consoles"
                            "ALL_ARCADES" -> "All Arcade"
                            else -> selectedSystem
                        }
                        Text(displayName ?: "")
                    }
                    
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("All") },
                            onClick = {
                                selectedSystem = null
                                expanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("All Consoles") },
                            onClick = {
                                selectedSystem = "ALL_CONSOLES"
                                expanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("All Arcade") },
                            onClick = {
                                selectedSystem = "ALL_ARCADES"
                                expanded = false
                            }
                        )

                        val consoles = systems.filter { id ->
                            val info = PlaylistManager.identifySystemFromPath(id)
                            info?.isArcade == false || (id == "Nintendo - Nintendo Entertainment System")
                        }.sorted()

                        val arcades = systems.filter { id ->
                            val info = PlaylistManager.identifySystemFromPath(id)
                            info?.isArcade == true
                        }.sorted()

                        if (consoles.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                "CONSOLES", 
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                            consoles.forEach { id ->
                                DropdownMenuItem(
                                    text = { Text(id, fontWeight = if (id == selectedSystem) FontWeight.Bold else FontWeight.Normal) },
                                    onClick = {
                                        selectedSystem = id
                                        expanded = false
                                    }
                                )
                            }
                        }

                        if (arcades.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                "ARCADE", 
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                            arcades.forEach { id ->
                                DropdownMenuItem(
                                    text = { Text(id, fontWeight = if (id == selectedSystem) FontWeight.Bold else FontWeight.Normal) },
                                    onClick = {
                                        selectedSystem = id
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { 
                onReconcile(selectedSystem)
                onDismiss()
            }) {
                Text("Démarrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        }
    )
}

// Helper for quick blocking call in Compose (Not ideal but works for small DB queries in dialogs)
private fun <T> runBlocking(block: suspend () -> T): T = kotlinx.coroutines.runBlocking { block() }
