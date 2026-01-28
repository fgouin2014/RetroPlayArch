# Implementation Plan - Auto-Collapse UX Refinement

This plan refines the retractable header actions behavior to ensure a clean interface and efficient workflow.

## Proposed Changes

### 🎨 UI/UX Behavior Refinement
Ensure header actions start hidden and minimize themselves after use.

#### [MODIFY] [LibraryScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt)
- **Default State**: Change `actionsExpanded` initialization to `false`.
- **Auto-Collapse**:
    - Update `Alphabet` toggle: call `viewModel.toggleAlphabet()` then `actionsExpanded = false`.
    - Update `Category Explorer` toggle: call `viewModel.toggleCategoryExplorer()` then `actionsExpanded = false`.
    - Update `Search` toggle: call `viewModel.toggleSearch()` then `actionsExpanded = false`.

#### [MODIFY] [GameDetailsScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt)
- **Default State**: Change `actionsExpanded` initialization to `false`.
- **Auto-Collapse**:
    - Update `Favorite` toggle: call `viewModel.toggleFavorite()` then `actionsExpanded = false`.
    - Update `Gear Menu` items: inside `Sélecteur de Cœurs`, `Sélecteur d'Overlay`, and `Paramètres Phoenix`, ensure `actionsExpanded = false` is called along with closing the dropdown menu.

## Verification Plan

### Manual Verification
1.  **Default State**: Open Library/Details and verify the actions are tucked away (chevron pointing left/right correctly).
2.  **Auto-Collapse**: 
    - Click Chevron -> Click Search -> Verify search shade opens AND the action buttons disappear.
    - Click Chevron -> Click Favorite -> Verify favorite status toggles AND action buttons disappear.
3.  **Dropdown Interactions**: Ensure the retractable bar closes even when an item is selected from the nested gear menu.
