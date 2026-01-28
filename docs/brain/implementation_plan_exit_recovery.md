# Implementation Plan: Fix Black Screen on Exit (State Recovery)

This plan addresses the "known bug" where the screen remains black after quitting RetroArch. 

## Problem Description
When RetroArch quits, it often calls `System.exit(0)`, which kills the application process. When Android restores the app, the `MainActivity` backstack is preserved, but the `DashboardViewModel` loses its transient state (the `selectedGame`). Because the `game_details` screen depends on this state, it renders an empty black screen when restored.

## Proposed Changes

### [Component] Core Data Models

#### [MODIFY] [GameItem.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/GameItem.kt)
- Add `kotlinx.parcelize.Parcelize` and implement `Parcelable`.
- This allows the `GameItem` to be saved into the activity/viewmodel saved state.

#### [MODIFY] [SaveStateItem.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/SaveStateItem.kt)
- Add `@Parcelize` and implement `Parcelable`.

### [Component] UI Logic & ViewModels

#### [MODIFY] [DashboardViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardViewModel.kt)
- Inject `SavedStateHandle` into the constructor.
- Use `savedStateHandle.getStateFlow<GameItem?>("selected_game", null)` for the `selectedGame` state.
- Update `setSelectedGame` and `clearSelectedGame` to use the `savedStateHandle`.

#### [MODIFY] [MainActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
- Add a safety check in the `game_details` route: if `selectedGame` remains null even after state restoration attempts, automatically pop the backstack to return to the Dashboard.

### [Component] Build Configuration

#### [MODIFY] [build.gradle](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/build.gradle)
- Add `apply plugin: 'kotlin-parcelize'` to the plugins section.

## Verification Plan

### Manual Verification
1. **Normal Launch & Return**:
   - Start any game.
   - Quit RetroArch via its internal menu.
   - **Expected**: You should return to the `GameDetailsScreen` with the game info still visible (no black screen).

2. **Simulated Process Death**:
   - Open a game's details.
   - Use `adb shell am kill com.retroplayarch` (or `.aarch64`) while the app is in background.
   - Return to the app.
   - **Expected**: The app should restore the `GameDetailsScreen` correctly.

3. **Log Audit**:
   - Check Logcat for "MainActivity onCreate" and "MainActivity onResume".
   - Verify that even if "onCreate" is called (recreation), the data is present.
