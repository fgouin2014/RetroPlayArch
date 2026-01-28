# Implementation Plan: Unified Global Search Navigation

Unify the Dashboard search experience by redirecting search queries to the Library's Global Search mode. This leverages the Library screen's advanced filtering, sorting, and alphabetic indexing for all global search results.

## Proposed Changes

### Dashboard Component

#### [MODIFY] [DashboardScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardScreen.kt)
- Update the `SearchBar` to navigate to the Library screen when a search is submitted or a suggestion is picked.
- Add a new callback `onGlobalSearch: (String) -> Unit` to the `DashboardScreen` parameters.
- Remove the inline results `LazyColumn` from the `SearchBar` if we decide to navigate immediately on text entry or just on "Search" action.
  - > [!TIP]
  - > Navigating on "Search" action (Keyboard Enter) is cleaner as it avoids abrupt transitions while typing.

### Library Component

#### [MODIFY] [LibraryViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryViewModel.kt)
- Update the state and `loadPlaylist` logic to support an initial search query and auto-enabling `globalSearchEnabled`.
- Ensure that if `systemName` is a special constant (e.g., "GLOBAL_SEARCH"), it initializes by searching all local playlists.

### Navigation

#### [MODIFY] [MainActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
- Update the `NavHost` to pass search parameters from `Dashboard` to `Library`.
- Define a clear route for "Global Search".

## Verification Plan

### Automated Tests
- Run `./gradlew assembleAarch64Debug` to ensure no regression in navigation or state handling.

### Manual Verification
- Type a query in the Dashboard search bar.
- Press "Enter" on the keyboard.
- Verify the app navigates to the Library screen.
- Verify the Library screen has "Global" mode enabled and results are filtered by the query.
- Verify "Back" navigation returns to the Dashboard.
