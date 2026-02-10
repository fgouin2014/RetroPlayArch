# Task: Resumed from Session 9507f5b7

## Phase 6.6 - Deep Debugging & Regression Fixes
- [x] Analyze why Arcade games disappeared after the deep wipe
- [x] Refactor `identifySystemFromPath` (Nomenclature priority)
- [x] Fix the `404` error in `CoreDownloader` (Info files)
- [x] Add detailed `last_scan.txt` logging system
- [x] Implement DB orphan cleanup (prevent system mixing)
- [x] Support flat ROM structure with nomenclature hints
- [x] Exclude History/Favorites from "Library" total count
- [x] Auto-trigger ROM scan during Master Reset

## Phase 7 - OpenVGDB & Sync Performance (Turbo Mode)
- [x] Analyze slow query bottlenecks (~500ms per lookup)
- [x] Update `OpenVGDBManager` with `COLLATE NOCASE` and `Mutex`
- [x] Implement Arcade bypass in `GameDataManager` (Arcade uses ArcadeMapping instead)
- [x] Deploy and verify instant library synchronization

## Phase 8 - Metadata & Media Audit
- [x] Investigate missing thumbnails (Libretro server 404s)
- [x] Optimize thumbnail URL generation for better matching
- [x] Fix NES duplication and empty labels
- [x] Verify final UI polish

## Phase 9 - Global Region Disambiguation
- [x] Implement cross-column indexing (`romFileName`) in `OpenVGDB`
- [x] Expand metadata lookup to check both `Name` and `romFileName`
- [x] Optimize "Region Scoring" with proximity checks
- [x] Verify fix for specific mismatch (Hillsfar USA)

## Phase 10 - UI Stability & Threading Polish
- [x] Implement `StringCache` in `GameDataManager` (avoid global `intern` hits)
- [x] Add `onProgress` callback to `GameDataManager.syncDatabase`
- [x] Limit UI state update frequency in `SettingsViewModel` (Throttling)
- [x] Optimize `mapEntityToItem` parallelization (Batch processing)
- [x] Verify fluid UI during a 6600+ game Master Reset

## Phase 11 - Thumbnail Sync Polish
- [x] Fix folder mismatch in skip logic (Strict Path Parity)
- [x] Implement network-aware UI feedback (Verification BEFORE message)
- [x] Implement memory-based O(1) skip cache (Extreme speed)
- [x] Implement UI throttling for mass-skipping resilience
- [x] Implement persistent logging (`last_thumbnail_sync.txt`) with strict compliance
- [x] Remove multi-alias bloat (Strict Libretro naming only)
- [x] Optimize arcade filename vs labels priority in checks
- [x] Strict Playlist Filtering (Exclude History/Favorites/Builtin)
- [x] Implement Hard-Check Redundancy (Fix "Telechargement" false positive)
- [x] Implement Offline Fast-Fail (Prevent "Blocking" when no network)
- [x] Fix Crash: Add ACCESS_NETWORK_STATE permission (Phase 11.12)
- [x] Remove "Overwrite" Checkbox (Enforce Skip Default) (Phase 11.13)

## Phase 12 - UI Customization (Hero Headers & Settings)
- [x] Create `CategoryHeroBanner` for Consoles/Arcades tabs
- [x] Implement asset loading for `console.png` and `arcade.png`
- [x] Add Settings (Gear) icon to Consoles/Arcades headers for global access

## Phase 13 - UI Refinement (Layout & System Cards)
- [x] Update `SystemsGrid` to support headers/title toggles
- [x] Consoles: Disable section headers completely
- [x] Arcades: Disable section titles (Show Logos MAME/FBNeo only)
- [x] Arcades: Scale MAME/FBNeo logos to FillBounds (Fit Width & Height)
- [x] Arcades: Use "Final Burn Neo.png" for FBNeo header

## Phase 14 - Arcade Header Customization
- [x] Update `SystemsGrid` to support Long-Click on headers
- [x] Update `SystemProvider` to load custom logos for "MAME Arcade" and "FBNeo Arcade"

## Phase 15 - Console Selection Dropdown Audit
- [x] Identify the specific "Console Selection" dropdown component (`LibraryScreen.kt`)
- [x] Audit data source (was `extractSystems`, now `SystemProvider`)
- [x] Refactor `LibraryViewModel` to support Arcade Headers as Playlists
- [x] Verify UI consistency and content correctness

