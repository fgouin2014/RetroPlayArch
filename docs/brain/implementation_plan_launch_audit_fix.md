# Implementation Plan: Universal Launch Fix & Flavor Compatibility

The current launch failure is caused by a "Split Identity" issue when running the `.aarch64` flavor:
1.  **Authority Mismatch**: The launcher uses a hardcoded `BuildConfig.APPLICATION_ID` for its FileProvider authority, which doesn't match the suffixed package name at runtime.
2.  **Mapping Blind Spot**: The path sanitizer only handles `com.retroarch`, ignoring transitions from the base `com.retroplayarch` package to the suffixed one.
3.  **Forced Internal Paths**: `UserPreferences` forciing internal storage for cores might be blocking access to shared cores on the SDCARD.

## Proposed Changes

### Core Launch Logic

#### [MODIFY] [RetroArchLauncher.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/RetroArchLauncher.kt)
- **Dynamic Authority**: Change `AUTHORITY` to a private variable resolved at runtime via `context.packageName`.
- **Universal Sanitizer**: Update `sanitizeCorePath` and `sanitizeRomPath` to use a regex or multiple replacements to handle `com.retroarch`, `com.retroplayarch`, and any suffixed variant.
- **Deep Core Search**: If a core isn't found in the designated path, check:
    1.  The current app's internal `/cores/`.
    2.  The shared external `/retroplayarch/cores/`.
- **Reliable Intent Targeting**: Use `Intent(context, RetroActivityFuture.class)` instead of `setClassName` with hardcoded strings to ensure the activity is always found within the same APK.

### Configuration & Stability

#### [MODIFY] [UserPreferences.java](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix-common/src/com/retroplayarch/browser/preferences/util/UserPreferences.java)
- **Relax Directory Enforcement**: Remove the forced `libretro_directory` update to internal storage if it's already set to a valid external path.
- **Restore Automatic VFS**: Ensure important VFS flags are set correctly for FileProvider compatibility.

## Verification Plan

### Automated Tests
- Run `./gradlew clean installAarch64Debug`.
- Inspect logs for "Launching RetroArch via Intent: ..." and verify the `content://` URI uses the correct `.aarch64.fileprovider` authority.
- Verify "Remapped path" logs show successful redirection from old package names.

### Manual Verification
1.  **Dashboard Launch**: From the Home Dashboard, click a game card, then CLICK "PLAY" on the details screen.
2.  **Shuffle Launch**: Click the "Surprise Me" card. It should launch into the game immediately.
3.  **Search Launch**: Type "Mario" (or any existing game), click the result. It should open the details screen correctly.
