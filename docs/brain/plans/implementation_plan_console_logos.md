# Implementation Plan: Console Logos in Dashboard

Replace console name text with graphical logos in the Phoenix Dashboard's console list, using assets from `retroplayarch/Colorlogos`.

## Proposed Changes

### [build.gradle](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/build.gradle) [MODIFY]
- Add `io.coil-kt:coil-svg:2.6.0` to support SVG assets.

### [Theme.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/theme/Theme.kt) [MODIFY]
- Configure a custom `ImageLoader` with `SvgDecoder`.
- Provide this `ImageLoader` to the Compose hierarchy using `CompositionLocalProvider`.

### [DashboardViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardViewModel.kt) [MODIFY]
- Define `SystemItem` data class: `data class SystemItem(val name: String, val logoHint: String?)`.
- Update `DashboardUiState` to hold `List<SystemItem>`.
- In `loadDashboardData`, extract the logo hint from the parent directory of the first game in each system group.

### [GameDataManager.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/GameDataManager.kt) [MODIFY]
- Add `resolveConsoleLogo(context: Context, logoHint: String?, systemName: String): File?`.
- Logic:
    1. If `logoHint` exists, check for `[STORAGE]/retroplayarch/Colorlogos/[logoHint].svg` then `.png`.
    2. Fallback: check for sanitized `systemName` (lowercase, no spaces) `.svg` then `.png`.

### [SystemsGrid.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/SystemsGrid.kt) [MODIFY]
- Update `SystemsGrid` and `SystemCard` to accept `SystemItem`.
- Use `AsyncImage` with the resolved logo path.
- Implement `contentDescription` for accessibility.
- Ensure the fallback `Text` only shows if the logo fails to load or is missing.

## Verification Plan

### Automated Tests
- N/A (UI and File System dependent)

### Manual Verification
1. Verify the app builds without dependency conflicts.
2. Place a sample SVG logo (e.g., `Sony - PlayStation.svg`) in `/sdcard/retroplayarch/Colorlogos/`.
3. Place a sample PNG logo (e.g., `Nintendo - Game Boy.png`) in `/sdcard/retroplayarch/Colorlogos/`.
4. Open the Dashboard and confirm:
   - PlayStation shows the SVG logo.
   - Game Boy shows the PNG logo.
   - Other systems still show their text names correctly.
