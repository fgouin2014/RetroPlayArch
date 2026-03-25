package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.retroplayarch.R
import com.retroplayarch.browser.retroplay.CoreInfo

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoreItemCard(
    core: CoreInfo,
    isSelected: Boolean,
    isInstalling: Boolean,
    installMessage: String,
    onClick: () -> Unit,
    onInstall: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) 
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = if (isSelected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon / Indicator
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        if (core.installed) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f),
                        RoundedCornerShape(8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = if (core.installed) R.drawable.ic_cpu_24 else R.drawable.ic_cloud_download_24),
                    contentDescription = null,
                    tint = if (core.installed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = core.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = if (isSelected) Modifier.basicMarquee() else Modifier,
                    overflow = if (!isSelected) TextOverflow.Ellipsis else TextOverflow.Clip
                )
                
                Text(
                    text = core.systemName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = if (isSelected) Modifier.basicMarquee() else Modifier,
                    overflow = if (!isSelected) TextOverflow.Ellipsis else TextOverflow.Clip
                )

                Text(
                    text = core.coreName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    modifier = if (isSelected) Modifier.basicMarquee() else Modifier,
                    overflow = if (!isSelected) TextOverflow.Ellipsis else TextOverflow.Clip
                )
                
                if (isInstalling) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = installMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (!isInstalling) {
                if (!core.installed) {
                    IconButton(onClick = onInstall) {
                        Icon(painter = painterResource(id = R.drawable.ic_download_24), contentDescription = "Install", tint = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    Row {
                        if (core.hasUpdate()) {
                            IconButton(onClick = onInstall) {
                                Icon(painter = painterResource(id = R.drawable.ic_save_24), contentDescription = "Update", tint = Color(0xFFFFB74D))
                            }
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFFF5252))
                        }
                    }
                }
            }
        }
    }
}
