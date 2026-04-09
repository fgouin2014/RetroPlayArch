package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.retroplayarch.browser.retroplay.GameItem

data class MetadataField(
    val key: String,
    val label: String,
    val currentValue: String,
    val newValue: String,
    val isMultiline: Boolean = false
)

@Composable
fun EnrichmentSelectionDialog(
    currentGame: GameItem,
    candidate: Map<String, Any>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    // Prepare Data
    val fields = remember(currentGame, candidate) {
        listOf(
            MetadataField("name", "Titre", currentGame.name, candidate["name"] as? String ?: ""),
            MetadataField("description", "Description", currentGame.description, candidate["description"] as? String ?: "", true),
            MetadataField("developer", "Développeur", currentGame.developer, candidate["developer"] as? String ?: ""),
            MetadataField("publisher", "Éditeur", currentGame.publisher, candidate["publisher"] as? String ?: ""),
            MetadataField("genre", "Genre", currentGame.genre, candidate["genre"] as? String ?: ""),
            MetadataField("releaseyear", "Année", currentGame.releaseyear.toString(), candidate["releaseyear"]?.toString() ?: (candidate["releaseDate"] as? String)?.let { Regex("\\d{4}").find(it)?.value } ?: (candidate["released"] as? String)?.let { Regex("\\d{4}").find(it)?.value } ?: ""),
            MetadataField("users", "Joueurs", currentGame.users, candidate["users"]?.toString() ?: candidate["players"]?.toString() ?: "")
        )
    }

    // State: Selected Keys (Initially all where newValue is not empty and different)
    val selectedKeys = remember {
        mutableStateListOf<String>().apply {
            addAll(fields.filter { it.newValue.isNotEmpty() && it.newValue != it.currentValue }.map { it.key })
        }
    }

    var detailField by remember { mutableStateOf<MetadataField?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 700.dp)
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Comparer et Sélectionner",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                // Headers removed as each row now encapsulates its own layout logic

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(fields) { field ->
                        if (field.isMultiline || field.key == "name") {
                            MetadataStackedComparisonRow(
                                field = field,
                                isSelected = selectedKeys.contains(field.key),
                                onToggle = { 
                                    if (selectedKeys.contains(field.key)) selectedKeys.remove(field.key)
                                    else selectedKeys.add(field.key)
                                },
                                onClick = { detailField = field }
                            )
                        } else {
                            MetadataComparisonRow(
                                field = field,
                                isSelected = selectedKeys.contains(field.key),
                                onToggle = { 
                                    if (selectedKeys.contains(field.key)) selectedKeys.remove(field.key)
                                    else selectedKeys.add(field.key)
                                },
                                onClick = { detailField = field }
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Actions
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss) {
                        Text("Annuler")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { onConfirm(selectedKeys.toSet()) }) {
                        Text("Confirmer (${selectedKeys.size})")
                    }
                }
            }
        }
    }

    // Detail Dialog
    if (detailField != null) {
        AlertDialog(
            onDismissRequest = { detailField = null },
            title = { Text(detailField!!.label) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column {
                        Text("Actuel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(detailField!!.currentValue.ifEmpty { "-" }, style = MaterialTheme.typography.bodyMedium)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    Column {
                        Text("Nouveau", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(detailField!!.newValue.ifEmpty { "-" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailField = null }) { Text("Fermer") }
            }
        )
    }
}

@Composable
fun MetadataStackedComparisonRow(
    field: MetadataField,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Content Block
        Column(modifier = Modifier.weight(1f)) {
            // Label
            Text(
                text = field.label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth()
            )
            
            Spacer(Modifier.height(4.dp))

            // Values Column (100% width each instead of 50/50)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Current Value
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Actuel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = field.currentValue.ifEmpty { "-" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if(field.isMultiline) 4 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // New Value
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Nouveau",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = field.newValue.ifEmpty { "-" },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = if(field.newValue != field.currentValue && field.newValue.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if(field.isMultiline) 4 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Checkbox
        Checkbox(
            checked = isSelected,
            onCheckedChange = { onToggle() },
            enabled = field.newValue.isNotEmpty(),
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

@Composable
fun MetadataComparisonRow(
    field: MetadataField,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
        // First Row: Label and Checkbox
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = field.label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggle() },
                enabled = field.newValue.isNotEmpty(),
                modifier = Modifier.size(24.dp) // tighter spacing
            )
        }
        
        Spacer(Modifier.height(4.dp))

        // Second Row: 50/50 Actuel / Nouveau
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Current Value
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Actuel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = field.currentValue.ifEmpty { "-" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // New Value
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Nouveau",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = field.newValue.ifEmpty { "-" },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = if(field.newValue != field.currentValue && field.newValue.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
