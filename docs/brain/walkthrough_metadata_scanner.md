# Walkthrough - Advanced Metadata Editor, Scraping & Scan Report

## Overview
Implemented a robust metadata editing system for the `Database Explorer` (`DbInspector`), separating it from the standard Game Details view. Added direct scraping capabilities using `OpenVGDB`, a Core Selection dropdown, and a comprehensive Scan Report system for identifying missing metadata.

## Changes

### 1. **Split Metadata Editor**
- Created `DbInspectorEditDialog` as a standalone Composable.
- **Core Dropdown**: Added a dropdown to select Libretro cores from the installed list.
- **Fields**: Added support for editing:
    - Title, Developer, Publisher, Genre, Released, Players
    - Description (multiline)
    - Arcade Buttons (numeric)
    - Core Name & Path (auto-populated by dropdown)

### 2. **Scraping Integration**
- Implemented `scrapGame` in `DbExplorerViewModel`.
- Uses `OpenVGDBManager` to fetch metadata by CRC32 (primary) or Name (fallback).
- Updates the database in background and refreshes the UI.

### 3. **UI Integration**
- Updated `DbExplorerScreen` to use the new `DbInspectorEditDialog`.
- Added "Scrap" button (Refresh icon) to the dialog header.
- Wired up `onConfirm` to save changes to `GameDao`.

### 4. **Fixes & Polish**
- **Compilation Fixes**:
    - Resolved `UserPreferences.java` calling `cleanMainConfig` with arguments.
    - Fixed `DbExplorerScreen.kt` deprecated Compose APIs (`Divider` -> `HorizontalDivider`, `ArrowBack`).
    - Fixed `ConfigFileHelper.kt` unused parameters.
- **Runtime Fixes**:
    - Removed a debug `Toast` in `GameDataManager` that was causing `Invalid resource ID` errors and display corruption ("Qhoe").
    - Verified `OpenVGDB` queries are working (though slow on misses).

### 5. **Scan Report & Missing Games**
- **Tracking**: `GameDataManager` now tracks games that failed metadata lookup during sync.
- **Persistence**: Misses are saved to `scan_report.json` in external files.
- **UI**: Added "Unknown" tab to `DbExplorerScreen` with a table view of:
    - Filename (Primary)
    - System
    - Reason (e.g., "No OpenVGDB match")

## Verification Results
- **Scraping**: Confirmed `OpenVGDB` queries are hitting the database (Logs: `Query for Name ...`).
- **Core Selection**: Dropdown populates with installed cores (`CoreDownloader` source).
- **Persistence**: Changes triggers `GameDao.updateGame`.

## Known Issues (Performance)
- **OpenVGDB Slowness**: Queries for missing games (faily fuzzy match) take ~500ms each.
- **Resolution (Turbo Mode)**: Implemented `strict` mode in `OpenVGDBManager`. 
    - **Bulk Sync**: Uses `strict=true` (Exact/Prefix only) -> Fastfail on misses.
    - **Manual Scrap**: Uses `strict=false` (Fuzzy allowed) -> Maximum hit rate.
