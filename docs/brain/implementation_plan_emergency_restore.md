# Implementation Plan: Emergency Stability & Navigation Restore

Restore functional navigation and fix crashes in the Game Details screen.

## User Review Required

> [!IMPORTANT]
> This plan removes the "Library detour" when clicking a game from the Dashboard. Clicking a game will now go directly to the Details screen. Pressing back will return directly to the Dashboard.

## Proposed Changes

### [Component] Navigation - MainActivity

#### [MODIFY] [MainActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
- **Remove Backstack Priming**: In `DashboardScreen.onGameClick`, remove the call to `navController.navigate("library/${game.system}")`.
- **Direct Navigation**: Navigate directly to `game_details`.
- **Simplify State Guard**: Ensure `LaunchedEffect(selectedGame)` in `game_details` only pops if the state is null AND we are currently on that destination (to avoids race conditions).

### [Component] UI Logic - GameDetailsViewModel

#### [MODIFY] [GameDetailsViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsViewModel.kt)
- **Fix Thread Safety**:
  - Remove the large `withContext(IO)` block that wraps the entire initialization.
  - Wrap ONLY Palette extraction and heavy File I/O in `withContext(IO)`.
  - Perform state updates using `_uiState.update { ... }` on the Main thread.
  - Avoid reading `uiState.value` inside background blocks to prevent race conditions.
- **Robustness**: Ensure `context` is used safely and handle potential null games.

### [Component] UI Logic - LibraryViewModel

#### [MODIFY] [LibraryViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryViewModel.kt)
- Audit for similar thread-safety issues to prevent future regressions.

## Verification Plan

### Automated Tests
- `./gradlew assembleAarch64Debug` (Build check)

### Manual Verification
1.  **Navigation**: Dashboard -> Click Game -> Details -> Back -> Dashboard.
2.  **Navigation**: Library -> Click Game -> Details -> Back -> Library.
3.  **Stability**: Ensure no "Loading" hangs or crashes on the Details screen.
