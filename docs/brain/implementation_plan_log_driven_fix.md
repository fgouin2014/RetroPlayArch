# Implementation Plan: Log-Driven UI & Launch Fix

This plan addresses the runtime failure where games do be not launching or the detail "card" (screen) fails to appear correctly. The primary cause identified is a race condition in state management and potential intent resolution issues.

## Proposed Changes

### [Component] UI & Navigation (Phoenix)

#### [MODIFY] [DashboardScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardScreen.kt)
- Remove `viewModel.clearSelectedGame()` from the `LaunchedEffect`. This clearing logic is causing a race condition where the state is wiped before the `GameDetailsScreen` can read it.
- Ensure `onGameClick` is only called once per selection.

#### [MODIFY] [MainActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
- Add `Log.d` diagnostics to `onGameClick` and `launchGame` to track state flow.
- Ensure the `selectedGame` property is not cleared prematurely.

#### [MODIFY] [RetroArchLauncher.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/RetroArchLauncher.kt)
- Add `Log.e` diagnostics for every critical step: 
    - Resolved Core Path
    - FileProvider Uri generation
    - Activity target resolution
- This will provide the "logs" the user is looking for if a launch fails.

## Verification Plan

### Automated Tests
- None available for UI flow.

### Manual Verification
1. **Dashboard Click**: Click a game card in the "Continue Playing" section. Verify it opens the `GameDetailsScreen` with correct data.
2. **Shuffle Launch**: Click the "Surprise Me" (Shuffle) card. Verify it opens a random game's details.
3. **Launch Intent**: Click "PLAY" in the details screen. Verify the game starts in RetroArch.
4. **Log Audit**: Run `adb logcat -s RetroArchLauncher:D PhoenixUI:D` during these actions to verify the diagnostic output.
