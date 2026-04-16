package com.retroplayarch.browser.retroplay.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import java.io.File
import androidx.palette.graphics.Palette
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Environment
import coil.ImageLoader
import coil.request.SuccessResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogoPicker(
    systemName: String,
    onDismiss: () -> Unit,
    onLogoSelected: (String) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(0) } // 0: Default, 1: Autres, 2: User
    
    val logos = remember(selectedTab) {
        val rootDir = File(context.filesDir, "logos")
        val targetDir = when (selectedTab) {
            0 -> rootDir
            1 -> File(rootDir, "autres")
            2 -> File(Environment.getExternalStorageDirectory(), "retroplayarch/UserLogos")
            else -> rootDir
        }
        
        if (targetDir.exists() && targetDir.isDirectory) {
            targetDir.listFiles { _, name -> 
                name.endsWith(".png") || name.endsWith(".svg") 
            }?.map { it.absolutePath }?.sorted() ?: emptyList()
        } else emptyList()
    }
    
    val filteredLogos = logos.filter { 
        it.substringAfterLast("/").contains(searchQuery, ignoreCase = true) 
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
            color = MaterialTheme.colorScheme.surface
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
                            "Sélecteur de Logo",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = systemName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Tabs
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.primary,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTab])
                        )
                    }
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0; searchQuery = "" },
                        text = { Text("Default", fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1; searchQuery = "" },
                        text = { Text("Autres", fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2; searchQuery = "" },
                        text = { Text("User", fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal) }
                    )
                }

                Spacer(Modifier.height(16.dp))
                
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Rechercher un logo...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )
                
                Spacer(Modifier.height(16.dp))
                
                if (filteredLogos.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            if (searchQuery.isEmpty()) "Aucun logo trouvé dans cette catégorie." 
                            else "Aucun résultat pour '$searchQuery'",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 110.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // PHOENIX: Added "Default" card to reset selection
                        item {
                            DefaultResetCard(onClick = { onLogoSelected("") })
                        }

                        items(filteredLogos) { logoPath ->
                            LogoCard(
                                logoPath = logoPath,
                                onClick = { onLogoSelected(logoPath) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LogoCard(
    logoPath: String,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val name = logoPath.substringAfterLast("/").removeSuffix(".png").removeSuffix(".svg")
    var dominantColor by remember(logoPath) { mutableStateOf<Color?>(null) }
    
    // PHOENIX: Use the global singleton (muzzled) instead of creating a new one
    LaunchedEffect(logoPath) {
        val loader = coil.Coil.imageLoader(context)
        val request = ImageRequest.Builder(context)
            .data(File(logoPath))
            .decoderFactory(SvgDecoder.Factory())
            .size(128, 128)
            .allowHardware(false)
            .build()
            
        val result = (loader.execute(request) as? SuccessResult)?.drawable
        if (result is BitmapDrawable) {
            val palette = Palette.from(result.bitmap).generate()
            palette.vibrantSwatch?.let { dominantColor = Color(it.rgb) }
                ?: palette.dominantSwatch?.let { dominantColor = Color(it.rgb) }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = dominantColor?.copy(alpha = 0.15f) 
                ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        border = dominantColor?.let { BorderStroke(1.dp, it.copy(alpha = 0.3f)) }
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(File(logoPath))
                    .decoderFactory(SvgDecoder.Factory())
                    .crossfade(true)
                    .build(),
                contentDescription = name,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentScale = ContentScale.Fit
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                color = dominantColor?.copy(alpha = 0.9f) ?: Color.Unspecified,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
fun DefaultResetCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Default",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}
