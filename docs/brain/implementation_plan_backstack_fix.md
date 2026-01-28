# Implementation Plan: Navigation Backstack Improvement

This plan addresses a navigation issue where pressing "Back" from the `GameDetailsScreen` (when opened via Dashboard or "Surprise Me") leads directly back to the Dashboard. The user expects to land in the `LibraryScreen` (Game List) for the corresponding system.

## Proposed Changes

### [Component] UI Navigation (`MainActivity.kt`)

#### [MODIFY] [MainActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
- Update the `onGameClick` handler within the `dashboard` composable route:
  - When a game is clicked, sequentially navigate to the library first, then to the details.
  - This "primes" the backstack so that `Details -> Library -> Dashboard`.

```kotlin
onGameClick = { game ->
    viewModel.setSelectedGame(game)
    // 1. Navigate to the library for this system first
    navController.navigate("library/${game.system}")
    // 2. Then navigate to the details
    navController.navigate("game_details")
}
```

## Verification Plan

### Manual Verification
1. **Surprise Me (Shuffle)**:
   - On the Dashboard, click the "Surprise Me" card.
   - Wait for `GameDetailsScreen` to open.
   - Press the Android Back button.
   - **Expected**: You should land on the `LibraryScreen` for the system of the randomly selected game.
   - Press Back again.
   - **Expected**: You should return to the Dashboard.

2. **Dashboard Section Click**:
   - On the Dashboard, click a game in "Continue Playing" or "Favorites".
   - Press Back from the details screen.
   - **Expected**: You should land on the `LibraryScreen` for that game's system.
