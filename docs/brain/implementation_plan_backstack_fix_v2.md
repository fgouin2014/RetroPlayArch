# Implementation Plan: Fix Navigation Backstack Loop

Address the issue where pressing "Back" from the `LibraryScreen` (List) incorrectly returns the user to the `GameDetailsScreen` (Details).

## Problem Analysis
When a game is selected from the `Dashboard`, it sets a `selectedGame` state in the `DashboardViewModel`. The `DashboardScreen` observes this state via a `LaunchedEffect` and triggers navigation to `Library` then `Details`.

However, the `selectedGame` state is never cleared. When the user navigates back to the `Dashboard`, the `LaunchedEffect` re-triggers (or the state transitions from Dashboard back to details), causing a navigation loop.

## Proposed Changes

### [Component] Navigation & State Management

#### [MODIFY] [MainActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
- Update `game_details` route's `onBackClick` to call `viewModel.clearSelectedGame()` before popping the backstack.

#### [MODIFY] [GameDetailsScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt)
- Add a `BackHandler` (or ensure `onBackClick` is sufficient) to clear the `selectedGame` state in the ViewModel when the user navigates back via system gestures/buttons.

## Verification Plan

### Manual Verification
1.  Launch the app to the **Dashboard**.
2.  Click a game (e.g., from "Recent" or "Favorites").
3.  Observe navigation to **Game Details** (passing through **Library**).
4.  Press the **System Back button** (or Swipe back).
5.  Confirm you are in the **Library** (List).
6.  Press the **System Back button** again.
7.  Confirm you are on the **Dashboard** and **STAY** there (no navigation loop).
8.  Repeat for "Surprise Me" (Shuffle) on the Dashboard.
