# Implementation Plan - Priority #2: Dashboard Compose

## Goal
Implement a modern, Compose-based Home Dashboard as defined in Roadmap Priority #2.
This involves replacing the legacy Activity-based launcher with a `MainActivity` hosting a pure Compose `DashboardScreen`.

## User Review Required
> [!IMPORTANT]
> This is a major structural change. `MainActivity` (Compose) will become the new entry point of the application, replacing `PhoenixGameListActivity` (Legacy).

## Proposed Changes

### pkg/android/phoenix
#### [NEW] [MainActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
- New entry point extending `ComponentActivity`.
- Sets up `RetroPlayTheme`.
- Hosts `DashboardScreen`.

#### [NEW] [DashboardScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardScreen.kt)
- Main composable for the home screen.
- Layout:
  - **Header**: "RetroPlay" title + Settings icon.
  - **Continue Playing**: Horizontal list of recently played games.
  - **Favorites**: Horizontal list of favorite games.
  - **Recently Added**: Horizontal list of newly added ROMs.
  - **Systems Grid**: 2-column grid of available consoles.

#### [NEW] [DashboardViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardViewModel.kt)
- Manages UI state (`DashboardUiState`).
- Loads data asynchronously from `GameDataManager` and `PlaylistManager`.

#### [NEW] [UI Components]
- `ui/components/ContinuePlayingSection.kt`
- `ui/components/FavoritesSection.kt`
- `ui/components/RecentlyAddedSection.kt`
- `ui/components/SystemsGrid.kt`
- `ui/components/GameCard.kt` (Compose version)

#### [MODIFY] [AndroidManifest.xml](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/AndroidManifest.xml)
- Update `MainActivity` to be the `LAUNCHER` activity.
- Remove `LAUNCHER` intent filter from `PhoenixGameListActivity`.

## Verification Plan

### Automated Tests
- Run `./gradlew assembleAarch64Debug` to verify compilation.

### Manual Verification
1. **Launch App**: Verify it opens directly to the new `DashboardScreen`.
2. **Data Check**:
   - "Continue Playing" should show games found in `saves/`.
   - "Favorites" should show contents of `content_favorites.lpl`.
   - "Systems" should show all configured consoles.
3. **Navigation**: Click a game -> Verify it opens `PhoenixGameDetailsActivity` (Legacy Bridge).
