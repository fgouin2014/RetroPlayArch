# Implementation Plan: Fix Dashboard Playtime Badge

Correct the calculation and formatting of the total playtime on the Dashboard.

## Proposed Changes

### Playlist & Game Data

#### [MODIFY] [PlaylistManager.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/PlaylistManager.kt)
- **Add `play_count`**: Add `play_count` field to `LplItem` data class to capture launch frequency from RetroArch playlists.

#### [MODIFY] [GameItem.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/GameItem.kt)
- **Add `playCount`**: Add `playCount: Int` to `GameItem` to store and expose the metric.

#### [MODIFY] [GameDataManager.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/GameDataManager.kt)
- **Propagate Data**: Ensure `playCount` is correctly populated during `GameItem` creation in `createGameItem`.

### Dashboard Logic & UI

#### [MODIFY] [DashboardViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardViewModel.kt)
- **Fix `shuffleAndLaunch`**: Change return type to `GameItem?` to allow the UI to trigger navigation after selection.
- **Fix Extraction**: Correct the logic that extracts playtime and genres.
- **Calculate Advanced Aggregations**:
    - **Total Sessions**: Sum of `playCount` across all games.
    - **Most Played System**: The system with the highest total runtime.
    - **Most Played Genre**: The genre with the highest total runtime (weighted by playtime).
- **Correct Formatting**: Format `totalPlaytime` using hours and minutes (e.g., "42h 15m") instead of just hours.
- **Accuracy**: Ensure `sumOf` is correctly aggregating all game runtimes using granular seconds.

#### [MODIFY] [DashboardScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardScreen.kt)
- **Fix Shuffle Click**: Update the `ActionHeroGallery` callback to call `onGameClick` with the game returned by `viewModel.shuffleAndLaunch()`.
- **Update StatsBanner**: Add a third statistic item for "Sessions" (Total Play Count) or "Most Played" to the Dashboard.
- **Update Layout**: Ensure the `StatsBanner` handles three items gracefully.

## Verification Plan

### Automated Tests
- Run `./gradlew assembleAarch64Debug` to verify compilation.

### Manual Verification
1.  Launch the application.
2.  Check the "Temps de Jeu" badge on the Dashboard.
3.  Verify it shows a sensible value (e.g., "0h 15m" instead of a raw Pair string like "(0, [...])h").
4.  Play a game for a minute, return to Dashboard, and see if it updates (requires reloading data, which happens on `onStart` or similar in `MainActivity`).
