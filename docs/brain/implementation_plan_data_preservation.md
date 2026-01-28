# Implementation Plan: Total Data Integrity & Migration

Ensure no metadata or configuration detail is lost during file-writing operations.

## Proposed Changes

### [PlaylistManager.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/PlaylistManager.kt) [MODIFY] (PARTIAL)
- **Status**: Updated models to include `last_played` and `runtime_*`.
- **Action**: Verify all serialization paths use the updated model.

### [UserPreferences.java](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix-common/src/com/retroplayarch/browser/preferences/util/UserPreferences.java) [MODIFY]
- **Refactor**: Replace the destructive `ConfigFile` object lifecycle with `ConfigFile.writeSurgically`.
- **Logic**: 
    1. Collect all necessary configuration updates into a `Map<String, String>`.
    2. Call `writeSurgically(path, updates)`.
- **Benefit**: Preserves all 2000+ lines of standard RetroArch comments while enforcing RetroPlayArch mandatory directories.

### [ConfigFile.java](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix-common/src/com/retroplayarch/browser/preferences/util/ConfigFile.java) [MODIFY]
- **Add**: `public static void writeSurgically(String path, Map<String, String> updates)`.
- **Implementation**: Non-destructive line-by-line streaming that only replaces matching keys.

### [ConfigFileHelper.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ConfigFileHelper.kt) [MODIFY]
- **Add**: `fun writeConfigSurgically(file: File, updates: Map<String, String>)` for Kotlin-side configuration management (e.g., Kiosk mode).

### [CheatDialog.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatDialog.kt) [AUDIT]
- Verify how custom cheats are saved. Ensure it doesn't overwrite the entire database by accident.

## Phase 19: UX Stabilization & Component Polish

Bridging technical safety with the user's specific UX refinements.

### 1. Alphabet Index Compression (LibraryScreen.kt)
- **Problem**: Index buttons (40dp) are too large and invasive.
- **Action**: Reduce size to **28dp** or **32dp** and decrease padding. Compare with legacy compact layout.

### 2. Cheat Manager Navigation (CheatViewModel.kt & CheatDialog.kt)
- **Refinement**: 
    - Keep automatic console detection.
    - **Selection Behavior**: Remove automatic game name selection that locks the UI into a single file. Show the variant list first if multiple variants exist.
    - **Back Navigation**: Allow the user to return to the "Available Files" selection even if a file was automatically loaded.

### 3. Dynamic Console Logos (LogoGenerator / GameDataManager.kt)
- **Feature**: If a console logo (.svg/.png) is missing, generate an image on the fly.
- **Algorithm**: Draw the console's short name (e.g., "NES", "GBA") on a stylized background (rounded/gradient) using Android's Canvas or a dedicated utility.

### 4. Total Data Integrity Verification
- **Test**: Verify `retroarch.cfg` comments are preserved after using the new "Settings Hub" (Gear icon).
- **Test**: Verify cheat files are merged correctly without stripping user-added codes.

## Verification Plan

### Manual Verification
1. **Config Integrity**: 
    - Add a manual comment `# My custom comment` to `retroarch.cfg`.
    - Change a setting in the app.
    - Verify the comment is still present in the file.
2. **Playlist Hub**: 
    - Verify runtime data remains after favorite toggle.
