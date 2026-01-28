# Implementation Plan: Game Details Stability Fix

Fix the runtime crash and "infinite loading" on the Game Details screen.

## Proposed Changes

### [Component] UI Logic - Game Details

#### [MODIFY] [GameDetailsViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsViewModel.kt)
- **Error Handling**: Wrap the `viewModelScope.launch` block in a `try-catch` to prevent uncaught exceptions from crashing the thread or leaving the UI in a loading state.
- **Thread Safety**: 
    - Move `context.getSharedPreferences` and `uiState.value.copy` out of the background block or ensure they are used correctly.
    - Specifically fix the bug where `uiState.value.copy` was used inside `withContext(IO)`, replace it with a direct `_uiState.update` call.
- **Robust Palette Extraction**: Add a check for `game.screenshotPath` to avoid attempting palette extraction on empty paths.

## Verification Plan

### Automated Tests
- `./gradlew assembleAarch64Debug` (Compilation check)

### Manual Verification
1.  **Launch App**: Open RetroPlayArch.
2.  **Open Game Details**: Click on any game from the Dashboard or Library.
3.  **Verify Loading**: Ensure the details load correctly and the app does not crash.
4.  **Edge Case**: Try opening a game that you know has no screenshot.
