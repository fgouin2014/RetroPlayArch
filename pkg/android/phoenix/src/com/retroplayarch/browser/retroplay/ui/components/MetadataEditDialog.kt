package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.retroplayarch.browser.retroplay.GameItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetadataEditDialog(
    game: GameItem,
    onDismiss: () -> Unit,
    onConfirm: (GameItem) -> Unit,
    onScrape: () -> Unit
) {
    var title by remember(game) { mutableStateOf(game.name) }
    var developer by remember(game) { mutableStateOf(game.developer) }
    var publisher by remember(game) { mutableStateOf(game.publisher) }
    var genre by remember(game) { mutableStateOf(game.genre) }
    var released by remember(game) { mutableStateOf(game.releaseyear.toString()) }
    var players by remember(game) { mutableStateOf(game.users) }
    var description by remember(game) { mutableStateOf(game.description) }
    var arcadeButtons by remember(game) { mutableStateOf(game.arcadeButtons.toString()) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Éditer les Métadonnées",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Titre") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = developer,
                    onValueChange = { developer = it },
                    label = { Text("Développeur") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = publisher,
                    onValueChange = { publisher = it },
                    label = { Text("Éditeur") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = genre,
                        onValueChange = { genre = it },
                        label = { Text("Genre") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = released,
                        onValueChange = { released = it },
                        label = { Text("Année") },
                        modifier = Modifier.weight(0.6f)
                    )
                }

                OutlinedTextField(
                    value = players,
                    onValueChange = { players = it },
                    label = { Text("Joueurs") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = arcadeButtons,
                    onValueChange = { if (it.all { char -> char.isDigit() }) arcadeButtons = it },
                    label = { Text("Boutons Arcade (Nombre)") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    // ENRICH BUTTON
                    TextButton(
                        onClick = { 
                            onScrape()
                            // Do NOT dismiss, wait for enrichment result to update fields
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.tertiary)
                    ) {
                        Text("ENRICHIR")
                    }
                    
                    Spacer(Modifier.weight(1f)) // Push Cancel/Save to right
                    
                    TextButton(onClick = onDismiss) {
                        Text("Annuler")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onConfirm(game.copy(
                                name = title,
                                developer = developer,
                                publisher = publisher,
                                genre = genre,
                                releaseyear = released.toIntOrNull() ?: 0,
                                users = players,
                                description = description,
                                arcadeButtons = arcadeButtons.toIntOrNull() ?: 0,
                                isUserModified = true
                            ))
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Enregistrer")
                    }
                }
            }
        }
    }
}
