# Implementation Plan - Global Search (Cross-Console)

Enable searching for games across the entire collection (all playlists/consoles) instead of just the currently selected system.

## Proposed Changes

### [Component] Data Layer

#### [MODIFY] [LibraryViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryViewModel.kt)
- **New Mode**: `isGlobalSearch: Boolean`.
- **Global Indexing**: Implement a "Warm Up" cache that scans all `.lpl` files in the background.
- **Logic**: 
    - When `SearchShade` is active and "Global" toggle is ON, the search results will be drawn from the entire background index.
    - Result items will include a small console badge to identify origins.

### [Component] UI Layer

#### [MODIFY] [LibraryScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt)
- **Search Shade Update**:
    - Add a "Toute la bibliothèque" (All Library) Switch/Toggle in the shade.
    - Update `LibraryGameCard` to display the console logo if in Global search mode.

## Verification Plan

### Manual Verification
1.  Go to NES Library.
2.  Open Search Shade.
3.  Enable "Global Search".
4.  Search for "Sonic" (normally on Sega).
5.  **Verify**: Results from Genesis/Master System appear alongside NES games if present.
