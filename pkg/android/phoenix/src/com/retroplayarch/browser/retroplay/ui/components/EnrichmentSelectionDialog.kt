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
            MetadataField("releaseyear", "Année", currentGame.releaseyear.toString(), candidate["releaseyear"]?.toString() ?: (candidate["released"] as? String)?.take(4) ?: ""),
            MetadataField("users", "Joueurs", currentGame.users, candidate["users"]?.toString() ?: "")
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

                // Headers
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Text("Champ", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Text("Actuel", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Text("Nouveau", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(24.dp)) // Checkbox space
                }

                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(fields) { field ->
                        MetadataComparisonRow(
                            field = field,
                            isSelected = selectedKeys.contains(field.key),
                            onToggle = { 
                                if (selectedKeys.contains(field.key)) selectedKeys.remove(field.key)
                                else selectedKeys.add(field.key)
                            },
                            onClick = { detailField = field }
                        )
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
fun MetadataComparisonRow(
    field: MetadataField,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Label
        Text(
            text = field.label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.weight(0.8f)
        )

        // Current Value
        Text(
            text = field.currentValue.ifEmpty { "-" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if(field.isMultiline) 3 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 4.dp)
        )

        // New Value
        Text(
            text = field.newValue.ifEmpty { "-" },
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = if(field.newValue != field.currentValue && field.newValue.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if(field.isMultiline) 3 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 4.dp)
        )

        // Checkbox
        Checkbox(
            checked = isSelected,
            onCheckedChange = { onToggle() },
            enabled = field.newValue.isNotEmpty()
        )
    }
}