## Phase 16 - Duplicate & Title Audit
- [x] Audit Database and previous "Brain" sessions for conflict check
- [x] Port & Expand region removal (incl. multi-regions like `(USA, Japan)`)
- [x] Implement UI-level deduplication in `GameDataManager.allGamesFlow`
- [x] Enhance `createGameItem` to enforce clean titles
- [x] Verify that Dashboard (History/Favorites) remains unaffected

## Phase 17 - Core Selection Audit
- [x] Audit `CoreDownloader` download path
- [x] Audit `GameDetailsScreen` / `GameDataManager` core listing logic
- [x] Fix path mismatch or listing filtering (Added "Show All" fallback)
- [x] Verify Core Selection availability (Separated Consoles/Arcades)

## Phase 18 - Core Launch Audit
- [x] Audit `RetroArchLauncher` intent logic
- [x] Audit `CoreDownloader` extraction path vs Launcher expectation
- [x] Verify Native Library loading (split APKs / ABIs)
- [x] Fix Core Launch failure (ABI Mismatch Fixed)

## Phase 19 - Core Visibility & Management Fixes
- [x] Harden `getInstalledCoreIds` suffix stripping (Fix `mame2010` ID)
- [x] Update `deleteCore` to handle multiple filename variants
- [x] Clean Display Names (Strip `(Git)`, `(SVN)`)

## Phase 20 - Core Manager Visibility Audit
- [x] Audit `CoreManagerScreen` / `CoreManagerViewModel` data source
- [x] Verify `getAdvancedCores` merges installed-but-offline cores
- [x] Fix visibility for legacy/renamed cores in Manager (Legacy Filter OFF by default)

## Phase 21 - MAME 2010 Crash Fix
- [x] Analyze crash log (SIGSEGV in `system()`)
- [x] Identify unsafe `system()` call in `platform_unix.c`
- [x] Remove legacy startup script execution (`/sdcard/switch`)
- [x] Verify fix with build

## Phase 23 - Database Inspector & Editing
- [x] **Fix Core Persistence**: Update `GameDetailsViewModel` to save core changes to DB
- [x] **Fix Metadata Editor**: Add `arcadeButtons` field to `MetadataEditDialog`
- [x] Create `DatabaseInspectorActivity` hosting `DbExplorerScreen`
- [x] Register Activity in `AndroidManifest.xml` (singleInstance)
- [x] Update `MainActivity` to launch Inspector Activity
- [x] Fix compilation warnings
    - [x] `ConfigFileHelper.kt` unused params
    - [x] `DbExplorerScreen.kt` deprecated symbols
    - [x] `UserPreferences.java` broken call
- [x] Optimize OpenVGDB Performance // turbo
    - [x] Analyze query bottleneck
    - [x] Implement "Turbo Mode" (Skip fuzzy match on bulk/miss)
- [x] Enable "Edit" in `DbExplorerScreen` (reuse Metadata Dialog)
- [x] **Verify Build**: Ensure project compiles with new changes
- [x] **Fix Multitasking**: Set separate `taskAffinity` for Inspector
- [x] **Verify Build**: Ensure project compiles with new changes

## Phase 24 - Native Multitasking (Gameplay vs Dashboard)
- [x] **Separate Gameplay Task**: Assign `taskAffinity="com.retroplayarch.gameplay"` to `RetroActivityFuture`
- [x] **Verify Navigation**: Ensure Alt-Tab works between Game and Dashboard

## Phase 25 - Advanced Metadata Editor & Scraping
- [x] **Fix Description**: Stop using Path as fallback description
- [x] **Split Editors**: Create `DbInspectorEditDialog` with Core Dropdown
- [x] **Implement Scraper**: Add `scrapGame` using `OpenVGDB`
- [x] **Update UI**: Integrate new dialogs and buttons

## Phase 26 - Scan Report & Missing Games UI
- [x] **GameDataManager**: Track missing games and persist to JSON
- [x] **DbExplorerViewModel**: Expose missing games list
- [x] **DbExplorerScreen**: Add "Missing" tab and table view
- [x] **Verify**: Run scan and check UI
