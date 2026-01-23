package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.retroplayarch.browser.retroplay.GameItem

/**
 * ContinuePlayingSection - A horizontally scrollable row of recently played games.
 */
@Composable
fun ContinuePlayingSection(
    games: List<GameItem>,
    onGameClick: (GameItem) -> Unit = {}
) {
    if (games.isEmpty()) return

    Column {
        Text(
            text = "⚡ Continue Playing",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        
        LazyRow(
            modifier = Modifier.height(280.dp), // Increased height to accommodate restored titles safely
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(end = 16.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            items(games) { game ->
                GameCard(
                    game = game,
                    onClick = { onGameClick(game) }
                )
            }
        }
    }
}
