# Implementation Plan - Manual Cheat Browser

The user wants the cheat browser to open the correct console directory but show **all** available cheat files instead of auto-filtering by the game name. Search should be context-aware (files vs. codes).

## Proposed Changes

### [Component] Cheat System

#### [MODIFY] [CheatManager.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/cheat/CheatManager.kt)
- **Modify `findCheatVariants`**: Remove the `baseName` filtering logic. 
- **Effect**: It will now return all `.cht` files within the system's cheat directory (Internal and External).

#### [MODIFY] [CheatViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatViewModel.kt)
- **Refine `refreshFilteredLists`**: 
    - If `browsingVariants` is true, `searchQuery` filters the `availableVariants` (file names).
    - If `browsingVariants` is false, `searchQuery` filters the `referenceCheats` and `userCheats` (descriptions/codes).
- **Ensure `isLoading` State**: Ensure it properly resets when switching views.

#### [MODIFY] [CheatDialog.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatDialog.kt)
- Update Search Bar placeholder dynamically: "Rechercher un fichier..." vs "Rechercher un code...".
- Ensure the "MODIFIER LA SOURCE" button and "RETOUR" button cleanly toggle the view without losing the search context if desired, or clearing it explicitly for clarity.

## Verification Plan

### Manual Verification
1.  Open Cheats for any game.
2.  **Verify**: You see the full list of `.cht` files for that console (e.g. hundreds of NES cheats).
3.  **Search**: Type "Mario" in the search bar. It should filter the FILE list.
4.  **Select**: Pick a file. The view switches to the list of cheats.
5.  **Search**: Type "Infinite". It should now filter the codes WITHIN that file.
6.  **Back**: Click "RETOUR". You should be back at the full file list.
