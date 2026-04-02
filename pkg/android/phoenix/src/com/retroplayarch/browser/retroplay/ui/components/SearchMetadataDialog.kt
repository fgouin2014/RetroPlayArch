package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*

import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchMetadataDialog(
    initialQuery: String,
    systemName: String,
    isArcadeHint: Boolean = false,
    onSearch: suspend (String, String, Boolean) -> List<Map<String, String>>,
    onSelect: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf(initialQuery.trim()) }
    var results by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var isFilenameMode by remember { mutableStateOf(isArcadeHint) } // PHOENIX: Default to Filename mode for Arcade
    val scope = rememberCoroutineScope()


    // Auto-search on launch
    LaunchedEffect(Unit) {
        if (query.isNotEmpty() && !hasSearched) {
            isLoading = true
            hasSearched = true
            results = onSearch(query, systemName, isFilenameMode)
            isLoading = false
        }
    }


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
                    Icons.Default.Search, 
                    contentDescription = null, 
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Recherche ScreenScraper",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Nom du jeu") },
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        IconButton(onClick = {
                            scope.launch {
                                isLoading = true
                                hasSearched = true
                                results = onSearch(query, systemName, isFilenameMode)
                                isLoading = false
                            }
                        }) {
                            Icon(Icons.Default.Search, contentDescription = "Rechercher")
                        }
                    },

                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    supportingText = {
                        val hasSpaces = query.contains(" ")
                        Column {
                            Text(if (isFilenameMode) "Mode: Recherche par Nom de Fichier (romnom)" else "Mode: Recherche par Titre")
                            if (isFilenameMode && hasSpaces) {
                                Text(
                                    "Ceci ressemble à un titre. Activez le mode Titre pour les recherches partielles.",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilterChip(
                        selected = isFilenameMode,
                        onClick = { isFilenameMode = !isFilenameMode },
                        label = { Text("Rechercher par Fichier") },
                        leadingIcon = if (isFilenameMode) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null

                    )
                }


                Spacer(Modifier.height(16.dp))

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else if (hasSearched && results.isEmpty()) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.Info, 
                                contentDescription = null, 
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "Aucun résultat trouvé",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(16.dp))
                            if (!isFilenameMode) {
                                Button(onClick = {
                                    isFilenameMode = true
                                    scope.launch {
                                        isLoading = true
                                        results = onSearch(query, systemName, true)
                                        isLoading = false
                                    }
                                }) {
                                    Text("ESSAYER PAR NOM DE FICHIER")
                                }
                            } else {
                                Button(onClick = {
                                    isFilenameMode = false
                                    scope.launch {
                                        isLoading = true
                                        results = onSearch(query, systemName, false)
                                        isLoading = false
                                    }
                                }) {
                                    Text("ESSAYER PAR TITRE COMPLET / PARTIEL")
                                }
                            }

                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(results) { result ->
                                SearchResultItem(result) {
                                    onSelect(result)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchResultItem(result: Map<String, String>, onSelect: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val name = result["name"] ?: "Sans titre"
    val year = result["releaseDate"] ?: ""
    val genre = result["genre"] ?: ""
    val dev = result["developer"] ?: result["publisher"] ?: ""
    val desc = result["description"] ?: ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(vertical = 12.dp, horizontal = 4.dp)
            .animateContentSize()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    
                    val source = result["source"] ?: "ONLINE"
                    val sourceColor = if (source == "LOCAL") MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer
                    val sourceLabel = if (source == "LOCAL") "LOCAL" else "EN LIGNE"
                    val sourceTextColor = if (source == "LOCAL") MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer

                    Surface(
                        color = sourceColor,
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            color = sourceTextColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = listOfNotNull(
                        year.takeIf { it.isNotEmpty() },
                        genre.takeIf { it.isNotEmpty() },
                        dev.takeIf { it.isNotEmpty() }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            )
        }

        if (expanded) {
            Spacer(Modifier.height(8.dp))
            if (desc.isNotEmpty()) {
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 12.dp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            
            Button(
                onClick = onSelect,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("SÉLECTIONNER CE JEU")
            }
        }
    }
}
