# RetroPlayArch: Comprehensive Development History & Feature Set

**Generated:** 2026-01-14
**Source:** Audit of Project Source Code & Agent Conversation Architecture "Brains"

This document consolidates the complete development history of **RetroPlayArch**. It combines the high-level architectural features with specific logic refinements and stability fixes implemented over recent sessions.

---

## 1. Core Architecture & "Phoenix" Engine
*Ref: The distinct module `pkg/android/phoenix`*

The project is a "Hard Fork" of RetroArch Android, replacing the default UI with a custom Activity-based architecture ("Phoenix").
-   **Activity Interception**: The app routes `Main` intent to `MainMenuActivity` (Custom) instead of the native `RetroActivity`, allowing for a completely native Android UI experience while keeping the generic LibRetro bridge intact.
-   **Kiosk Mode Support**: Implemented a restricted configuration generator (`ConfigFileHelper`) that creates a `retroarch-kiosk.cfg` on the fly. This locks users into the game/playlist experience, hiding settings/tabs when in-game, while retaining "Admin Mode" privileges in the main settings.

## 2. Advanced Core Management
-   **Tabbed Core Browser**: A Categorized view (Recommended, Emulators, Engines) replacing the flat list.
-   **Smart Core Downloader**: Automated fetching of cores from buildbot based on `CoreInfo.kt` definitions.
-   **Selectable Cores**:
    -   **Feature**: Users can manually select which Core to use for a specific game via a "Chip" selector in Game Details.
    -   **Logic**: Selection is persisted in `UserPreferences` and overrides default detection.

## 3. Game Library & Metadata Intelligence
-   **Native RDB Integration**: Direct parsing of `.rdb` files via `RMsgPack` for instant game recognition (CRC32/Name) without external scraping.
-   **Strict Favorites System**:
    -   **Constraint**: Favorites are rigorously enforced to live in `playlists/builtin/content_favorites.lpl`.
    -   **Sync**: "Split-brain" issues resolved by ignoring legacy favorites in root playlists.
    -   **UI**: Heart button header integration and dedicated Settings entry.
-   **Playlist Repair Utility**: A tool accessible via Settings to batch-fix broken ROM paths in `.lpl` files (e.g., after moving the `roms` folder).

## 4. Save State & Stability Systems
-   **Visual Save Manager**: UI to view, delete, and manage `.state` and `.srm` files.
-   **Save File Browser (New)**:
    -   **Evolution**: Replaced "Strict Core Matching" and "Fuzzy Matching" with a direct **Directory Browser**.
    -   **Logic**: Users navigate explicitely within the configured `savestate_directory` and `savefile_directory`.
    -   **Root Lock**: Navigation is restricted to the configured root to prevent browsing the entire file system.
    -   **Benefit**: Eliminates all issues related to core naming conventions (underscores vs spaces) by giving control back to the user.
-   **Stability / OOM Fixes**:
    -   **Problem**: "Process Killed" events on heavy consoles (PSX/N64) due to 2.5GB+ RAM usage.
    -   **Solution**: Disabled "Rewind" feature by default for these systems; optimized JNI thread safety to prevent native corruption; reduced disk polling frequency.

## 5. Overlay & Input Management
-   **Overlay Selector**: Integrated menu in Game List settings to switch touchscreen controls (`.cfg`) without entering RetroArch menus.
-   **Cheat Code System**:
    -   Parses standard `.cht` files.
    -   Allows toggling cheats *before* launch.
    -   **Path Logic**: Respects core-specific cheat paths for cleaner organization.

## 6. Visual Experience
-   **"Modern" Game Details**: A dashboard-style layout (`activity_game_details_modern.xml`) featuring distinct cards for Play, Save Management, Core Selection, and Metadata.
-   **Assets**: Automatic downloading of Boxarts and Title Screens matching LibRetro conventions.

---

## 7. Database-First Architecture (Audit V2)
-   **Centralized Game Hub**: Transitioned from direct `.lpl` file reading to a persistent **Room Database** (`GameDatabase.kt`).
-   **Rich Metadata Integration**:
    -   **Arcade Intelligence**: `ArcadeMappingManager` uses MAME XML data to map button counts and orientation.
    -   **Global Metadata**: `OpenVGDBManager` and `RDBManager` provide genre, developer, and release year.
-   **Performance**: Implemented paginated loading in `LibraryViewModel` for instant scrolling in massive collections (e.g., Arcade/MAME).
-   **Automated Overlays**: Direct link between arcade button count in DB and touchscreen overlay selection.

---

## Summary of Recent "Brain" Sessions
-   **Session `Audit V2`**: Integrated the Room database and Arcade Mapping logic.
-   **Session `641dc66e`**: Performed a full ROM duplicate audit (FBNeo vs MAME).
-   **Session `fdb81243`**: Modernized `OverlayManager` with coroutines and fixed selection persistence.
-   **Session `be44b93f`**: Implemented the PC/Android synchronization procedures for library parity.
-   **Session `9507f5b7`**: Audited the project state and planned the "Court Terme : UI & Exploitation" phase.
