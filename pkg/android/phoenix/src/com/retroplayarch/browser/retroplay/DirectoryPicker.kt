package com.retroplayarch.browser.retroplay

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import java.util.Arrays

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectoryPicker(
    initialPath: String?,
    onDismiss: () -> Unit,
    onSelect: (File) -> Unit
) {
    var currentDir by remember {
        val startPath = initialPath ?: android.os.Environment.getExternalStorageDirectory().absolutePath
        val file = File(startPath)
        mutableStateOf(if (file.exists() && file.isDirectory) file else android.os.Environment.getExternalStorageDirectory())
    }

    val subDirs = remember(currentDir) {
        val dirs = mutableListOf<File>()
        try {
            val files = currentDir.listFiles()
            if (files != null) {
                Arrays.sort(files) { f1, f2 -> f1.name.compareTo(f2.name, ignoreCase = true) }
                for (file in files) {
                    if (file.isDirectory && !file.isHidden) {
                        dirs.add(file)
                    }
                }
            }
        } catch (e: Exception) {
            // Permission error
        }
        dirs
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                TopAppBar(
                    title = {
                        Column {
                            Text("Sélecteur de Dossier", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = currentDir.absolutePath,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            currentDir.parentFile?.let { currentDir = it }
                        }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Dossier Parent")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
                    )
                )

                Divider(color = MaterialTheme.colorScheme.outlineVariant)

                // Directory List
                LazyColumn(
                    modifier = Modifier.weight(1f)
                ) {
                    items(subDirs) { dir ->
                        ListItem(
                            headlineContent = { Text(dir.name) },
                            leadingContent = {
                                Icon(
                                    Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.clickable {
                                currentDir = dir
                            }
                        )
                    }
                }

                Divider(color = MaterialTheme.colorScheme.outlineVariant)

                // Bottom Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("ANNULER")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSelect(currentDir) },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("SÉLECTIONNER")
                    }
                }
            }
        }
    }
}
