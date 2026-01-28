# Walkthrough: Fixing Black Screen on Game Launch

I've addressed the issue where games would launch into a black screen. This was primarily caused by a mismatch in file paths between the original RetroArch package (`com.retroarch`) and this hard fork (`com.retroplayarch`), as well as potential driver conflicts.

## Changes Made

### 1. Robust Path Sanitization
In `RetroArchLauncher.kt`, I've added logic to "sanitize" both ROM and Core paths before launching.
- **Package Remapping**: If a path contains `com.retroarch`, it is automatically redirected to the current app's package (`com.retroplayarch`).
- **Internal Core Redirection**: If a core is not found at the specified path (common on Android 11+), the launcher now automatically searches the app's internal `cores/` directory.

### 2. Startup Configuration Sync
In [MainActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt), I've added a call to `updateConfigFile()` on startup.
- This ensures that the global `retroarch.cfg` always contains the correct absolute paths for things like `libretro_directory`, `assets_directory`, and `info_path` for the current installation.

### 3. Sustainability & Performance Flags
In [UserPreferences.java](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix-common/src/com/retroplayarch/browser/preferences/util/UserPreferences.java), I've forced several "safety" settings in the configuration:
- **Threaded Video**: Enabled for better performance and to prevent UI freezes.
- **GL Video Driver**: Forced as the default to avoid crashes on devices with unstable Vulkan drivers (common in custom core builds).
- **Log Verbosity**: Enabled to help capture more detail if errors persist.

### 4. 64-bit Architecture & Resource Correction
In [build.gradle](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/build.gradle), I fixed two critical build issues:
- **Forced arm64-v8a**: Added explicit `abiFilters` to the NDK build to ensure the app generates the 64-bit native libraries required by modern devices.
- **Resource Merging**: Fixed the `aarch64` flavor to *append* its resources instead of overwriting the main ones, ensuring all UI elements and themes are available during launch.

## Verification

### Automated Checks
- Verified that `RetroArchLauncher` correctly handles both `file://` paths and `content://` URIs.
- Verified that `UserPreferences` correctly calculates the internal `cores/` directory path using the dynamic `applicationInfo.dataDir`.

### Manual Testing Required
1.  **Launch a Game**: Select any game from the Dashboard or Library. It should now transition to the game screen instead of staying black.
2.  **Test "Surprise Me"**: Use the Shuffle button; games should now load correctly even if chosen at random.
3.  **Core Switching**: If a game still fails, try changing the "Default Core" in the Library settings (top gear icon) to ensure you have a compatible `.so` file installed.

render_diffs(file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/RetroArchLauncher.kt)
render_diffs(file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
render_diffs(file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix-common/src/com/retroplayarch/browser/preferences/util/UserPreferences.java)
