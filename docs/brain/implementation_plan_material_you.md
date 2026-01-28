# Material You Dynamic Theming Implementation Plan

## Goal
Complete Roadmap Priority #1 by fully integrating the `ThemeManager` into `PhoenixGameDetailsActivity`.
Currently, `ThemeManager` logic exists and `androidx.palette` is in build.gradle, but the integration methods `loadDynamicTheme` and `applyColorsToViews` are missing from the Activity, causing incomplete implementation (and likely compilation errors if the calls weren't commented out or if I missed something, but `grep` confirmed they are missing).

## User Review Required
> [!NOTE]
> This is a planned completion of existing work found in the codebase. No architectural changes, just connecting the wires.

## Proposed Changes

### pkg/android/phoenix
#### [MODIFY] [PhoenixGameDetailsActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/PhoenixGameDetailsActivity.kt)
- Implement `loadDynamicTheme(imagePath: String)`
  - Calls `ThemeManager.extractPaletteFromArtwork`
  - Switches to Main thread to apply colors
- Implement `applyColorsToViews(scheme: DynamicColorScheme)`
  - Applies colors to:
    - Header background
    - Play button (background + icon)
    - Card borders (Quick Save, Core Selector)
    - Text elements (Title, Headers)
    - Footer buttons (Load, Codes)

## Verification Plan

### Automated Tests
- Run `./gradlew assembleAarch64Debug` to verify compilation.

### Manual Verification
1. Open the App.
2. Select a game **WITH** artwork (e.g., Sonic -> Blue theme).
   - Check Header Color.
   - Check Play Button Color.
3. Select a game **WITHOUT** artwork (e.g., Prototype -> Red/Default theme).
   - Verify default KITT Red theme is preserved.
