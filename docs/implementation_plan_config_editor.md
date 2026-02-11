# Implementation Plan - Frontend Config Editor

[Goal Description]
Integrate a user-friendly editor for RetroArch configuration files directly into the Phoenix frontend. This allows users to tweak Game, Core, and potentially Global settings without manually editing text files or launching RetroArch's native menu (which is restricted in Kiosk mode).

## User Review Required
> [!IMPORTANT]
> **Scope Confirmation**: The plan focuses on **Game Overrides** (`config/<Core>/<Game>.cfg`) as the primary target, as this is the most useful for per-game customization (aspect ratio, latency, etc.). Access to `retroarch.cfg` (Global) will be limited to avoid breaking the `retroarch-runtime.cfg` generation logic.

## Proposed Changes

### pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/config

#### [NEW] [ConfigEditorViewModel.kt](file:///pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/config/ConfigEditorViewModel.kt)
- **Purpose**: logic to load, parse, edit, and save `.cfg` files.
- **Features**:
    - `loadConfig(path: String)`: Parses lines into Key-Value pairs, handling comments and `\xHH` escaping.
    - `saveConfig(path: String, updates: Map<String, String>)`: Writes changes.
    - `search(query: String)`: Filters keys.

#### [NEW] [ConfigParser.kt](file:///pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/config/ConfigParser.kt)
- **Purpose**: Robust parser extracting clean keys/values and preserving comments if possible (though RA usually rewrites them).

### pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen

#### [NEW] [ConfigEditorScreen.kt](file:///pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/ConfigEditorScreen.kt)
- **UI**:
    - **Header**: File name being edited.
    - **Search Bar**: Quick filter.
    - **List**: Key - Value rows.
        - **Boolean**: Switch.
        - **Int/Float/String**: Text Edit Dialog.
    - **FAB**: Save changes.

#### [MODIFY] [GameDetailsScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt)
- **Entry Point**: Add "Éditeur de Configuration" to the "Paramètres" Dropdown menu.
- **Logic**: Launch `ConfigEditorScreen` targeting the specific Game Override path:
    - Path: `/storage/emulated/0/retroplayarch/config/<CoreID>/<GameName>.cfg`
    - Creates the file if it doesn't exist.

## Verification Plan

### Automated Tests
- **Unit Test**: Test `ConfigParser` with sample strings containing:
    - Comments (`# ...`)
    - Escaped chars (`\x7F`)
    - Quotes (`key = "value"`)
    - Booleans (`key = true`)

### Manual Verification
1. **Open Game Details** for a specific game (e.g., *Super Mario World*).
2. **Menu**: Select "Paramètres" -> "Éditeur de Configuration".
3. **Edit**: Search for `video_scale`, change it to `3.0`.
4. **Save**: Confirm toast message "Config Saved".
5. **Verify File**: Check `/storage/emulated/0/retroplayarch/config/Snes9x/Super Mario World.cfg` contains `video_scale = "3.0"`.
6. **Launch**: Run game and verify scaling change.
