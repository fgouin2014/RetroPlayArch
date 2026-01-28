# Plan d'Implémentation : Polish & Port (Pérennisation Phoenix)

Ce plan vise à sublimer l'interface "Phoenix" sans modifier sa structure complexe actuelle (Shade Filters, Category Explorer, Alpha Banner).

## 🛡️ Principes de Modification
- **Zéro Régression** : On ne touche pas à l'arborescence du `Scaffold` ni aux flux de données des ViewModels.
- **Surgical Polish** : Les modifications visuelles sont appliquées via des Modifiers ou des changements de styles locaux.

### [Component Name] [PHOENIX UI REFINEMENT]

- **Game Details Reorganization (v2)**: 
    - **Top Badges**: Add Genre, Players, and Year badges immediately below the title for quick scanning.
    - **Bottom Technical Section**: Maintain Manufacturer, Developer, Publisher, and Interactive Core in the technical section under the description.
    - **Visual Hierarchy**: Keep the top badges simple and the bottom technical badges as a comprehensive technical summary.
- **Scale Animation** : Ajouter un `animateFloatAsState` sur le facteur d'échelle (0.98f au clic).
- **Glassmorphism** : Transformer le `Box` du titre (ligne 97) en une `Surface` avec :
    - `color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)`
    - `Modifier.blur(8.dp)`
- **Fine Borders** : Ajouter `border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))` au `Card` principal.

## Proposed Changes

### 💎 Phase 46 : You-Theme Polish (PRIORITÉ 1)

#### [MODIFY] [GameCard.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/GameCard.kt)
- **Dynamic Color** : Utiliser `ThemeManager` pour extraire la palette et l'appliquer à la bordure et à l'ombre (`ambientColor`).

#### [MODIFY] [GameDetailsScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt)
- **Header Glass** : Appliquer un flou sur l'overlay de titre et de métadonnées.
- **Surgical Borders** : Ajouter des bordures fines de 0.5dp sur les badges de métadonnées et les boutons de commande.
- **Dynamic Shadow** : Appliquer une ombre dynamique colorée sur le bouton "PLAY" principal.

---

### 🧱 Phase 44 : Porting Legacy Features (PRIORITÉ 2)

#### [MODIFY] [LibraryScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt)
- **Random FAB** : Ajouter un bouton "Shuffle" dans la colonne des FAB existants (ligne 257).
- **Navigation** : Lier le `onRandomClick` à une nouvelle fonction `selectRandomGame` dans le ViewModel.

#### [MODIFY] [GameDetailsScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt)
- **Enriched Metadata** : Afficher explicitement "Développeur: X" et "Éditeur: Y" sous le bloc de badges actuel.
- **Gallery Access** : Ajouter un bouton "GALERIE" à côté de "CHEATS" et "SAVES" pour ouvrir un visualiseur plein écran.

## Verification Plan

### Manual Verification
1.  **Visual Audit** : Parcourir la Library et vérifier que les cartes ont des bordures fines et un effet de flou sur le titre.
2.  **Tactile Audit** : Cliquer sur une carte et vérifier l'animation de "scale" (zoom arrière léger).
3.  **Feature Audit** : Vérifier que le "Search Shade", l' "Alphabet Banner" et le "Category Explorer" fonctionnent toujours parfaitement.
4.  **Details Audit** : Vérifier que le bouton "PLAY" a une ombre colorée correspondant au jeu.
