# 🚀 RetroPlayArch - Roadmap Top 3 Priorités Frontend

**Branch** : `feature/material-you-theming`  
**Date de début** : 22 Janvier 2026  
**Durée estimée** : 8 semaines

---

## 📋 Vue d'Ensemble

Ce roadmap détaille l'implémentation des **3 améliorations critiques** identifiées dans l'audit frontend :

1. ⭐⭐⭐⭐⭐ **Material You Dynamic Theming** (2 semaines)
2. ⭐⭐⭐⭐⭐ **Home Dashboard avec Compose** (3 semaines)
3. ⭐⭐⭐⭐ **Compose Migration Strategy** (3 semaines)

---

## 🎯 Priority #1: Material You Dynamic Theming

### Objectif
Extraire automatiquement une palette de couleurs depuis l'artwork de chaque jeu et appliquer un thème dynamique unique à l'interface Game Details.

### Impact Visuel Attendu
```
AVANT (Static KITT Red)        APRÈS (Dynamic from artwork)
┌─────────────────────┐        ┌─────────────────────┐
│ [Red Header]        │        │ [Blue Header]       │ ← Sonic artwork
│ [Red Buttons]       │   →    │ [Blue Buttons]      │
│ [Red Borders]       │        │ [Blue Borders]      │
└─────────────────────┘        └─────────────────────┘
```

---

### 📅 Timeline : Semaine 1-2

#### **Semaine 1 : Setup & Core Implementation**

##### Day 1-2: Setup Dependencies & ThemeManager

**Task 1.1** : Ajouter Palette API dependency
- **Fichier** : `pkg/android/phoenix/build.gradle`
- **Action** : Add dependency
```gradle
dependencies {
    implementation "androidx.palette:palette-ktx:1.0.0"
}
```
- **Validation** : Sync Gradle ✅

---

**Task 1.2** : Créer ThemeManager.kt
- **Fichier** : `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/util/ThemeManager.kt` (NOUVEAU)
- **Lignes de code** : ~200 lignes
- **Components** :
  ```kotlin
  object ThemeManager {
      data class DynamicColorScheme(...)
      suspend fun extractPaletteFromArtwork(): DynamicColorScheme
      fun applyDynamicTheme()
      private fun darken/lighten/desaturate()
  }
  ```
- **Validation** : 
  - [ ] Compile sans erreurs
  - [ ] Unit test avec bitmap sample

---

##### Day 3-4: Intégration GameDetails

**Task 1.3** : Modifier PhoenixGameDetailsActivity.kt
- **Fichier** : `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/PhoenixGameDetailsActivity.kt`
- **Modifications** :
  - [ ] Ajouter variable `dynamicColorScheme`
  - [ ] Créer fonction `loadDynamicTheme()`
  - [ ] Créer fonction `applyColorsToViews()`
  - [ ] Call dans `onCreate()` avant `setupUI()`

**Implémentation détaillée** :
```kotlin
// Ligne ~40 (après binding)
private var dynamicColorScheme: ThemeManager.DynamicColorScheme? = null

// Ligne ~60 (dans onCreate)
lifecycleScope.launch {
    loadDynamicTheme(screenshotPath)
    setupUI()
}

// Nouvelle fonction
private suspend fun loadDynamicTheme(artworkPath: String) {
    dynamicColorScheme = ThemeManager.extractPaletteFromArtwork(artworkPath)
    val scheme = dynamicColorScheme ?: return
    
    ThemeManager.applyDynamicTheme(this, scheme)
    withContext(Dispatchers.Main) {
        applyColorsToViews(scheme)
    }
}

// Nouvelle fonction
private fun applyColorsToViews(scheme: ThemeManager.DynamicColorScheme) {
    // Header
    binding.detailsHeader.setBackgroundColor(scheme.primaryDark)
    
    // Play Button
    binding.playButton.backgroundTintList = ColorStateList.valueOf(scheme.primary)
    binding.playButton.iconTint = ColorStateList.valueOf(scheme.onPrimary)
    
    // Cards borders
    binding.quickSaveCard.strokeColor = scheme.primary
    binding.coreSelectorCard.strokeColor = scheme.primary
    
    // Text colors
    binding.headerTitle.setTextColor(scheme.primaryLight)
    binding.gameTitle.setTextColor(scheme.primary)
    
    // TODO: Plus de composants
}
```

