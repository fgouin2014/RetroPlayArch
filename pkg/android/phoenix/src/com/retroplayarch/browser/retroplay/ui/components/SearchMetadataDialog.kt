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
    ssId: String = "",
    md5: String = "",
    crc: String = "",
    isArcadeHint: Boolean = false,
    onSearch: suspend (String, String, Boolean, String, String, String) -> List<Map<String, String>>,
    onSelect: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf(initialQuery.trim()) }
    var results by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var isFilenameMode by remember { mutableStateOf(isArcadeHint) } 
    val scope = rememberCoroutineScope()


    // Auto-search on launch
    LaunchedEffect(Unit) {
        if (!hasSearched) {
            isLoading = true
            hasSearched = true
            results = onSearch(query, systemName, isFilenameMode, ssId, md5, crc)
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
                                results = onSearch(query, systemName, isFilenameMode, "", "", "")
                                isLoading = false
                            }
                        }) {
                            Icon(Icons.Default.Search, contentDescription = "Search")
                        }
                    }
                )

                Spacer(Modifier.height(12.dp))
                
                // Mode Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Mode: ", style = MaterialTheme.typography.labelLarge)
                    Text(
                        if (isFilenameMode) "PAR NOM DE FICHIER" else "PAR TITRE",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { 
                        isFilenameMode = !isFilenameMode
                        if (query.isNotEmpty()) {
                            scope.launch {
                                isLoading = true
                                results = onSearch(query, systemName, isFilenameMode, "", "", "")
                                isLoading = false
                            }
                        }
                    }) {
                        Text("CHANGER")
                    }
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (results.isEmpty() && hasSearched) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Aucun résultat trouvé.", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(16.dp))
                    if (!isFilenameMode) {
                        Button(onClick = {
                            isFilenameMode = true
                            scope.launch {
                                isLoading = true
                                results = onSearch(query, systemName, true, "", "", "")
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
                                results = onSearch(query, systemName, false, "", "", "")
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
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(results) { result ->
                        SearchResultItem(
                            result = result,
                            onSelect = onSelect
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SearchResultItem(
    result: Map<String, String>,
    onSelect: (Map<String, String>) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    
    val name = result["name"] ?: "Inconnu"
    val year = Regex("\\d{4}").find(result["releaseDate"] ?: "")?.value ?: ""
    val genre = result["genre"] ?: ""
    val dev = result["developer"] ?: ""
    val description = result["description"] ?: ""
    val source = result["source"] ?: "ONLINE"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = source,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            if (expanded) {
                Spacer(Modifier.height(12.dp))
                if (description.isNotEmpty()) {
                    Text(text = description, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(12.dp))
                }
                Button(
                    onClick = { onSelect(result) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("SÉLECTIONNER CE JEU")
                }
            }
        }
    }
}
