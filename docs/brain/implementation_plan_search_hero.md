# Implementation Plan: Dashboard Action Center & Genre Discovery

Restore the lost "Genre" discovery cards and unify them with "Quick Search" and "Surprise Me" into a single, premium "Action Center" on the Dashboard.

## Proposed Changes

### Dashboard Component

#### [MODIFY] [DashboardScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardScreen.kt)
- **Remove** the `SearchBar` and its related `isSearchActive` state.
- **Implement** `ActionHeroGallery`:
  - **Quick Search Card**: Big card that navigates to Library Global Search (`search_open=true`).
  - **Surprise Me Card**: Medium card tucked next to search or in a row.
  - **Genre Cards**: A horizontal scrollable list of chips or small cards (e.g., "Action", "RPG", "Platformer").
- **Layout**: Place the high-impact cards (Search/Surprise) at the very top, followed by the Genre row.

#### [MODIFY] [MainActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
- Add a new callback `onGenreSelect: (String) -> Unit` to `DashboardScreen`.
- Navigation: `library/Any?global=true&genre=$genre`.

### Continue Playing Component

#### [MODIFY] [ContinuePlayingSection.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/ContinuePlayingSection.kt)
- **Remove** `ShuffleCard` and its usage.

## Verification Plan

### Automated Tests
- Run `./gradlew assembleAarch64Debug` to verify no compilation errors.

### Manual Verification
1. Dashboard: Verify the SearchBar is removed.
2. Dashboard: Verify the Action Center is present at the top.
3. Quick Search: Verify clicking navigates to Library with search open.
4. Surprise Me: Verify it launches a random game.
5. Genres: Verify clicking a genre card (e.g., "RPG") navigates to Library filtered by that genre.
6. Continue Playing: Verify the shuffle card is no longer in the row.
