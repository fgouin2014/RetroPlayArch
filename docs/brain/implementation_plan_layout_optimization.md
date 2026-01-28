# Implementation Plan: Action Center Layout Optimization

Reduce the vertical footprint of the Dashboard Action Center to improve the overall flow and visibility of the dashboard content.

## Proposed Changes

### Dashboard Component

#### [MODIFY] [DashboardScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardScreen.kt)
- **Reduce Height**: Change `QuickSearchCard` and `ShuffleCard` (definition to be moved here) height from `220.dp` to `120.dp`.
- **Refactor Layout**: Update both cards to use a more compact layout (e.g., smaller icons or horizontal arrangement) that fits the reduced height while maintaining the premium aesthetic.
- **Move Definition**: Move the `ShuffleCard` composable definition from `ContinuePlayingSection.kt` to `DashboardScreen.kt` to centralize Action Center code.

### Continue Playing Component

#### [DELETE] [ShuffleCard](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/ContinuePlayingSection.kt) (Composablé)
- Remove the unused `ShuffleCard` definition from `ContinuePlayingSection.kt`.

## Verification Plan

### Automated Tests
- Run `./gradlew assembleAarch64Debug` to verify no compilation errors after moving components.

### Manual Verification
1. Open the Dashboard.
2. Verify that the Action Center cards (Search & Surprise) are significantly shorter.
3. Verify that the "Genre Discovery" and "Continue Playing" sections are more visible on the first screen.
4. Verify that both cards still look premium and have consistent styling.
5. Verify clicking them still works as expected.
