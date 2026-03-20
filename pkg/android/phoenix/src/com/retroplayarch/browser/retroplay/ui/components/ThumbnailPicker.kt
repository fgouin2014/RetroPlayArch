package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * ThumbnailPicker - A specialized browser to pick local images from Thumbnails/ folders.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThumbnailPicker(
    systemName: String,
    thumbnailType: ThumbnailType,
    onDismiss: () -> Unit,
    onFileSelected: (String) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    
    val thumbnailsDir = remember { 
        com.retroplayarch.browser.retroplay.GameDataManager.getThumbnailsDirectory(context) 
    }
    
    val resolvedSystem = remember {
        com.retroplayarch.browser.retroplay.ThumbnailDownloader.resolveLibretroSystemName(systemName)
    }

    // List all candidate folders for this system (Arcade sharing included)
    val candidateSystems = remember {
        val list = mutableListOf(resolvedSystem)
        if (resolvedSystem == "MAME" || resolvedSystem == "FBNeo - Arcade Games") {
            list.add("MAME")
            list.add("FBNeo - Arcade Games")
            list.add("Arcade")
            list.add("FinalBurn Neo")
        }
        list.distinct()
    }

    var isLoading by remember { mutableStateOf(true) }
    var availableFiles by remember { mutableStateOf(emptyList<File>()) }
    
    LaunchedEffect(candidateSystems, thumbnailType) {
        isLoading = true
        withContext(kotlinx.coroutines.Dispatchers.IO) {
            val allFiles = mutableListOf<File>()
            val rootFolder = File(thumbnailsDir)
            if (rootFolder.exists()) {
                val allSystemFolders = rootFolder.listFiles { f -> f.isDirectory } ?: emptyArray()
                
                candidateSystems.forEach { sys ->
                    // Fuzzy match: case-insensitive, or direct match
                    val targetDir = allSystemFolders.find { 
                        it.name.equals(sys, ignoreCase = true) || 
                        it.name.replace(" ", "").equals(sys.replace(" ", ""), ignoreCase = true)
                    } ?: File(thumbnailsDir, sys) // Fallback to exact if not found

                    val typeDir = File(targetDir, thumbnailType.folder)
                    if (typeDir.exists()) {
                        typeDir.listFiles { _, name -> 
                            name.lowercase().endsWith(".png") || 
                            name.lowercase().endsWith(".jpg") || 
                            name.lowercase().endsWith(".webp") 
                        }?.let { allFiles.addAll(it) }
                    }
                }
            }
            availableFiles = allFiles.distinctBy { it.absolutePath }.sortedBy { it.name.lowercase() }
        }
        isLoading = false
    }
    
    val filteredFiles = remember(availableFiles, searchQuery) {
        availableFiles.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "Sélectionner : ${thumbnailType.name.lowercase().replaceFirstChar { it.uppercase() }}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Dossiers : ${candidateSystems.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fermer")
                    }
                }
                
                Spacer(Modifier.height(16.dp))
                
                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Rechercher un fichier...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Effacer")
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    colors = TextFieldDefaults.outlinedTextFieldColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        unfocusedBorderColor = Color.Transparent
                    )
                )
                
                Spacer(Modifier.height(16.dp))
                
                // Grid
                if (isLoading) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (filteredFiles.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            if (availableFiles.isEmpty()) "Aucune image trouvée localement." else "Aucun résultat pour \"$searchQuery\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 120.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredFiles) { file ->
                            ThumbnailItemCard(
                                file = file,
                                onClick = { onFileSelected(file.absolutePath) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ThumbnailItemCard(
    file: File,
    onClick: () -> Unit
) {
    val name = file.nameWithoutExtension
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(Color.Black.copy(alpha = 0.1f))
            ) {
                AsyncImage(
                    model = file,
                    contentDescription = name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
            
            PaddingValues(8.dp).let { 
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(8.dp),
                    maxLines = 2,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