- **Validation** :
  - [ ] Compile
  - [ ] Test avec 3 jeux différents (rouge, bleu, vert)

---

##### Day 5: Testing & Fallbacks

**Task 1.4** : Tests & Edge Cases
- **Test Cases** :
  1. ✅ Artwork rouge (Mario) → Palette rouge/orange
  2. ✅ Artwork bleu (Sonic) → Palette bleu/cyan
  3. ✅ Artwork vert (Zelda) → Palette vert/jaune
  4. ✅ Artwork absent → Fallback KITT red
  5. ✅ Artwork corrompu → Fallback KITT red
  6. ✅ Performance < 100ms

- **Fichiers de test** :
  - Créer `ThemeManagerTest.kt` (unit tests)
  - Test avec 10+ artworks différents

---

#### **Semaine 2 : Polish & Extension**

##### Day 6-7: Extension à plus de composants

**Task 1.5** : Appliquer thème aux composants additionnels
- **Composants à thématiser** :
  - [ ] Footer buttons (CHARGER, CODES)
  - [ ] View Gallery button
  - [ ] Favorite button (heart)
  - [ ] Settings button
  - [ ] Info button
  - [ ] Dual Pill buttons (WASM/NATIVE)
  - [ ] Genre/Player badges

**Code ajout dans `applyColorsToViews()`** :
```kotlin
// Footer buttons
binding.footerLoadButton.apply {
    strokeColor = scheme.primary
    setTextColor(scheme.primary)
}

binding.footerCodesButton.apply {
    strokeColor = scheme.primary
    setTextColor(scheme.primary)
}

// Gallery button
binding.viewGalleryButton.apply {
    strokeColor = scheme.primary
    setTextColor(scheme.primary)
    iconTint = ColorStateList.valueOf(scheme.primary)
}

// System tags/badges
updateBadgeColors(scheme.secondary)
```

---

##### Day 8: Cache & Performance

**Task 1.6** : Implémenter cache des palettes
- **Objectif** : Éviter re-extraction à chaque ouverture
- **Fichier** : Ajouter dans `ThemeManager.kt`

```kotlin
object ThemeManager {
    private val paletteCache = mutableMapOf<String, DynamicColorScheme>()
    
    suspend fun extractPaletteFromArtwork(
        imagePath: String,
        useCache: Boolean = true
    ): DynamicColorScheme {
        if (useCache && paletteCache.containsKey(imagePath)) {
            return paletteCache[imagePath]!!
        }
        
        val scheme = withContext(Dispatchers.IO) {
            // Extraction...
        }
        
        paletteCache[imagePath] = scheme
        return scheme
    }
}
```

- **Validation** :
  - [ ] 1ère ouverture : extraction ~80ms
  - [ ] 2ème ouverture : cache < 5ms

---

##### Day 9-10: Documentation & Tests

**Task 1.7** : Documentation
- **Créer** : `docs/material_you_theming.md`
- **Contenu** :
  - Architecture du système
  - API ThemeManager
  - Exemples d'utilisation
  - Screenshots avant/après
  - Performance metrics

**Task 1.8** : Tests finaux
- [ ] Test sur 50+ jeux différents
- [ ] Vérifier tous les thèmes (Red, Amber, Green, Gray) + dynamic
- [ ] Test performance sur vieux devices (API 21)
- [ ] Memory leaks check

---

### ✅ Deliverables Priority #1

- [x] ThemeManager.kt (200 lignes)
- [x] PhoenixGameDetailsActivity.kt modifié
- [x] build.gradle mis à jour
- [x] Tests unitaires (ThemeManagerTest.kt)
- [x] Documentation (material_you_theming.md)
- [x] 10+ screenshots de démonstration

---

## 🏠 Priority #2: Home Dashboard (Compose)

### Objectif
Créer un écran d'accueil moderne avec sections "Continue Playing", "Favorites", "Recently Added", et "Systems Grid".

