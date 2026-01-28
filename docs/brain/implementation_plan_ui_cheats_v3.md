# Implementation Plan: UI Simplification & Cheat Search (v3)

Address user feedback by simplifying the Core Selector and enhancing the Cheat library.

## Proposed Changes

### [GameDetailsScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt) [MODIFY]
- **CoreSelectorDialog (Premium Refinement)**:
    - **Remove the "Footer"**: Delete the formal `confirmButton` and `dismissButton` from the `AlertDialog`.
    - **Integrated Checkbox**: Move the "Appliquer à toute la playlist" checkbox to the top of the dialog, immediately below the title, styled more subtly.
    - **Single-Click Selection**: Clicking a core in the list now immediately selects it, uses the current state of the "Apply to All" checkbox, and closes the dialog.
    - **Action Button UI**: Style the "INSTALLER UN CŒUR" button as a clean `TextButton` or subtle `OutlinedButton` at the bottom of the list.

### [CheatDialog.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatDialog.kt) [MODIFY]
- **Search Functionality**:
    - Add a `searchQuery` state.
    - Add a `TextField` above the `TabRow` to filter cheats.
    - Update lists to filter by description or code based on the query.

## Verification Plan

### Manual Verification
1. **Core Selector**:
    - Open the Core Selector in the Details screen.
    - Verify that clicking a core immediately closes the dialog and updates the selected core on the Details page.
    - Confirm the checkbox and footer buttons are gone.
2. **Cheat Search**:
    - Open the Cheat Dialog.
    - Type in the new search field.
    - Verify that both the "BIBLIOTHÈQUE" and "MES CODES" tabs filter their content accordingly.
