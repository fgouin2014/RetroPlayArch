# Implementation Plan - Cheat Blank Name Fix

The user reports that the first item in the cheat list has no name (invisible). This is likely caused by files named just `.cht` or files with blank base names being picked up by the browser.

## Proposed Changes

### [Component] Cheat System

#### [MODIFY] [CheatManager.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/cheat/CheatManager.kt)
- **Refine `findCheatVariants`**: Add a validation check to ensure `file.nameWithoutExtension` is not blank before adding it to the variants list.
- **Rationale**: Files like `.cht` (no prefix) or files with only invisible characters should not be displayed in the UI.

#### [MODIFY] [CheatViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatViewModel.kt)
- **Refine `refreshFilteredLists`**: Ensure filtering handles potential null/blank names gracefully (though filtering in Manager is primary).

## Verification Plan

### Manual Verification
1.  Navigate to a console with many cheats.
2.  Verify the first item in the list has a visible filename.
3.  Search for a game and ensure names are correctly rendered.