### Mockup
```
┌─────────────────────────────────────┐
│ 🎮 RetroPlay              ⚙️        │
├─────────────────────────────────────┤
│ ⚡ Continue Playing                 │
│ ┌────┐ ┌────┐ ┌────┐               │
│ │🎨  │ │🎨  │ │🎨  │  →            │
│ │75% │ │32% │ │90% │               │
│ └────┘ └────┘ └────┘               │
├─────────────────────────────────────┤
│ ⭐ Favorites                        │
│ [Horizontal scroll]                 │
├─────────────────────────────────────┤
│ 📅 Recently Added                   │
│ [Horizontal scroll]                 │
├─────────────────────────────────────┤
│ 🎮 Systems                          │
│ [Grid 2x3]                          │
└─────────────────────────────────────┘
```

---

### 📅 Timeline : Semaine 3-5

#### **Semaine 3 : Compose Setup**

##### Day 11-12: Dependencies & Theme

**Task 2.1** : Ajouter Jetpack Compose dependencies
- **Fichier** : `pkg/android/phoenix/build.gradle`
```gradle
dependencies {
    // Compose BOM
    implementation platform('androidx.compose:compose-bom:2024.01.00')
    implementation 'androidx.compose.ui:ui'
    implementation 'androidx.compose.material3:material3'
    implementation 'androidx.compose.ui:ui-tooling-preview'
    implementation 'androidx.activity:activity-compose:1.8.2'
    
    // Coil for images
    implementation "io.coil-kt:coil-compose:2.5.0"
    
    // Navigation
    implementation "androidx.navigation:navigation-compose:2.7.6"
    
    // ViewModel
    implementation "androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0"
}

android {
    buildFeatures {
        compose = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8"
    }
}
```

---

**Task 2.2** : Créer Compose Theme
- **Fichiers à créer** :
  1. `ui/theme/Color.kt`
  2. `ui/theme/Theme.kt`
  3. `ui/theme/Type.kt`

**Fichier** : `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/theme/Theme.kt`
```kotlin
package com.retroplayarch.browser.retroplay.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val KITTColorScheme = darkColorScheme(
    primary = Color(0xFFFF3333),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF660000),
    // ... tous les tokens
)

@Composable
fun RetroPlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KITTColorScheme,
        typography = Typography,
        content = content
    )
}
```

- **Validation** :
  - [ ] Preview fonctionne dans Android Studio
  - [ ] Couleurs matchent les thèmes XML

---

##### Day 13-15: MainActivity & Structure

**Task 2.3** : Créer MainActivity (Compose)
- **Fichier** : `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt` (NOUVEAU)
```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RetroPlayTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    DashboardScreen()
                }
            }
        }
    }
}
```

**Task 2.4** : Update AndroidManifest.xml
- **Fichier** : `pkg/android/phoenix/AndroidManifest.xml`
- **Action** : Changer launcher activity
```xml
<activity
    android:name=".MainActivity"
    android:exported="true">
    <intent-filter>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.LAUNCHER" />
    </intent-filter>
</activity>

<!-- PhoenixGameListActivity n'est plus launcher -->
<activity android:name=".PhoenixGameListActivity" />
```

---

#### **Semaine 4 : Dashboard Implementation**

##### Day 16-17: Dashboard Screen Structure

**Task 2.5** : Créer DashboardScreen.kt
- **Fichier** : `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardScreen.kt`
- **Structure** :
```kotlin
@Composable
fun DashboardScreen(viewModel: DashboardViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    
    Scaffold(
        topBar = { DashboardTopBar() }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding)
        ) {
            item { ContinuePlayingSection(uiState.continueGames) }
            item { FavoritesSection(uiState.favorites) }
            item { RecentlyAddedSection(uiState.recent) }
            item { SystemsGrid(uiState.systems) }
        }
    }
}
```

---

##### Day 18-19: Components

**Task 2.6** : Créer composants réutilisables
- **Fichiers à créer** :
  1. `ui/components/ContinuePlayingSection.kt`
  2. `ui/components/FavoritesSection.kt`
  3. `ui/components/RecentlyAddedSection.kt`
  4. `ui/components/SystemsGrid.kt`
  5. `ui/components/GameCard.kt`

**Exemple ContinuePlayingSection.kt** :
```kotlin
@Composable
fun ContinuePlayingSection(
    games: List<GameItem>,
    onGameClick: (GameItem) -> Unit
) {
    Column {
        Text(
            text = "⚡ Continue Playing",
            style = MaterialTheme.typography.headlineSmall
        )
        
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(games) { game ->
                ContinueGameCard(game, onClick = { onGameClick(game) })
            }
        }
    }
}
```

---

