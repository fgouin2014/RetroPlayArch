# Polish & Performance: Phoenix UI Stability

This plan addresses the performance lag during startup (identified in logs as "Skipped 55 frames") and ensures full state persistence for Library filters across process deaths (e.g., when exiting RetroArch).

## Proposed Changes

### Dashboard Performance Optimization
#### [MODIFY] [DashboardViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardViewModel.kt)
- Parallelize `GameDataManager.enrichGames` calls using `async` / `awaitAll` or move them to a non-blocking background phase to prevent UI stutters during initial data loading.
- Ensure enrichment happens only once or is cached effectively.

### Library State Persistence
#### [MODIFY] [LibraryViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryViewModel.kt)
- Inject `SavedStateHandle`.
- Move transient filter state (search query, current letter, selected genre/year) to `SavedStateHandle`.
- This ensures that if a user is filtering games, launches one, and returns, their filter context is perfectly preserved even if the process was killed.

## Verification Plan

### Automated Verification
- **Build Verification**: Run `.\gradlew assembleAarch64Debug` to ensure no regression.
- **Log Audit**: Check for "Skipped frames" reduction in Logcat during startup.

### Manual Verification
- **Filter Persistence**:
    1. Open Library.
    2. Search for a game (e.g., "Contra").
    3. Filter by a genre.
    4. Launch the game.
    5. Quit RetroArch (process will die).
    6. Verify that the app returns to the Library with "Contra" and the genre filter still active.
