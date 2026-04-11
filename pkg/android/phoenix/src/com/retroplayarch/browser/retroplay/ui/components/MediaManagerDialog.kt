package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.retroplayarch.R
import com.retroplayarch.browser.retroplay.GameItem
import com.retroplayarch.browser.retroplay.ui.common.MediaStatus
import com.retroplayarch.browser.retroplay.ThumbnailDownloader.ThumbnailType
import androidx.compose.ui.res.stringResource
import java.io.File

@Composable
fun MediaManagerDialog(
    game: GameItem,
    mediaStatuses: Map<ThumbnailType, MediaStatus>,
    refreshTrigger: Long = 0L,
    onDismiss: () -> Unit,
    onDownloadSpecific: (Set<ThumbnailType>) -> Unit,
    onSelectLocal: (ThumbnailType) -> Unit = {},
    onClearLocal: (ThumbnailType) -> Unit = {}
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.PermMedia, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Gestionnaire de Médias",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
                
                Spacer(Modifier.height(16.dp))
                
                // Info Text
                Text(
                    text = "Gérez les images pour \"${game.displayTitle}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(24.dp))

                // Media Rows
                MediaStatusRow(
                    label = "Boxart",
                    icon = Icons.Default.Image,
                    path = game.imagePath,
                    folderName = "Named_Boxarts",
                    status = mediaStatuses[ThumbnailType.BOXART],
                    refreshTrigger = refreshTrigger,
                    onDownload = { onDownloadSpecific(setOf(ThumbnailType.BOXART)) },
                    onSelectLocal = { onSelectLocal(ThumbnailType.BOXART) },
                    onClear = { onClearLocal(ThumbnailType.BOXART) }
                )
                
                // Divider
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                MediaStatusRow(
                    label = "Screenshot",
                    icon = Icons.Default.Wallpaper,
                    path = game.screenshotPath,
                    folderName = "Named_Snaps",
                    status = mediaStatuses[ThumbnailType.SCREENSHOT],
                    refreshTrigger = refreshTrigger,
                    onDownload = { onDownloadSpecific(setOf(ThumbnailType.SCREENSHOT)) },
                    onSelectLocal = { onSelectLocal(ThumbnailType.SCREENSHOT) },
                    onClear = { onClearLocal(ThumbnailType.SCREENSHOT) }
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                MediaStatusRow(
                    label = "Title Screen",
                    icon = Icons.Default.Title,
                    path = game.titleScreenPath,
                    folderName = "Named_Titles",
                    status = mediaStatuses[ThumbnailType.TITLE],
                    refreshTrigger = refreshTrigger,
                    onDownload = { onDownloadSpecific(setOf(ThumbnailType.TITLE)) },
                    onSelectLocal = { onSelectLocal(ThumbnailType.TITLE) },
                    onClear = { onClearLocal(ThumbnailType.TITLE) }
                )
                
                Spacer(Modifier.height(24.dp))
                
                // PHOENIX: Manual Web Search Fallback (PHOENIX V101)
                val context = androidx.compose.ui.platform.LocalContext.current
                OutlinedButton(
                    onClick = {
                        val query = android.net.Uri.encode("${game.displayTitle} ${game.system} boxart")
                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=$query&tbm=isch"))
                        context.startActivity(intent)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Default.Public, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_search_web))
                }

                Spacer(Modifier.height(32.dp))

                // Footer Actions
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("FERMER")
                    }
                    Button(
                        onClick = { 
                            onDownloadSpecific(setOf(ThumbnailType.BOXART, ThumbnailType.SCREENSHOT, ThumbnailType.TITLE))
                        },
                        modifier = Modifier.weight(1.5f)
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("TOUT TÉLÉCHARGER")
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaStatusRow(
    label: String,
    icon: ImageVector,
    path: String,
    folderName: String,
    status: MediaStatus?,
    refreshTrigger: Long = 0L,
    onDownload: () -> Unit,
    onSelectLocal: () -> Unit = {},
    onClear: (() -> Unit)? = null
) {
    // PHOENIX V43: Determine existence based on NATIVE folder only.
    // If we are showing a screenshot in a boxart slot, 'isNative' will be false.
    val isNative = path.contains(folderName, ignoreCase = true)
    val exists = path.isNotEmpty() && isNative && File(path).exists()
    
    // Find a valid preview to show (Fallback or Native)
    val previewPath = if (path.isNotEmpty() && File(path).exists()) path else null

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Icon + Label + Status
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            // Preview or Icon
            Surface(
                onClick = onSelectLocal, // PHOENIX V11: Robust Material3 click handling
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha=0.5f),
                modifier = Modifier.size(48.dp)
            ) {
                Box { // Box to allow overlaying 'Edit' icon
                    if (previewPath != null) {
                        AsyncImage(
                            model = run {
                                val coilModel = com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils.toCoilModel(previewPath)
                                coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                    .data(coilModel)
                                    .apply {
                                        if (refreshTrigger > 0L) {
                                            memoryCacheKey("${previewPath}_$refreshTrigger")
                                            diskCacheKey("${previewPath}_$refreshTrigger")
                                        }
                                    }
                                    .build()
                            },
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                             Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    // PHOENIX V11: Add a subtle 'Edit' indicator for manual selection
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit",
                            tint = Color.White,
                            modifier = Modifier
                                .size(16.dp)
                                .padding(2.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.8f), RoundedCornerShape(topStart = 4.dp))
                        )
                    }
                }
            }
            
            Spacer(Modifier.width(16.dp))
            
            Column {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val isProgress = status == MediaStatus.DOWNLOADING
                    
                    val successColor = Color(0xFF00C853)
                    val warningColor = Color(0xFFFF9100)
                    val errorColor = Color(0xFFFF1744)

                    if (isProgress) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.status_downloading), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    } else if (exists) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = successColor, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.status_present), style = MaterialTheme.typography.labelSmall, color = successColor)
                    } else if (previewPath != null && !isNative) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = warningColor, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.status_fallback), style = MaterialTheme.typography.labelSmall, color = warningColor)
                    } else if (status == MediaStatus.FAILED) {
                        Icon(Icons.Default.Error, contentDescription = null, tint = errorColor, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.status_failed), style = MaterialTheme.typography.labelSmall, color = errorColor)
                    } else {
                        Icon(Icons.Default.Cancel, contentDescription = null, tint = errorColor, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.status_missing), style = MaterialTheme.typography.labelSmall, color = errorColor)
                    }
                }
            }
        }

        // Right: Action Button(s)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (exists && onClear != null) {
                IconButton(
                    onClick = onClear,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Clear $label")
                }
                Spacer(Modifier.width(8.dp))
            }

            IconButton(
                onClick = onDownload,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Icon(Icons.Default.Download, contentDescription = "Download $label")
            }
        }
    }
}