##### Day 20: ViewModel & Data

**Task 2.7** : Créer DashboardViewModel
- **Fichier** : `ui/screen/DashboardViewModel.kt`
- **Logic** :
```kotlin
class DashboardViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()
    
    init {
        loadData()
    }
    
    private fun loadData() {
        viewModelScope.launch {
            val continueGames = loadContinuePlayingGames()
            val favorites = loadFavorites()
            val recent = loadRecentlyAdded()
            
            _uiState.update { 
                it.copy(
                    continueGames = continueGames,
                    favorites = favorites,
                    recent = recent
                )
            }
        }
    }
    
    private suspend fun loadContinuePlayingGames(): List<GameItem> {
        // Query saves avec timestamps
        // Sort by last played
    }
}
```

---

#### **Semaine 5 : Polish & Integration**

##### Day 21-22: Navigation

**Task 2.8** : Implémenter navigation Dashboard → GameDetails
```kotlin
@Composable
fun DashboardScreen(
    navController: NavController = rememberNavController()
) {
    // ...
    ContinuePlayingSection(
        games = games,
        onGameClick = { game ->
            navController.navigate("game/${game.path}")
        }
    )
}
```

---

##### Day 23-24: Animations

**Task 2.9** : Ajouter animations
- **Scroll animations**
- **Card press animations**
- **Shared element transitions**

```kotlin
@Composable
fun ContinueGameCard(game: GameItem, onClick: () -> Unit) {
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f
    )
    
    Card(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(onClick = onClick)
    ) {
        // Content
    }
}
```

---

##### Day 25: Testing & Bug Fixes

**Task 2.10** : Tests Dashboard
- [ ] Test navigation
- [ ] Test data loading
- [ ] Test empty states
- [ ] Performance tests (scroll 60fps)

---

### ✅ Deliverables Priority #2

- [x] MainActivity (Compose)
- [x] DashboardScreen + 4 sections
- [x] 5+ composants réutilisables
- [x] DashboardViewModel
- [x] Navigation fonctionnelle
- [x] Animations fluides
- [x] Tests passes

---

## 🔄 Priority #3: Compose Migration Strategy

### Objectif
Migrer progressivement les écrans XML vers Jetpack Compose pour améliorer la maintenabilité.

---

### 📅 Timeline : Semaine 6-8

#### **Semaine 6 : Small Components**

##### Day 26-28: GameCard Migration

**Task 3.1** : Migrer GameCard vers Compose
- **Créer** : `ui/components/GameCardComposable.kt`
- **Remplacer** : `item_game_modern.xml` usage

**Before (XML)** : 191 lignes
**After (Compose)** : ~80 lignes

```kotlin
@Composable
fun GameCard(
    game: GameItem,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(180.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
    ) {
        Column {
            // Artwork
            AsyncImage(
                model = game.imagePath,
                contentDescription = game.title,
                modifier = Modifier.height(224.dp)
            )
            
            // Title
            Text(
                text = game.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2
            )
            
            // Action buttons
            Row {
                IconButton(onClick = { /* Play */ }) {
                    Icon(Icons.Default.PlayArrow, "Play")
                }
                IconButton(onClick = onFavoriteClick) {
                    Icon(Icons.Default.Favorite, "Favorite")
                }
            }
        }
    }
}
```

---

##### Day 29-30: SaveStateCard Migration

**Task 3.2** : Migrer SaveStateCard
- **Créer** : `ui/components/SaveStateCardComposable.kt`
- **Remplacer** : `item_save_state.xml`

---

#### **Semaine 7 : Full Screen Migration**

##### Day 31-35: Game Details Screen Migration

**Task 3.3** : Migrer GameDetailsActivity vers Compose
- **Stratégie** : Hybrid d'abord
  1. Créer `GameDetailsComposable.kt`
  2. Wrapper dans `ComposeView` dans activity existante
  3. Progressivement remplacer sections

**Sections à migrer** :
- [ ] Hero image section
- [ ] Game info card
- [ ] Core selector dropdown
- [ ] Quick Save card (expandable)
- [ ] Action buttons
- [ ] Footer buttons

