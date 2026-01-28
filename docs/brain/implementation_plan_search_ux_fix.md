# Implementation Plan: Auto-Clear Search UX

Improve user experience by automatically clearing search inputs after a selection is made in the Library or Cheat screens.

## Proposed Changes

### [CheatViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatViewModel.kt) [MODIFY]
- **Variant Selection Logic**:
    - Update `installVariant` to reset the `searchQuery` to an empty string.
    - This ensures that after a user searches for and selects a `.cht` file, the actual cheats list is shown fully without being filtered by the file search term.

### [MainActivity.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt) [MODIFY]
- **Library Navigation**:
    - When a game is selected in the `LibraryScreen` (triggering navigation to the Details page), call `libraryViewModel.search("")`.
    - This resets the library state so that returning to it shows the full collection.

## Verification Plan

### Manual Verification
1. **Library Search**:
    - Open Library, search for "Mario".
    - Click on "Super Mario World".
    - Go back to the Library.
    - Verify the search bar is empty and all games are visible.
2. **Cheat Search**:
    - Open Cheat Dialog, search for "USA" in the variants list.
    - Select a "USA" cheat file.
    - Verify the search bar is cleared and all cheats from that file are visible.
