package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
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
import com.retroplayarch.browser.retroplay.ui.components.SectionHeader

/**
 * FavoritesSection - A horizontally scrollable row of game cards marked as favorites.
 */
@Composable
fun FavoritesSection(
    games: List<GameItem>,
    onGameClick: (GameItem) -> Unit = {},
    onToggleFavorite: (GameItem) -> Unit = {},
    onEdit: (GameItem) -> Unit = {},
    onAssignCore: (GameItem) -> Unit = {},
    onManageMedia: (GameItem) -> Unit = {},
    onRepairMetadata: (GameItem) -> Unit = {},
    refreshTrigger: Long = 0L
) {
    if (games.isEmpty()) return

    Column {
        SectionHeader(
            title = "💖 Vos Favoris",
            showExploreBadge = false
        )
        
        // Masonry-like grid or simple row
        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            items(games) { game ->
                Box {
                    var menuExpanded by remember { mutableStateOf(false) }
                    
                    GameCard(
                        game = game,
                        modifier = Modifier, // Let width adapt (Masonry)
                        variant = GameCardVariant.Masonry,
                        refreshTrigger = refreshTrigger,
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
                        onAssignCore = { onAssignCore(game) },
                        onManageMedia = { onManageMedia(game); menuExpanded = false },
                        onRepairMetadata = { onRepairMetadata(game) }
                    )
                }
            }
        }
    }
}
