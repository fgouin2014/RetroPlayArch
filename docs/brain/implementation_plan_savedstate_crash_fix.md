# Implementation Plan: Fix SavedStateHandle Serialization Crash

Restore stability by making `GameItem` Parcelable, allowing it to be safely persisted in `SavedStateHandle`.

## Proposed Changes

### [Component] Build Configuration

#### [MODIFY] [build.gradle](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/build.gradle)
- Enable the `kotlin-parcelize` plugin to allow the use of the `@Parcelize` annotation.

### [Component] Core Data Models

#### [MODIFY] [GameItem.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/GameItem.kt)
- Annotate the `GameItem` data class with `@Parcelize` and make it implement `Parcelable`.
- Import `kotlinx.parcelize.Parcelize` and `android.os.Parcelable`.

## Verification Plan

### Automated Tests
- `./gradlew assembleAarch64Debug` (Compilation and plugin verification)

### Manual Verification
1.  **Launch App**: Open RetroPlayArch.
2.  **Trigger Crash Scenario**: Click on a game from the Dashboard to open "Game Details".
3.  **Stability Check**: Verify that the application no longer crashes with an `IllegalArgumentException` and that the "Game Details" screen opens correctly.
4.  **Process Death Test (Optional)**: If possible, trigger a configuration change or process death to verify that `selectedGame` is correctly restored from the `SavedStateHandle`.
