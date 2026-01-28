# Implementation Plan: Continue Playing Deduplication

Ensure each game appears only once in the "Continue Playing" carrousel on the dashboard, reflecting the most recent session.

## Proposed Changes

### [GameDataManager.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/GameDataManager.kt) [MODIFY]
- **Enrich & Deduplicate**:
    - Update `loadContinuePlaying` to apply deduplication.
    - Logic: `historyGames.distinctBy { it.path }.take(10)`.
    - This ensures that if a game was played with multiple cores, only the latest entry is kept.

## Verification Plan

### Manual Verification
1. Play a game with two different cores (e.g., Snes9x then Mesen-S).
2. Return to the dashboard.
3. Verify the game appears only **once** in the "Continue Playing" list.
