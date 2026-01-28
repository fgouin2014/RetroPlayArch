# Implementation Plan: Stability Recovery & Navigation Restoration

Address regressions where Game Details pages crash and the back navigation system is distorted.

## User Review Required

> [!IMPORTANT]
> This plan reverts the "backstack priming" logic (Dashboard -> Library -> Details) to restore the natural "Dashboard -> Details" flow. Users will go back to the Dashboard when clicking a game from the Dashboard.

## Proposed Changes

### [Component] Navigation - Restoration

#### [MODIFY] [MainActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
- **Restore Natural Flow**: In `DashboardScreen.onGameClick`, remove the extra `navController.navigate("library/${game.system}")` call.
- **Direct Navigation**: Navigate directly from Dashboard to `game_details`.
- **State Guard**: Refine the `LaunchedEffect` in `game_details` to handle the back navigation clearing of `selectedGame` gracefully.

### [Component] ViewModel - Stabilization

#### [MODIFY] [GameDetailsViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsViewModel.kt)
- **Safe Initialization**:
  - Remove the global `withContext(IO)` block inside `initialize`.
  - Wrap ONLY Palette extraction and heavy File I/O in `withContext(IO)`.
  - Keep state updates (`_uiState.update`) and `PackageManager` calls (via `CoreDownloader`) on the Main thread to avoid crashes.
- **Robustness**: Add null/empty checks for `screenshotPath` before palette extraction.

## Verification Plan

### Automated Tests
- Run `./gradlew assembleAarch64Debug` to ensure compilation.

### Manual Verification
1.  **Navigation Check**: On the Dashboard, click a game. Verify it goes to Details. Press back. Verify it returns to the Dashboard.
2.  **Stability Check**: Navigate to Game Details for multiple games. Verify it never "plants" (crashes).
3.  **Library Check**: Go to the Library, click a game. Verify it goes to Details. Press back. Verify it returns to the Library.
