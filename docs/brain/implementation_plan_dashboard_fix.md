# Fix: Dashboard to Details Enrichment

This plan addresses the issue where games clicked from the "Continue Playing" or "Favorites" sections of the dashboard have unpopulated details (missing cores, cheats, etc.).

## Problem
Games in `content_favorites.lpl` and `content_history.lpl` often have missing or generic `db_name` entries. When `GameDataManager` converts them to `GameItem`, the `system` field becomes "content_favorites" or "content_history". Since `CoreMapping` doesn't know these systems, no compatible cores are shown in the Details screen.

## Proposed Changes

### [GameDataManager](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/GameDataManager.kt)

- Implement a path-to-system mapping during full library loading.
- Add an enrichment step for History and Favorites to lookup the original system.

### [DashboardViewModel](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardViewModel.kt)

- Ensure History and Favorites are enriched using the newly indexed system data.

### [GameDetailsViewModel](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsViewModel.kt)

- Fix `toggleFavorite` to pass the *actual* system name as `db_name` instead of a generic string.

## Verification Plan

### Manual Verification
- Launch a game from "Continue Playing".
- Verify that the Details screen correctly shows compatible cores (e.g., Snes9x for an SNES game).
- Verify that the System name displayed in Details is the real console name, not "content_history".
- Repeat for a game launched from "Favorites".