**Fichier** : `ui/screen/GameDetailsScreen.kt`
```kotlin
@Composable
fun GameDetailsScreen(
    gameId: String,
    viewModel: GameDetailsViewModel = viewModel()
) {
    val game by viewModel.game.collectAsState()
    val dynamicColors by viewModel.dynamicColors.collectAsState()
    
    Scaffold(
        topBar = {
            GameDetailsTopBar(
                game = game,
                backgroundColor = dynamicColors.primary
            )
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding)) {
            item { HeroImage(game) }
            item { GameInfoCard(game, dynamicColors) }
            item { CoreSelectorCard(game) }
            item { QuickSaveCard(game) }
            item { ActionButtons(game) }
        }
    }
}
```

---

#### **Semaine 8 : Navigation & Polish**

##### Day 36-38: Navigation Compose

**Task 3.4** : Unified Navigation Graph
- **Fichier** : `ui/navigation/RetroPlayNavigation.kt`

```kotlin
@Composable
fun RetroPlayNavigation() {
    val navController = rememberNavController()
    
    NavHost(
        navController = navController,
        startDestination = "dashboard"
    ) {
        composable("dashboard") {
            DashboardScreen(
                onNavigateToGame = { gameId ->
                    navController.navigate("game/$gameId")
                }
            )
        }
        
        composable(
            route = "game/{gameId}",
            arguments = listOf(navArgument("gameId") { 
                type = NavType.StringType 
            })
        ) { backStackEntry ->
            val gameId = backStackEntry.arguments?.getString("gameId")
            GameDetailsScreen(gameId = gameId ?: "")
        }
        
        composable("settings") {
            SettingsScreen()
        }
    }
}
```

---

##### Day 39-40: Final Polish & Documentation

**Task 3.5** : Polish final
- [ ] Animation tuning
- [ ] Performance optimization
- [ ] Memory leak checks
- [ ] Accessibility (TalkBack support)

**Task 3.6** : Documentation complète
- **Créer** : 
  - `docs/compose_migration_guide.md`
  - `docs/compose_components_library.md`
  - `docs/compose_best_practices.md`

---

### ✅ Deliverables Priority #3

- [x] 5+ composants migrés
- [x] GameDetailsScreen en Compose
- [x] Navigation unified
- [x] Performance 60fps maintained
- [x] Documentation complète
- [x] Migration guide pour futur

---

## 📊 Success Metrics

### KPIs Finaux (Semaine 8)

| Metric | Target | Check |
|--------|--------|-------|
| Material You extraction | < 100ms | [ ] |
| Dashboard load time | < 500ms | [ ] |
| Scroll FPS | 60 FPS | [ ] |
| App startup | < 2s | [ ] |
| Memory usage | < 200MB | [ ] |
| Crash rate | < 0.1% | [ ] |
| Code coverage | > 70% | [ ] |

---

## 🗂️ Files Created/Modified Summary

### Nouveaux Fichiers (~15)

```
pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/
├── util/
│   └── ThemeManager.kt (NEW)
├── ui/
│   ├── theme/
│   │   ├── Color.kt (NEW)
│   │   ├── Theme.kt (NEW)
│   │   └── Type.kt (NEW)
│   ├── screen/
│   │   ├── DashboardScreen.kt (NEW)
│   │   ├── DashboardViewModel.kt (NEW)
│   │   └── GameDetailsScreen.kt (NEW)
│   ├── components/
│   │   ├── ContinuePlayingSection.kt (NEW)
│   │   ├── FavoritesSection.kt (NEW)
│   │   ├── RecentlyAddedSection.kt (NEW)
│   │   ├── SystemsGrid.kt (NEW)
│   │   ├── GameCard.kt (NEW)
│   │   └── SaveStateCard.kt (NEW)
│   └── navigation/
│       └── RetroPlayNavigation.kt (NEW)
├── MainActivity.kt (NEW)
└── test/
    └── ThemeManagerTest.kt (NEW)
```

### Fichiers Modifiés (~5)

- `build.gradle` (dependencies)
- `AndroidManifest.xml` (launcher activity)
- `PhoenixGameDetailsActivity.kt` (dynamic theming)
- `PhoenixGameListActivity.kt` (integration)

---

## 🎯 Action Immédiate

**Prêt à commencer ?**

Je peux démarrer par :

✅ **Task 1.1** : Ajouter Palette API dependency au `build.gradle`  
✅ **Task 1.2** : Créer `ThemeManager.kt` avec tout le code

**Voulez-vous que je commence maintenant ?** 🚀
