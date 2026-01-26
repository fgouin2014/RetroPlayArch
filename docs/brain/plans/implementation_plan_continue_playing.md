# Implementation Plan - Continue Playing UI Refinement

The user requested to display "runtime_at" (interpreted as Last Played Timestamp or Runtime Duration) instead of the Game Title in the "Continue Playing" section.
This allows the user to see *when* they last played the game, which is more relevant for a "Recent" list.

## Proposed Changes

### [Component] UI Layer

#### [MODIFY] [GameCard.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/GameCard.kt)
-   **Update Signature**: Add `subtitle: String? = null` (or `titleOverride`).
-   **Logic**: If `subtitle` is provided, display it in place of (or in addition to?) the title.
    -   *Interpretation*: The user said "INSTEAD OF the title". So I will add `titleOverride: String? = null`.
    -   If `titleOverride` is not null, `text = titleOverride`.

#### [MODIFY] [ContinuePlayingSection.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/ContinuePlayingSection.kt)
-   **Logic**:
    -   Iterate over games.
    -   Calculate a display string from `game.lastPlayed` (e.g., "2023-10-27 15:30").
    -   Pass this string to `GameCard(..., titleOverride = displayString)`.

## Verification Plan

### Manual Verification
1.  **Launch App**: Open Dashboard.
2.  **Check Continue Playing**:
    -   Verify the items in the top row show a timestamp (e.g. "2024-01-26 14:00") instead of the Game Title.
    -   Verify clicking still works.
