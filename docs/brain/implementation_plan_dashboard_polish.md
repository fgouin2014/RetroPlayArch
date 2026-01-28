# Plan d'Exécution : Dashboard Ultimate Polish (Phase 50)

Ce plan détaille l'implémentation étape par étape des 6 points de peaufinage du Dashboard proposés.

## 🛡️ Principes de Modification
- **Approche Itérative** : Une étape à la fois avec validation build/install.
- **Cohérence Design** : Réutiliser les composants `MetadataBadge` et les styles "Phoenix Premium".

## Proposed Changes

### 🔍 50.1 : Global Search Bar
- **Composant** : Intégrer un `DockedSearchBar` ou une zone de saisie stylisée dans le `TopAppBar` du `DashboardScreen`.
- **Logique** : Connecter à la recherche globale du `DashboardViewModel` (nécessite l'implémentation du filtrage multi-playlists).

### 💎 50.2 : System Cards Premium
- **Fichier** : [SystemsGrid.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/SystemsGrid.kt)
- **Scale Animation** : Ajouter `animateFloatAsState` (0.98f).
- **Fine Borders** : Appliquer `BorderStroke(0.5.dp)`.
- **Dynamic Shadows** : Ajouter des ombres basées sur la couleur dominante du logo ou du système.

### 🎲 50.3 : "Surprise Me" (Shuffle) Card
- **Fichier** : [DashboardScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardScreen.kt)
- **Design** : Ajouter une carte spéciale au début de la section "Continue Playing".
- **Action** : Sélectionner un jeu au hasard dans `allGames`.

### 📊 50.4 : Statistics Banner
- **Composant** : Créer un `StatsBanner` horizontal sous le titre.
- **Données** : Compte total de jeux, Heures totales (somme de `runtimeSeconds` de toutes les playlists).

### ✨ 50.5 : Dynamic Mesh Gradient Background
- **Design** : Utiliser un `Box` avec un `Brush` de type `SweepGradient` ou `LinearGradient` animé derrière le `Scaffold`.

### ⏱️ 50.6 : Save State Status Icons
- **Composant** : Ajouter un petit point vert ou un icône "Rec" sur les cartes de la section "Continue" si une sauvegarde automatique récente existe.

## Verification Plan
### Automated
- `./gradlew assembleAarch64Debug` après chaque étape.
### Manual
- Vérification visuelle sur l'appareil après installation.
