# Implementation Plan: Premium UI Refinement & Cheat Search (v5)

Improve aesthetics of the Core Selector while preserving all functionality, and add cheat search.

## Proposed Changes

### [GameDetailsScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt) [MODIFY]
- **CoreSelectorDialog (Aesthetic Overhaul)**:
    - **Remove Standard Footer**: Use `null` for `confirmButton` and `dismissButton` in the `AlertDialog` to gain full control over the layout.
    - **Integrated Footer Card**: Place the checkbox ("Appliquer à toute la playlist") and the "APPLY" action within a styled `Surface` at the bottom of the dialog's `Column`.
    - **Keep All Logic**: Ensure the checkbox still controls the `applyToPlaylist` state, and the "APPLY" button correctly triggers `onCoreSelected` with the persistence flags.
    - **Visual Polish**: Use better spacing, custom button shapes, and themed colors to match the "Phoenix" aesthetic.

### [CheatDialog.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatDialog.kt) [MODIFY]
- **Search Bar**:
    - Add a `TextField` search bar at the very top of the dialog (below the title).
    - Implement real-time filtering for both the "BIBLIOTHÈQUE" and "MES CODES" tabs.
    - Ensure the search query is preserved when switching tabs.

## Verification Plan

### Manual Verification
1. **Core Selector**:
    - Open the dialog.
    - Verify that the checkbox and Apply button look "integrated" and not like standard system buttons.
    - Confirm that choosing a core + clicking Apply still works as expected (updates core, potentially updates playlist).
2. **Cheat Search**:
    - Open the Cheat Dialog.
    - Type search terms and confirm items are filtered correctly on both tabs.
