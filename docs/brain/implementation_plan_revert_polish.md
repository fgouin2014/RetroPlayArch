# Implementation Plan: UI Polish Revert & Recovery

Restore the codebase to the last known stable state by discarding the `PremiumGameCard` implementation and associated UI changes.

## Proposed Changes

### [Component] Version Control - Restoration

#### [ACTION] Git Hard Reset
- Reset the current branch to commit `b363252c90` ("UI: Fixed navigation backstack loop and optimized GameDetails initialization").
- This will discard:
  - `PremiumGameCard.kt` (New file)
  - Changes to `LibraryScreen.kt` (Card integration and local card removal)
  - Changes to `ContinuePlayingSection.kt`, `FavoritesSection.kt`, `RecentlyAddedSection.kt` (Card integration)
  - The refined label fixes.

### [Component] Code Stability - Build Fixes

#### [MODIFY] [GameDetailsViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsViewModel.kt)
- Add missing `kotlinx.coroutines.withContext` import.
- This fixes the compilation error introduced in commit `b363252c90` where off-thread initialization was implemented but the import was missed.

### [Component] Task Management - Synchronization

#### [MODIFY] [task.md](file:///C:/Users/Quentin/.gemini/antigravity/brain/a0e8d2ca-5218-46c6-92b4-561c0b783044/task.md)
- Reset the status of "Material You Dynamic Theming" and "Compact & Modern Premium Game Cards" to incomplete.
- Remove the "Refine Premium Game Card Labels" task since the base component will be gone.

## Verification Plan

### Manual Verification
1.  **Git Check**: Verify `git log` shows the current HEAD is at `b363252c90`.
2.  **File Check**: Confirm `PremiumGameCard.kt` no longer exists and `LibraryScreen.kt` has the original `LibraryGameCard` restored.
3.  **Build Check**: Run `./gradlew assembleAarch64Debug` to ensure the restored state is buildable.
