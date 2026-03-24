package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.CoreInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DbInspectorEditDialog(
    game: GameItem,
    availableCores: List<CoreInfo>,
    context: android.content.Context,
    onDismiss: () -> Unit,
    onConfirm: (GameItem) -> Unit,
    onScrap: (GameItem) -> Unit
) {
    var title by remember { mutableStateOf(game.displayTitle) }
    // ... (rest of state)
    var developer by remember { mutableStateOf(game.developer) }
    var publisher by remember { mutableStateOf(game.publisher) }
    var genre by remember { mutableStateOf(game.genre) }
    var released by remember { mutableStateOf(game.releaseyear.toString()) }
    var players by remember { mutableStateOf(game.users) }
    var description by remember { mutableStateOf(game.description) }
    var arcadeButtons by remember { mutableStateOf(game.arcadeButtons.toString()) }
    var selectedCoreName by remember { mutableStateOf(game.coreName) }
    var selectedCorePath by remember { mutableStateOf(game.corePath) }
    var coreDropdownExpanded by remember { mutableStateOf(false) }
    
    // REGION FIELDS (PHOENIX V36)
    var region by remember { mutableStateOf(game.region) }
    var regions by remember { mutableStateOf(game.regions) }

    LaunchedEffect(game) {
        title = game.displayTitle
        developer = game.developer
        publisher = game.publisher
        genre = game.genre
        released = game.releaseyear.toString()
        players = game.users
        description = game.description
        arcadeButtons = game.arcadeButtons.toString()
        selectedCoreName = game.coreName
        selectedCorePath = game.corePath
        region = game.region
        regions = game.regions
    }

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
                // ... (Header)
                Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Éditeur Avancé (Inspector)",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onScrap(game) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Scrap Metadata", tint = MaterialTheme.colorScheme.tertiary)
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Titre") },
                    modifier = Modifier.fillMaxWidth()
                )

                // Core Dropdown
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedCoreName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Core (Émulateur)") },
                        trailingIcon = {
                            Icon(Icons.Default.ArrowDropDown, "Select Core", Modifier.clickable { coreDropdownExpanded = true })
                        },
                        modifier = Modifier.fillMaxWidth().clickable { coreDropdownExpanded = true }
                    )
                    DropdownMenu(
                        expanded = coreDropdownExpanded,
                        onDismissRequest = { coreDropdownExpanded = false }
                    ) {
                        availableCores.forEach { core ->
                            DropdownMenuItem(
                                text = { Text(core.displayName) },
                                onClick = {
                                    selectedCoreName = core.id
                                    // Construct valid .so path using findCorePath (or fallback if new download pending)
                                    selectedCorePath = com.retroplayarch.browser.retroplay.CoreDownloader.findCorePath(context, core.id) 
                                        ?: "${com.retroplayarch.browser.retroplay.CoreDownloader.getCoresPath(context)}/${core.id}_libretro_android.so"
                                    coreDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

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
                        value = region,
                        onValueChange = { region = it },
                        label = { Text("Région (Simple)") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = regions,
                        onValueChange = { regions = it },
                        label = { Text("Régions (Tags Multi)") },
                        modifier = Modifier.weight(1f)
                    )
                }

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
                                coreName = selectedCoreName,
                                corePath = selectedCorePath,
                                region = region,
                                regions = regions,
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
