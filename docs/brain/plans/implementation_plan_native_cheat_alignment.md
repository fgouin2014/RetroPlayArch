# Implementation Plan - Native Cheat Alignment

This plan aligns the Phoenix cheat system with the native C/C++ core behavior of RetroArch, while preserving the user's preferred manual browser.

## Proposed Changes

### [Component] Data Layer

#### [MODIFY] [AssetsDownloader.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/AssetsDownloader.kt)
- Ensure `getCheatsPath` is robust and respects potential `retroarch.cfg` path changes dynamically.

#### [MODIFY] [CheatManager.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/cheat/CheatManager.kt)
- Add a helper function `getNativeMatchedFilename(gamePath)` that returns `File(gamePath).nameWithoutExtension + ".cht"`.

### [Component] UI Layer

#### [MODIFY] [CheatViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatViewModel.kt)
- **Logic**: During `initialize`, if no active cheat file exists (`referenceCheats.isEmpty()`):
    - Check if the "Native Match" (`[ROM_BASENAME].cht`) exists in the console library.
    - If yes: Automatically call `installVariant` to load it directly.
    - If no: Stay in `browsingVariants = true` (Manual Browser).

#### [MODIFY] [CheatDialog.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatDialog.kt)
- In the file browser list, if a file's name matches `getNativeMatchedFilename` exactly:
    - Display a premium badge: **"MATCH NATIF / AUTO"**.
    - This clearly distinguishes the "cleaned" official file from historical archives like `(Game Genie)`.
- **Search Context**: Ensure searching "Game Genie" still works to find the alternative files.

## Verification Plan

### Manual Verification
1.  Check `retroarch.cfg` path for cheats.
2.  Open Cheat menu for a game. 
3.  Ensure the file matching the ROM name stands out in the list.
4.  Verify that changes to the cheat path in settings (via Phoenix or RetroArch) are reflected in the browser.
