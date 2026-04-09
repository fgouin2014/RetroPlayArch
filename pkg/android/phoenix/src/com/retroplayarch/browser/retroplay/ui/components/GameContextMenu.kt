package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.retroplayarch.browser.retroplay.GameItem

@Composable
fun GameContextMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    game: GameItem,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onAssignCore: () -> Unit,
    onManageMedia: () -> Unit,
    onRemoveFromHistory: (() -> Unit)? = null,
    onRepairMetadata: (() -> Unit)? = null
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest
    ) {
        // 1. PLAY
        DropdownMenuItem(
            text = { Text("Lancer", fontWeight = FontWeight.Bold) },
            leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onPlay()
            }
        )
        
        HorizontalDivider()

        // 2. FAVORITES
        DropdownMenuItem(
            text = { Text(if (isFavorite) "Retirer des Favoris" else "Ajouter aux Favoris") },
            leadingIcon = { 
                Icon(
                    if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, 
                    contentDescription = null, 
                    tint = if(isFavorite) MaterialTheme.colorScheme.primary else LocalContentColor.current
                ) 
            },
            onClick = {
                onDismissRequest()
                onToggleFavorite()
            }
        )

        // 2b. REMOVE FROM HISTORY
        if (onRemoveFromHistory != null) {
            DropdownMenuItem(
                text = { Text("Retirer de Continuer à jouer") },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                onClick = {
                    onDismissRequest()
                    onRemoveFromHistory()
                }
            )
        }

        // 3. EDIT
        DropdownMenuItem(
            text = { Text("Modifier") },
            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onEdit()
            }
        )

        // 4. CORE
        DropdownMenuItem(
            text = { Text("Assigner un Cœur") },
            leadingIcon = { Icon(Icons.Default.Memory, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onAssignCore()
            }
        )

        // 4b. REPAIR
        if (onRepairMetadata != null) {
            DropdownMenuItem(
                text = { Text("Réparer l'identité (CRC)") },
                leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null) },
                onClick = {
                    onDismissRequest()
                    onRepairMetadata()
                }
            )
        }

        HorizontalDivider()

        // 5. MEDIA MANAGER
        DropdownMenuItem(
            text = { Text("Gérer les Médias") },
            leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onManageMedia()
            }
        )
    }
}
