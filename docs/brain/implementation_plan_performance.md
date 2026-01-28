# Implementation Plan - Performance Optimization & Caching

The user reported that loading between Views is generally slow.
The audit revealed that `PlaylistManager` re-reads all `.lpl` files from disk every time a playlist is requested, and `GameDataManager` re-parses game lists on every navigation.

## Proposed Changes

### [Component] Data Layer

#### [MODIFY] [PlaylistManager.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/PlaylistManager.kt)
- **Implement Caching**:
    -   Add `private var cachedPlaylists: List<LplPlaylist>? = null`.
    -   Update `loadPlaylists` to return `cachedPlaylists` if available.
    -   Add `fun clearCache()` to invalidate cache (used when Favorites change).
    -   Update `toggleFavorite` to call `clearCache()` (or update cache locally).

#### [MODIFY] [GameDataManager.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/GameDataManager.kt)
- **Implement Playlist Item Caching**:
    -   Add `private val playlistCache = java.util.concurrent.ConcurrentHashMap<String, List<GameItem>>()`.
    -   Update `loadGamesByPlaylist` to check `playlistCache` first.
    -   Add `fun clearCache()` to wipe both `playlistCache` and `cachedAllGames`.
-   **Optimize Loading**:
    -   Ensure `loadAllGames` uses `PlaylistManager`'s new cached response.

### [Component] UI Layer

#### [MODIFY] [LibraryViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryViewModel.kt)
-   **Force Refresh**:
    -   Add a `refresh()` function that calls `GameDataManager.clearCache()` and `PlaylistManager.clearCache()`.
    -   (Optional) Expose this via a Pull-to-Refresh or Menu option if requested later.

## Verification Plan

### Manual Verification
1.  **Initial Load**: Open "Nintendo - SNES". Observe loading time (e.g. ~1-2s).
2.  **Cached Load**: Go Back. Open "Nintendo - SNES" again.
    -   **Expected Result**: Instant load (<100ms).
3.  **Favorites**: Add a game to Favorites.
    -   Verify Favorites list updates (Cache invalidation works).
