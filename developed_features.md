# RetroPlayArch: Developed Features & Functionality

**Last Updated:** 2026-01-14

This document outlines the functional capabilities developed specifically for **RetroPlayArch**. Unlike the standard RetroArch Android port, these features provide a more modernized, accessible, and integrated user experience.

---

## 1. Modern Core Management System
A completely custom module to manage LibRetro cores (emulators), independent of the standard RetroArch "Online Updater".

*   **Feature**: **Tabbed Core Browser**
    *   **Description**: Organized view separating "Recommended", "Emulators", "Engines", and "Utilities".
    *   **UI**: `CoreManagerActivity.kt`, `fragment_core_list.xml`
    *   **Logic**: Filters cores based on metadata and category rather than a flat list.
*   **Feature**: **Smart Core Downloader**
    *   **Description**: Automated fetching of cores compatible with the device architecture.
    *   **Logic**: `CoreDownloader.kt` uses a hardcoded but extensible list of generic "Core Definitions" (`CoreInfo.kt`) to fetch from buildbot.
*   **Feature**: **Sideloading Support**
    *   **Description**: Ability to manually import cores from storage.
    *   **UI**: `CoreSideloadActivity.java`

## 2. Enhanced Game Library & Metadata
A rich, database-driven approach to managing game collections, tailored for performance and visual appeal.

*   **Feature**: **Native RDB Integration**
    *   **Description**: Direct reading of RetroArch's binary database files (`.rdb`) using `RMsgPack`. This allows instant recognition of games (via CRC32 or name) without needing external scrapers.
    *   **Code**: `RDBManager.kt`, `RMsgPack.kt`
*   **Feature**: **Modern Playlist Management**
    *   **Description**: Handlers for `.lpl` playlists that support "Favorites", history, and custom collections.
    *   **Code**: `PlaylistManager.kt`, `PlaylistScanner.kt`
*   **Feature**: **Asset & Thumbnail Fetching**
    *   **Description**: Automatic downloading of Boxarts, Screenshots, and Title Screens matching the LibRetro database conventions.
    *   **Code**: `ThumbnailDownloader.kt`, `AssetsDownloader.kt`

## 3. "Phoenix" User Experience
A modern UI layer ("Phoenix") built on top of the native RetroArch engine, replacing the diverse/complex XMB/Ozone menus for day-to-day gaming.

*   **Feature**: **Rich Game Details Screen**
    *   **Description**: A modern "Dashboard" for each game.
        *   **Capabilities**: Launch game, Manage Save States (Visual), toggle Cheats, view Meta info.
    *   **UI**: `PhoenixGameDetailsActivity.kt`, `activity_game_details_modern.xml`
*   **Feature**: **Visual Save Manager**
    *   **Description**: Interface to view execute file operations on `.state` files (Save States) and `.srm` (Save RAM).
    *   **Code**: `SaveManager.kt`, `SaveHelper.kt`
*   **Feature**: **Cheat Code System**
    *   **Description**: Integrated cheat parsers (`.cht` files) allowing users to toggle cheats directly from the game details before launching.
    *   **Code**: `CheatManager.kt`, `dialog_cheats.xml`

## 4. Architecture & Integration
How RetroPlay hooks into the underlying RetroArch engine.

*   **Feature**: **Activity Interception**
    *   **Description**: The app routes through `MainMenuActivity` and `RetroArchApplication` (customized) to provide the "Phoenix" interface while keeping the core `RetroActivity` compliant with native C++ bridges.
*   **Feature**: **Custom Preferences**
    *   **Description**: A simpler settings layer focusing on what matters to mobile users (Latency, Overlay opacity, Storage paths).
    *   **Code**: `UserPreferences.java`, `PhoenixSettingsActivity.kt`
