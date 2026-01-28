# Implementation Plan - Finalize Dashboard (Priority #2)

## Goal
Complete the "Home Dashboard" (Priority #2) by adding the missing **Recently Added** section.
An audit confirmed that `DashboardScreen`, `MainActivity`, and `DashboardViewModel` are already implemented, but the "Recently Added" UI component is missing, even though the data logic exists in the ViewModel.

## User Review Required
> [!NOTE]
> This is a "finishing touch" plan. The bulk of the Dashboard work was already completed in a previous session (detected via audit).

## Proposed Changes

### pkg/android/phoenix
#### [NEW] [RecentlyAddedSection.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/RecentlyAddedSection.kt)
- Create a Compose component similar to `ContinuePlayingSection`.
- Display a horizontal list of the most recent games.
- Use `GameCard` or a similar component for items.

#### [MODIFY] [DashboardScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardScreen.kt)
- Import `RecentlyAddedSection`.
- Add `item { RecentlyAddedSection(...) }` within the `LazyColumn`, between "Favorites" and "Systems".
- Pass `uiState.recentGames` to the section.

## Verification Plan

### Automated Tests
- Run `./gradlew assembleAarch64Debug` to verify compilation.

### Manual Verification
1. **Launch App**: Open the Dashboard.
2. **Check UI**: Verify a new "Recently Added" horizontal scroll list appears below "Favorites".
3. **Check Data**: Ensure it displays the most recent games (ViewModel logic `allGames.takeLast(10).asReversed()` suggests it should show 10 games).
