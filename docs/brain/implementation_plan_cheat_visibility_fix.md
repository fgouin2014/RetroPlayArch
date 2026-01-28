# Implementation Plan - Cheat Visibility Fix

The user reports that cheats have disappeared from the menu. This is likely due to naming mismatches for ROM files and missing UI layout constraints.

## Proposed Changes

### [Component] Native UI (Phoenix)

#### [MODIFY] [CheatDialog.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatDialog.kt)
- Add `Modifier.weight(1f)` to `ReferenceCheatTab` and `UserCheatTab` containers.
- Fix layout of `LazyColumn` for user cheats.

#### [MODIFY] [GameDetailsScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt)
- Change `gameName` parameter in `CheatDialog` call to `File(game.path).nameWithoutExtension`.

## Verification Plan

### Manual Verification
- Recompile with `./gradlew installAarch64Debug`.
- Open Cheat Dialog and check library results.
- Verify User tab content.
