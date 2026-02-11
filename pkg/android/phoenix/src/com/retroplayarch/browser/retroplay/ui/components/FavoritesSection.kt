package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.ui.components.GameCardVariant

/**
 * FavoritesSection - A horizontally scrollable row of game cards marked as favorites.
 */
@Composable
fun FavoritesSection(
    games: List<GameItem>,
    onGameClick: (GameItem) -> Unit = {},
    onToggleFavorite: (GameItem) -> Unit = {},
    onEdit: (GameItem) -> Unit = {},
    onAssignCore: (GameItem) -> Unit = {}
) {
    if (games.isEmpty()) return

    Column {
        Text(
            text = "⭐ Favorites",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        
        LazyRow(
            modifier = Modifier.height(280.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(end = 16.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            items(games) { game ->
                Box {
                    var menuExpanded by remember { mutableStateOf(false) }
                    
                    GameCard(
                        game = game,
                        modifier = Modifier, // Let width adapt (Masonry)
                        variant = GameCardVariant.Masonry,
                        onClick = { onGameClick(game) },
                        onLongClick = { menuExpanded = true }
                    )

                    com.retroplayarch.browser.retroplay.ui.components.GameContextMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        game = game,
                        isFavorite = true, // We are in Favorites Section
                        onPlay = { onGameClick(game) },
                        onToggleFavorite = { onToggleFavorite(game) },
                        onEdit = { onEdit(game) },
                        onAssignCore = { onAssignCore(game) }
                    )
                }
            }
        }
    }
}
