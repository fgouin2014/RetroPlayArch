# Implementation Plan: 64-bit Build Fix & Resource Alignment

The application currently fails to launch games (black screen) because the `aarch64` build flavor is missing 64-bit native libraries (`arm64-v8a`) and is incorrectly overwriting its resource directories.

## Proposed Changes

### Build Configuration

#### [MODIFY] [build.gradle](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/build.gradle)
- **Fix AArch64 Resource Merging**: Change `res.srcDirs = ['res64']` to `res.srcDirs += ['res64']` to prevent losing common layout and string resources.
- **Force 64-bit NDK Build**: Add `abiFilters 'arm64-v8a'` to the `externalNativeBuild.ndkBuild` block to ensure Gradle explicitly tells `ndk-build` to target 64-bit.
- **Clean Up SourceSets**: Ensure `java.srcDirs` also uses `+=` for consistency in the `aarch64` flavor.

## Verification Plan

### Automated Tests
- Run `./gradlew clean` to ensure a fresh state.
- Run `./gradlew installAarch64Debug` and verify that the `WARNING: [CXX5202]` regarding missing 64-bit libs is GONE.
- Inspect the generated APK (if possible) or check `build/intermediates/merged_native_libs/` to ensure `arm64-v8a` folder exists and contains `libretroarch-activity.so`.

### Manual Verification
1.  **Launch the App**: Confirm the UI (Dashboard) still loads with all resources (strings, logos).
2.  **Launch a Game**: Click "PLAY" or use "Surprise Me". The game should now transition correctly into the RetroArch native layer without a black screen.
