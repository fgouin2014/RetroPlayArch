# Implementation Plan - Cheat Logic & Visibility Fix

The user reports that cheats are not detected when opening from "Continue Playing" or "Favorites". This is due to the `systemName` being incorrectly set to "content_history" or "content_favorites" instead of the actual console name. Additionally, the user wants to remove automatic game-name matching in favor of manual selection within the console's cheat directory.

## Proposed Changes

### [Component] Data Management

#### [MODIFY] [GameDataManager.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/GameDataManager.kt)
- Improve `resolvedSystem` logic in `createGameItem`.
- **FALLBACK**: If `playlistName` is special and `item.db_name` is empty, attempt to resolve the system from the ROM file path (e.g., checking for known console folder names like "nes", "sfc", "gba" in the path).
- This ensures `GameItem.system` is always a valid RetroArch system name (e.g. "Nintendo - Game Boy Advance").

### [Component] Cheat System

#### [MODIFY] [CheatViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatViewModel.kt)
- Update `loadCheats` logic.
- **Change**: Even if a reference cheat file is found, do NOT automatically set it as the exclusive source if `browsingVariants` is the desired default, OR ensure the "Variants" list is shown first if there are multiple possibilities.
- **Requirement**: "Remove automatic selection of game name". I will default `browsingVariants` to `true` if there are matching variants, allowing the user to pick explicitly. If exactly one variant matches perfectly and the user preferred auto-load before, I'll keep it as a fallback but allow "Back" to work better.

#### [MODIFY] [CheatDialog.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatDialog.kt)
- Ensure total console filtering is preserved.
- Ensure "RETOUR" (Back) button is always visible when browsing files to allow re-selection.
- Ensure layout expansion with `weight(1f)`.

## Verification Plan

### Manual Verification
- Launch a game from "Continue Playing".
- Open Cheat Dialog.
- Verify that variants for the CORRECT console (e.g. GBA) are shown even if the game was launched from history.
- Verify that the user can pick a `.cht` file manually from the list.
- Verify that "Back" works to change the file.
