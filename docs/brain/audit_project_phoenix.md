# 🦅 Audit Projet : Architecture Phoenix UI (RetroPlayArch)

Cet audit documente l'état actuel de l'interface moderne "Phoenix" pour garantir qu'aucune régression n'est introduite lors du polissage final.

## 📱 Écrans Principaux (Compose)

### 📚 Library Screen (`LibraryScreen.kt`)
Interface de navigation dans la collection de jeux.
- **TopAppBar Dynamique** : Affiche le logo de la console (`resolveConsoleLogo`) avec un menu déroulant pour changer de système.
- **Filter Shade (`LibraryFilterShade`)** :
    - Recherche textuelle (`searchQuery`).
    - Toggle Global Search (Public/Home icons).
    - Filtres par Genre et par Année (DropdownMenu + FilterChip).
- **Category Explorer (`CategoryExplorer`)** : Vue horizontale pour naviguer par catégories (Genres, Années, Joueurs).
- **Bannière Alphabétique (`AlphabetBanner`)** : Grille de lettres (A-Z, #) permettant de filtrer instantanément la liste par initiale.
- **Navigation Flux** : Gère les callbacks vers les réglages Phoenix, le sélecteur d'overlays, et les détails de jeux.
- **Pagination** : Utilise un `PaginationFooter` personnalisé.

### 🎮 Game Details Screen (`GameDetailsScreen.kt`)
Page riche d'informations sur un jeu spécifique.
- **Parallax Header** : Image de screenshot avec dégradé et bouton de téléchargement de médias.
- **Dynamic Theme** : Utilise `RetroPlayTheme` avec extraction de palette via `ThemeManager`.
- **Metadata Flow** : Badges pour Genre, Joueurs, et Date de sortie.
- **Quick Load** : Liste extensible (`AnimatedVisibility`) des Save States avec previews (`SaveStateCard`).
- **Quick Actions** : Accès direct aux dialogues de Cheats et Gestionnaire de Save spécialisé.
- **Launch Logic** : Bouton "PLAY" fixe dans le `bottomBar` (Scaffold).
- **Metadata Flow** : Badges pour Genre, Joueurs, Date de sortie, et **Sélecteur de Cœur** (Badge interactif situé sous la description).

## 🧩 Composants Partagés (`ui.components`)
- `GameCard` : Le composant de base pour la grille (Image + Badge système + Titre compact).
- `MetadataBadge` : Petit badge stylisé pour les informations RDB.
- `CoreSelectorDialog` : Gestion complexe de la sélection des cœurs par jeu ou par playlist.
- `PaginationFooter` : Barre de navigation entre les pages avec indicateurs.

## 🧠 Logique & Données
- **`LibraryViewModel`** : État (`LibraryUiState.Success`) contenant les listes filtrées, les métadonnées, et les flags d'affichage (alphabetOpen, searchOpen).
- **`ThemeManager`** : Extraction de palette Palette API avec cache pour une fluidité maximale.
- **`RDBManager`** : Chargement paresseux (Lazy) des métadonnées pour éviter les lags au démarrage.

## 🛡️ Stratégie Anti-Régression (Phase 46)
Le polissage à venir sera **chirurgical** :
1.  **Décoration uniquement** : Ajout de styles (`Modifier.blur`, `BorderStroke`) sur les composants existants.
2.  **Respect des Flux** : Aucune suppression de fonctions ou de champs dans les ViewModels ou UiStates.
3.  **Intégrité Layout** : Conservation de la structure `Scaffold` et des `AnimatedVisibility` actuels.
