# RetroPlayArch Feature Audit (Complete)

After a deep analysis of the legacy codebase and the current Compose implementation, I have identified several critical gaps and incomplete features.

## 🔴 Missing / Incomplete High-Priority Features

### 1. Incomplete "You-Theme" (Dynamic Theming)
- **Static Root Theme**: `RetroPlayTheme` is hardcoded to KITT (Red) and ignores user presets (KARR/Matrix/GLaDOS).
- **Broken Material You**: Palettes are extracted by `ThemeManager` but never applied to the root `MaterialTheme`, resulting in inconsistent UI components.
- **System Bars**: Status and Navigation bars do not adapt to game-specific palettes or theme presets.

### 2. Cheat Manager (`showCheatsDialog`)
- **Missing UI**: No way to manage local, global, or user cheats in Compose.
- **Operations**: Activation, addition, and `.cht` file importing.

### 3. Advanced Save/State Browser (`showBrowserDialog`)
- **Missing Management**: No UI for renaming, deleting, or backing up specific saves/states beyond the "Recent" list.

### 4. Per-Game Core Selector (`showCoreSelectorDialog`)
- **Manual Control**: Users cannot yet swap cores for a specific game if multiple compatible ones are installed.

### 5. Quick Load Dropdown (`setupQuickSaveDropdown`)
- **UX Gap**: Missing the expandable slot list with screenshots found in the legacy detail page.

### 6. Per-Game Thumbnail Downloader
- **Manual Trigger**: No "Download Images" button on the Game Details page.

### 7. Global Overlay Selector (`showOverlaySelector`)
- **Theming**: Legacy feature to pick RetroArch borders/overlays from the console view is missing.

### 8. Playlist-Level Core Selector (`showCoreSelectorForPlaylist`)
- **Legacy Config**: Setting a default core for an entire console/system is not yet integrated.

## 🟡 Missing Data Integration

### 1. Gamelist XML Support (`GamelistParser.kt`)
- Support for parsing EmulationStation-style `gamelist.xml` for rich metadata (descriptions, ratings).

## 🟢 Corrective Implementation Plan
I have added a new Phase 8 to the roadmap to address all these gaps systematically.
- **Next Step**: Modernize `RetroPlayTheme` to support dynamic palettes.
- **Next Step**: Implement the Cheat and Save Browser dialogs.
- **Next Step**: Restore missing configuration selectors (Overlay/Core).
