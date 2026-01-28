# Legacy Feature & You-Theme Integration Plan

addressing critical gaps identified in the audit: Incomplete Dynamic Theming (You-Theme) and missing legacy features (Cheats, Save Browser, etc.).

## Proposed Changes

### 🎨 Theme Overhaul (You-Theme Fix)
#### [MODIFY] [RetroPlayTheme (Theme.kt)](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/theme/Theme.kt)
- Update to accept a `selectedTheme` preset (KITT, KARR, etc.) and an optional `DynamicColorScheme`.
- Dynamically build the `ColorScheme` based on these inputs.
#### [MODIFY] [MainActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
- Integrate global theme switching and status bar coloring.
#### [MODIFY] [GameDetailsScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt)
- Wrap the screen in a configured `RetroPlayTheme` using the extracted palette.

### 🕹️ Legacy Feature Integration
#### [NEW] [CheatViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatViewModel.kt)
- Manage state for Reference (RetroArch) and User cheats.
- Implement toggle, add, and save operations using `CheatManager`.
- Support variant resolution for auto-loading `.cht` files.
#### [NEW] [CheatDialog.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatDialog.kt)
- Two-tab interface: "Bibliothèque" (Reference) and "Mes Codes" (User).
- Interactive switches for cheat activation.
- "Add Custom Cheat" form.
#### [NEW] [SaveBrowserViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/SaveBrowserViewModel.kt)
- Manage file list for current game and directory browsing.
- Implement `delete`, `rename`, and `backup` operations.
- Handle state for current folder navigation.
#### [NEW] [SaveBrowserDialog.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/SaveBrowserDialog.kt)
- Two-tab interface: "Fichiers du Jeu" (Saves/States found via `scanGameSaves`) and "Explorateur" (Generic browsing).
- List view with file metadata (size, date) and screenshots for states.
- Contextual actions for each file.
#### [MODIFY] [GameDetailsScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt)
- Implement **Quick Load** Expandable List (slots with screenshots).
- Add "Gestion des Cheats" and "Explorateur de Sauvegardes".
- Add "Télécharger Miniatures" button.
- Make the Core Name clickable to swap cores.
#### [MODIFY] [LibraryScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt)
- Add "Custom Overlay" and "Sélecteur de Cœur par Playlist" in the TopAppBar actions.

## Verification Plan

### Manual Verification
- **Theme Test**: Change theme in settings, verify it applies globally. Open a game with rich art, verify the Detail page colors change.
- **Save/Cheat Test**: Manage saves and toggle cheats via the new dialogs.
- **Overlay Test**: Change overlay for a console and verify the RetroArch launch uses it.
