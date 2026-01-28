# Phase 48: Metadata Enrichment (RDB Integration)

## Goal
Populate `GameItem` metadata fields (Developer, Publisher, Genre, Release Date, Description) by querying the LibRetro Database (`.rdb`) files, leveraging the existing `RDBManager`.

## Motivation
Currently, the games in the gallery show "Unknown" for most metadata fields because the `.lpl` playlist format only contains basic file paths. The "Premium" experience requires rich data. The application already has `RDBManager` capable of parsing `RARCHDB` files; we just need to wire it up.

## Proposed Changes

### `GameDataManager.kt`
- **System Loading**:
    - In `loadAllGames` (and `loadGamesByPlaylist`), identify unique `db_name`s referenced by the items.
    - Call `RDBManager.loadSystem(context, dbName)` for these systems to ensure the index is in memory.
- **Enrichment**:
    - Modify `createGameItem` (or add a separate enrichment step `enrichGameMetadata`) to call `RDBManager.getMetadata`.
    - Map the returned `Map<String, Any>` to `GameItem` fields:
        - `developer` -> `entry["developer"]`
        - `publisher` -> `entry["publisher"]`
        - `genre` -> `entry["genre"]`
        - `released` -> `entry["releasemonth"]` + `entry["releaseyear"]`
        - `description` -> `entry["description"]`
        - `players` -> `entry["users"]`

### `RDBManager.kt`
- **Optimization**: Ensure `loadSystem` is idempotent and efficient (it already uses `ConcurrentHashMap` and `newKeySet`, so it should be fine).
- **Safety**: Ensure `sanitizeName` handles edge cases to maximize "Fuzzy Match" success if CRC matching fails.

## Verification Plan
1.  **Manual Verification**:
    - Open the application.
    - Navigate to "All Games" or "Favorites".
    - Select a standard game (e.g., "Super Mario World").
    - Open "Game Details".
    - **Verify**: The "Developer", "Publisher", and "Genre" fields are populated (not empty or "Unknown").
    - **Verify**: The "Description" text is present.
2.  **Performance Check**:
    - Ensure scrolling the list doesn't stutter (metadata lookup should be fast or pre-calculated).
    - Monitor logcat for `RDBManager` loading times.
