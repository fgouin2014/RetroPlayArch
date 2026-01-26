# Implementation Plan: Unified Settings Hub (with Icons)

Consolidate configuration into a unified "Settings" (Gear) menu with clear icons across all main screens.

## Proposed Changes

### [LibraryScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt) [MODIFY]
- **Icon-Rich Gear Menu**:
    - Remove standalone "Layers" (Overlay) icon.
    - Transform Gear icon into a `DropdownMenu`.
    - **Menu Entries (with Leading Icons)**:
        - **Sélecteur d'Overlay**: Use `Icons.Default.Layers`.
        - **Paramètres Phoenix**: Use `Icons.Default.Settings`.

### [GameDetailsScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt) [MODIFY]
- **Consistent Settings Access**:
    - Add a `SmallFloatingActionButton` in the header (next to the heart).
    - Icon: `Icons.Default.Settings` (Gear).
    - Interaction: 
        - Option A: Direct navigation to Phoenix Settings.
        - Option B (Unifié): Dropdown with "Paramètres Phoenix" (Icon: `Settings`).
    - *Decision*: Use a direct button for now as it only has one destination, but styled to match the "Settings" intent.

### [GameDataManager.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/GameDataManager.kt) [MODIFY]
- **Deduplication**:
    - Apply `distinctBy { it.path }` in `loadContinuePlaying`.

## Verification Plan

### Manual Verification
1. **Library Menu**: Verify the Gear button shows a dropdown with icons for "Overlay" and "Settings".
2. **Details Header**: Verify the new Gear button next to the heart navigates correctly.
3. **Dashboard**: Verify the "Continue Playing" list has no duplicate games.
