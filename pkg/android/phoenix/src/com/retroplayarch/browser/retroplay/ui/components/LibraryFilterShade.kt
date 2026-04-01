package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * PHOENIX UI: A modular filter and search shade for the Library.
 * Extracted for better maintainability.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryFilterShade(
    searchOpen: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    globalSearchEnabled: Boolean,
    onToggleGlobalSearch: () -> Unit,
    showCategoryExplorer: Boolean,
    categoryExplorerContent: @Composable () -> Unit,
    alphabetOpen: Boolean,
    alphabetContent: @Composable () -> Unit,
    totalGames: Int,
    loadingTimeMs: Long,
    focusRequester: androidx.compose.ui.focus.FocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
) {
    Column {
        AnimatedVisibility(
            visible = searchOpen,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Rechercher...") },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester),
                            shape = RoundedCornerShape(12.dp),
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(Icons.Default.Close, contentDescription = "Effacer")
                                    }
                                }
                            },
                            singleLine = true,
                            colors = TextFieldDefaults.outlinedTextFieldColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                unfocusedBorderColor = Color.Transparent
                            )
                        )

                        // Global Search Toggle (Scope of textual search)
                        Surface(
                            onClick = onToggleGlobalSearch,
                            shape = RoundedCornerShape(8.dp),
                            color = if (globalSearchEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                            border = if (!globalSearchEnabled) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                            modifier = Modifier.height(36.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (globalSearchEnabled) Icons.Default.Public else Icons.Default.Home,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (globalSearchEnabled) "Global" else "Local",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showCategoryExplorer,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            categoryExplorerContent()
        }

        AnimatedVisibility(
            visible = alphabetOpen,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            alphabetContent()
        }

        // Perf Counter
        if (totalGames > 0) {
            val loadTimeS = loadingTimeMs / 1000f
            val perfText = if (loadingTimeMs > 0) {
                "${totalGames} jeux chargés en ${String.format("%.1fs", loadTimeS)}"
            } else {
                "${totalGames} jeux"
            }

            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.3f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = perfText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryExplorer(
    selectedGenre: String,
    availableGenres: List<String>,
    onGenreSelected: (String) -> Unit,
    selectedYear: String,
    availableYears: List<String>,
    onYearSelected: (String) -> Unit,
    selectedPlayers: String,
    availablePlayers: List<String>,
    onPlayersSelected: (String) -> Unit,
    selectedManufacturer: String,
    availableManufacturers: List<String>,
    onManufacturerSelected: (String) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Genre Filter Chip
                var genreExpanded by remember { mutableStateOf(false) }
                Box {
                    FilterChip(
                        selected = selectedGenre.isNotEmpty(),
                        onClick = { genreExpanded = true },
                        label = { Text(selectedGenre.ifEmpty { "Par Genre" }) },
                        leadingIcon = { Icon(Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    DropdownMenu(expanded = genreExpanded, onDismissRequest = { genreExpanded = false }) {
                        DropdownMenuItem(text = { Text("Tous les genres") }, onClick = { onGenreSelected(""); genreExpanded = false })
                        availableGenres.sorted().forEach { genre ->
                            DropdownMenuItem(text = { Text(genre) }, onClick = { onGenreSelected(genre); genreExpanded = false })
                        }
                    }
                }

                // Year Filter Chip
                var yearExpanded by remember { mutableStateOf(false) }
                Box {
                    FilterChip(
                        selected = selectedYear.isNotEmpty(),
                        onClick = { yearExpanded = true },
                        label = { Text(selectedYear.ifEmpty { "Par Année" }) },
                        leadingIcon = { Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    DropdownMenu(expanded = yearExpanded, onDismissRequest = { yearExpanded = false }) {
                        DropdownMenuItem(text = { Text("Toutes les années") }, onClick = { onYearSelected(""); yearExpanded = false })
                        availableYears.sortedDescending().forEach { year ->
                            DropdownMenuItem(text = { Text(year) }, onClick = { onYearSelected(year); yearExpanded = false })
                        }
                    }
                }

                // Players Filter Chip
                var playersExpanded by remember { mutableStateOf(false) }
                Box {
                    FilterChip(
                        selected = selectedPlayers.isNotEmpty(),
                        onClick = { playersExpanded = true },
                        label = { Text(selectedPlayers.ifEmpty { "Nb Joueurs" }) },
                        leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    DropdownMenu(expanded = playersExpanded, onDismissRequest = { playersExpanded = false }) {
                        DropdownMenuItem(text = { Text("Tous les joueurs") }, onClick = { onPlayersSelected(""); playersExpanded = false })
                        availablePlayers.sorted().forEach { p ->
                            DropdownMenuItem(text = { Text(p) }, onClick = { onPlayersSelected(p); playersExpanded = false })
                        }
                    }
                }

                // Manufacturer Filter Chip
                var manufacturerExpanded by remember { mutableStateOf(false) }
                Box {
                    FilterChip(
                        selected = selectedManufacturer.isNotEmpty(),
                        onClick = { manufacturerExpanded = true },
                        label = { Text(selectedManufacturer.ifEmpty { "Par Fabricant" }) },
                        leadingIcon = { Icon(Icons.Default.Business, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    DropdownMenu(expanded = manufacturerExpanded, onDismissRequest = { manufacturerExpanded = false }) {
                        DropdownMenuItem(text = { Text("Tous les fabricants") }, onClick = { onManufacturerSelected(""); manufacturerExpanded = false })
                        availableManufacturers.sorted().forEach { m ->
                            DropdownMenuItem(text = { Text(m) }, onClick = { onManufacturerSelected(m); manufacturerExpanded = false })
                        }
                    }
                }
            }
        }
    }
}
