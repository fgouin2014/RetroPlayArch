package com.retroplayarch.browser.retroplay.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.retroplayarch.browser.retroplay.GameItem
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetadataEditOverlay(
    game: GameItem,
    onDismiss: () -> Unit,
    onConfirm: (GameItem) -> Unit,
    onSearch: suspend (String, String) -> List<Map<String, String>>,
    onAuto: suspend () -> Map<String, String>?
) {
    var title by remember(game) { mutableStateOf(game.displayTitle) }
    var developer by remember(game) { mutableStateOf(game.developer) }
    var publisher by remember(game) { mutableStateOf(game.publisher) }
    var genre by remember(game) { mutableStateOf(game.genre) }
    var released by remember(game) { mutableStateOf(if (game.releaseyear > 0) game.releaseyear.toString() else "") }
    var players by remember(game) { mutableStateOf(game.users) }
    var description by remember(game) { mutableStateOf(game.description) }
    var arcadeButtons by remember(game) { mutableStateOf(if (game.arcadeButtons > 0) game.arcadeButtons.toString() else "") }
    var type by remember(game) { mutableStateOf(game.systemCategory) }

    val scope = rememberCoroutineScope()
    var isAutoLoading by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }

    // Intercept back button to dismiss overlay
    BackHandler(onBack = onDismiss)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Default.Edit, 
                    contentDescription = null, 
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Éditeur de Métadonnées",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                )
                
                if (isAutoLoading) {
                    Spacer(Modifier.weight(1f))
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }

            // Scrollable content
            Column(
                modifier = Modifier
                    .weight(1f) 
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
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

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    value = type,
                    onValueChange = { type = it },
                    label = { Text("Type (CONSOLE, ARCADE_MAME, ...)") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5
                )
            }

            // Bottom Action Bar
            Surface(
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // PHOENIX: Auto-Enrich
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                isAutoLoading = true
                                val result = onAuto()
                                if (result != null) {
                                    title = result["name"] ?: title
                                    developer = result["developer"] ?: developer
                                    publisher = result["publisher"] ?: publisher
                                    genre = result["genre"] ?: genre
                                    released = result["releaseDate"] ?: released
                                    players = result["players"] ?: players
                                    description = result["description"] ?: description
                                }
                                isAutoLoading = false
                            }
                        },
                        enabled = !isAutoLoading,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("AUTO")
                    }

                    // PHOENIX: Search Online
                    FilledTonalButton(
                        onClick = { showSearchDialog = true },
                        enabled = !isAutoLoading,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("WEB")
                    }
                    
                    Spacer(Modifier.weight(1f))
                    
                    // SAVE BUTTON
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
                                systemCategory = type,
                                isUserModified = true
                            ))
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("ENREGISTRER")
                    }
                }
            }
        }
    }

    if (showSearchDialog) {
        SearchMetadataDialog(
            initialQuery = title,
            systemName = game.system,
            onSearch = onSearch,
            onSelect = { result ->
                title = result["name"] ?: title
                developer = result["developer"] ?: developer
                publisher = result["publisher"] ?: publisher
                genre = result["genre"] ?: genre
                released = result["releaseDate"] ?: released
                players = result["players"] ?: players
                description = result["description"] ?: description
                showSearchDialog = false
            },
            onDismiss = { showSearchDialog = false }
        )
    }
}
