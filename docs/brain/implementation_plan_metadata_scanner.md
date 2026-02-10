# Implementation Plan - Scan Report

## User Goal
Generate a log or table of games that failed metadata lookup ("Not Found") during a scan or Master Reset.

## Proposed Changes

### Logic
1.  **Track Misses**: Modify `resolveLplMetadata` in `GameDataManager.kt` to track when both `vgdbMeta` and `arcadeMeta` are null.
2.  **Aggregate**: Use a thread-safe collection (e.g., `ConcurrentLinkedQueue`) to store missing entries during the `enrichGames` / `loadGamesByPlaylist` process.
3.  **Report**: At the end of `syncDatabase`, write the collected misses to a file `scan_report.txt` in the app's external files directory.

### `GameDataManager.kt`
- Define `data class MissingGame(val path: String, val label: String, val system: String, val reason: String)`
- Add `var lastScanReport: List<MissingGame> = emptyList()`
- In `resolveLplMetadata`:
    - Collect misses into a thread-safe list.
- In `syncDatabase`:
    - Update `lastScanReport`.
    - Save to `scan_report.json` (internal storage).

### `DbExplorerViewModel.kt`
- Expose `missingGames` StateFlow.
- Load from `GameDataManager.lastScanReport` (or read JSON on init).

### `DbExplorerScreen.kt`
- Add `Missing` to `DbTable` enum.
- Add "Missing" tab to the UI.
- Implement `MissingGamesTable` composable:
    - Columns: System, Title (Label), File (Path).
    - Simple list view.

## Verification
- Run a scan (or partial sync).
- Verify `scan_report.txt` is created.
- Check content for expected missing games.
