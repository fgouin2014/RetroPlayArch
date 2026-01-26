# Walkthrough - Performance & Caching

I have implemented a comprehensive Caching Layer to solve the navigation lag issues.

## Changes

### 1. Playlist Manager Caching
-   **Old Behavior**: Re-read all `.lpl` files from disk every time `loadPlaylists()` was called.
-   **New Behavior**: Stores parsed playlists in memory (`cachedPlaylists`).
-   **Invalidation**: Automatically clears cache when a Favorite is added/removed or a Core is updated.

### 2. Game Data Caching
-   **Old Behavior**: Re-parsed all games from playlists every time a system was opened.
-   **New Behavior**: Uses a `ConcurrentHashMap` (`playlistCache`) to store game lists by system name.
-   **Global Cache**: `cachedAllGames` stores the flattened list for Global Search.

### 3. Smart Refresh
-   Added `refreshLibrary()` to `LibraryViewModel`.
-   This allows the app to "Force Refresh" if data ever gets stale, though the automatic invalidation handles most cases.

## Verification
-   **Navigation**: Switching between Dashboard and Library should now be near-instant after the first load.
-   **Favorites**: Adding a game to favorites triggers a cache wipe, ensuring the "Favorites" list is always up-to-date.
