package com.retroplayarch.browser.retroplay.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.retroplayarch.browser.retroplay.GameItem
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetadataEditOverlay(
    game: GameItem,
    onDismiss: () -> Unit,
    onConfirm: (GameItem) -> Unit,
    onSearch: suspend (String, String, Boolean, String, String, String) -> List<Map<String, String>>,
    onAuto: suspend (String) -> Map<String, String>?
) {
    var title by remember(game) { mutableStateOf(game.displayTitle) }
    var developer by remember(game) { mutableStateOf(game.developer) }
    var publisher by remember(game) { mutableStateOf(game.publisher) }
    var genre by remember(game) { mutableStateOf(game.genre) }
    var released by remember(game) { mutableStateOf(if (game.releaseyear > 0) game.releaseyear.toString() else "") }
    var players by remember(game) { mutableStateOf(game.users) }
    var description by remember(game) { mutableStateOf(game.description) }
    var arcadeButtons by remember(game) { mutableStateOf(if (game.arcadeButtons > 0) game.arcadeButtons.toString() else "") }
    var type by remember(game) { mutableStateOf(game.systemCategory) }
    
    var region by remember(game) { mutableStateOf(game.region) }
    var regions by remember(game) { mutableStateOf(game.regions) }
    var franchise by remember(game) { mutableStateOf(game.franchise) }
    var mediaBaseName by remember(game) { mutableStateOf(game.mediaBaseName ?: "") }
    var mediaSystemRel by remember(game) { mutableStateOf(game.mediaSystemRel ?: "") }
    var rating by remember(game) { mutableStateOf(game.rating?.toString() ?: "") }
    var orientation by remember(game) { mutableStateOf(game.orientation) }
    var isBootleg by remember(game) { mutableStateOf(game.isBootleg) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var isAutoLoading by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showEnrichmentSelectionDialog by remember { mutableStateOf(false) }
    var selectedEnrichmentCandidate by remember { mutableStateOf<Map<String, String>?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val isArcade = remember(game.system) {
        game.system.contains("MAME", ignoreCase = true) || 
        game.system.contains("FBNeo", ignoreCase = true) ||
        game.system.contains("Capcom", ignoreCase = true) ||
        game.system.contains("Neo Geo", ignoreCase = true) ||
        game.system.contains("Arcade", ignoreCase = true) ||
        game.system.contains("Data East", ignoreCase = true) ||
        game.system.contains("Konami", ignoreCase = true) ||
        game.system.contains("Taito", ignoreCase = true) ||
        game.system.contains("Namco", ignoreCase = true) ||
        game.system.contains("Midway", ignoreCase = true) ||
        game.system.contains("Irem", ignoreCase = true)
    }

    BackHandler(onBack = onDismiss)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Default.Edit, 
                        contentDescription = null, 
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Éditeur de Métadonnées",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                    
                    if (isAutoLoading) {
                        Spacer(Modifier.weight(1f))
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f) 
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("IDENTITÉ & AFFICHAGE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Titre (Affichage)") },
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            IconButton(onClick = {
                                scope.launch {
                                    isAutoLoading = true
                                    // 1. Try CRC Match
                                    var localMatch = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByCrc(game.crc, sanitize = false, systemHint = game.system)
                                    
                                    // 2. Fallback to MD5
                                    if (localMatch == null && game.md5.isNotEmpty()) {
                                        localMatch = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByMd5(game.md5, sanitize = false, systemHint = game.system)
                                    }

                                    // 3. Fallback: Local Name Match using CURRENT TITLE (if present)
                                    if (localMatch == null && title.isNotEmpty()) {
                                        // PHOENIX: Clean the title first using standard sanitizer
                                        val cleanedTitle = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.sanitizeName(title)
                                                                
                                        localMatch = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(
                                            name = cleanedTitle,
                                            hintPath = game.path,
                                            strict = false,
                                            sanitize = false,
                                            systemHint = game.system,
                                            bypassCache = true
                                        )
                                    }

                                    // 4. Ultimate Fallback for Arcade: Local Name Match (Try multiple filename variants)
                                    if (localMatch == null) {
                                        val romNameNoExt = java.io.File(game.path).nameWithoutExtension
                                        val romNameWithExt = java.io.File(game.path).name

                                        // Try 3a: Filename without extension (e.g. "1941")
                                        localMatch = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(
                                            name = romNameNoExt,
                                            hintPath = game.path,
                                            strict = false,
                                            sanitize = false,
                                            systemHint = game.system,
                                            bypassCache = true // PHOENIX: Force DB hit
                                        )

                                        // Try 3b: Filename with extension (e.g. "1941.zip")
                                        if (localMatch == null) {
                                            localMatch = com.retroplayarch.browser.retroplay.db.OpenVGDBManager.getMetadataByName(
                                                name = romNameWithExt,
                                                hintPath = game.path,
                                                strict = false,
                                                sanitize = false,
                                                systemHint = game.system,
                                                bypassCache = true
                                            )
                                        }
                                    }

                                    if (localMatch != null && localMatch.containsKey("name")) {
                                        title = localMatch["name"] ?: title
                                    } else {
                                        // 4. Last resort: simple filename cleaning
                                        title = com.retroplayarch.browser.retroplay.util.PhoenixScannerUtils.cleanFilename(java.io.File(game.path).name)
                                    }
                                    isAutoLoading = false
                                }
                            }) {
                                Icon(Icons.Default.AutoFixHigh, contentDescription = "Suggérer depuis la base locale")
                            }
                        },
                        supportingText = { Text("Sera utilisé comme label et nom de recherche par défaut") }
                    )

                    OutlinedTextField(
                        value = franchise,
                        onValueChange = { franchise = it },
                        label = { Text("Franchise / Série") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = regions,
                        onValueChange = { regions = it },
                        label = { Text("Régions (Tags Multi)") },
                        modifier = Modifier.fillMaxWidth(),
                        supportingText = { Text("Ex: USA, Europe (Extraits du nom du fichier)") }
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = region,
                            onValueChange = { region = it },
                            label = { Text("Région (Simple)") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rating,
                            onValueChange = { if (it.isEmpty() || it.toDoubleOrNull() != null) rating = it },
                            label = { Text("Note (0-10)") },
                            modifier = Modifier.weight(0.6f),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("CRÉDITS & ÉPOQUE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    
                    OutlinedTextField(
                        value = developer,
                        onValueChange = { developer = it },
                        label = { Text("Développeur") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = publisher,
                        onValueChange = { publisher = it },
                        label = { Text("Éditeur") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = genre,
                            onValueChange = { genre = it },
                            label = { Text("Genre") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = released,
                            onValueChange = { released = it },
                            label = { Text("Année") },
                            modifier = Modifier.weight(0.6f)
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("TECHNIQUE & CONFIGURATION", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = players,
                            onValueChange = { players = it },
                            label = { Text("Joueurs") },
                            modifier = Modifier.weight(1f)
                        )
                         OutlinedTextField(
                            value = orientation,
                            onValueChange = { orientation = it },
                            label = { Text("Orientation") },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Horizontal / Vertical") }
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = arcadeButtons,
                            onValueChange = { if (it.all { char -> char.isDigit() }) arcadeButtons = it },
                            label = { Text("Boutons Arcade") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = type,
                            onValueChange = { type = it },
                            label = { Text("Type Système") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("RÉGLAGES MÉDIAS (AVANCÉ)", style = MaterialTheme.typography.labelMedium, color = Color(0xFFE91E63))
                    
                    OutlinedTextField(
                        value = mediaBaseName,
                        onValueChange = { mediaBaseName = it },
                        label = { Text("Nom personnalisé pour les Images") },
                        modifier = Modifier.fillMaxWidth(),
                        supportingText = { Text("Laissez vide pour utiliser le Titre d'affichage") },
                        placeholder = { Text("Ex: Super Mario World (USA)") }
                    )

                    OutlinedTextField(
                        value = mediaSystemRel,
                        onValueChange = { mediaSystemRel = it },
                        label = { Text("Dossier Système Médias (Libretro)") },
                        modifier = Modifier.fillMaxWidth(),
                        supportingText = { Text("Ex: Nintendo - Game Boy Color") }
                    )

                    Spacer(Modifier.height(8.dp))
                    Text("SYNOPSIS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 5
                    )
                    
                    Spacer(Modifier.height(24.dp))
                }

                Surface(
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    isAutoLoading = true
                                    val searchTarget = if (isArcade) {
                                        java.io.File(game.path).nameWithoutExtension
                                    } else {
                                        title.trim()
                                    }
                                    
                                    val result = onAuto(searchTarget)
                                    if (result != null) {
                                        selectedEnrichmentCandidate = result
                                        showEnrichmentSelectionDialog = true
                                    } else {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(context.getString(com.retroplayarch.R.string.msg_no_data_found))
                                        }
                                    }
                                    isAutoLoading = false
                                }
                            },
                            enabled = !isAutoLoading,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("AUTO")
                        }

                        // PHOENIX: Search Online
                        FilledTonalButton(
                            onClick = { 
                                showSearchDialog = true 
                            },
                            enabled = !isAutoLoading,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("WEB")
                        }
                        
                        Spacer(Modifier.weight(1f))
                        
                        // SAVE BUTTON
                        Button(
                            onClick = {
                                // PHOENIX FIX (Phase 34): Update BOTH label and name to persist display title correctly
                                onConfirm(game.copy(
                                    name = title, // Internal name
                                    label = title, // Display label
                                    developer = developer,
                                    publisher = publisher,
                                    genre = genre,
                                    releaseyear = released.toIntOrNull() ?: 0,
                                    users = players,
                                    description = description,
                                    arcadeButtons = arcadeButtons.toIntOrNull() ?: 0,
                                    systemCategory = type,
                                    region = region,
                                    regions = regions,
                                    franchise = franchise,
                                    mediaBaseName = mediaBaseName.ifEmpty { null },
                                    mediaSystemRel = mediaSystemRel.ifEmpty { null },
                                    rating = rating.toDoubleOrNull(),
                                    orientation = orientation,
                                    isBootleg = isBootleg, // Correctly persisting Bootleg status
                                    isUserModified = true
                                ))

                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("ENREGISTRER")
                        }
                    }
                }
            }
        }
    }

    if (showSearchDialog) {
        val currentMd5 = game.md5
        val currentCrc = game.crc
        val currentSsId = game.serial.takeIf { it.all { c -> c.isDigit() } } ?: "" 

        SearchMetadataDialog(
            initialQuery = if (isArcade) java.io.File(game.path).nameWithoutExtension else title,
            systemName = game.system,
            ssId = currentSsId,
            md5 = currentMd5,
            crc = currentCrc,
            isArcadeHint = isArcade,
            onSearch = onSearch,
            onSelect = { result ->
                selectedEnrichmentCandidate = result
                showEnrichmentSelectionDialog = true
                showSearchDialog = false
            },
            onDismiss = { showSearchDialog = false }
        )
    }

    if (showEnrichmentSelectionDialog && selectedEnrichmentCandidate != null) {
        EnrichmentSelectionDialog(
            currentGame = game.copy(
                name = title,
                developer = developer,
                publisher = publisher,
                genre = genre,
                releaseyear = released.toIntOrNull() ?: 0,
                users = players,
                description = description
            ),
            candidate = selectedEnrichmentCandidate!!,
            onConfirm = { selectedFields ->
                val result = selectedEnrichmentCandidate!!
                // Map the conditionally selected visual fields
                if (selectedFields.contains("name")) title = result["name"] ?: title
                if (selectedFields.contains("developer")) developer = result["developer"] ?: developer
                if (selectedFields.contains("publisher")) publisher = result["publisher"] ?: publisher
                if (selectedFields.contains("genre")) genre = result["genre"] ?: genre
                if (selectedFields.contains("releaseyear")) released = Regex("\\d{4}").find(result["releaseDate"] ?: result["releaseyear"]?.toString() ?: "")?.value ?: released
                if (selectedFields.contains("users")) players = result["users"] ?: result["players"] ?: players
                if (selectedFields.contains("description")) description = result["description"] ?: description
                
                // Unconditionally map non-visual background fields 
                // (these aren't shown in the Selection Dialog to avoid clutter)
                region = result["region"] ?: region
                franchise = result["franchise"] ?: franchise
                orientation = result["orientation"] ?: orientation
                arcadeButtons = result["arcadeButtons"] ?: arcadeButtons
                rating = result["rating"] ?: rating
                isBootleg = result["isBootleg"] == "true"
                
                showEnrichmentSelectionDialog = false
                selectedEnrichmentCandidate = null
            },
            onDismiss = { 
                showEnrichmentSelectionDialog = false 
                selectedEnrichmentCandidate = null
            }
        )
    }
}
