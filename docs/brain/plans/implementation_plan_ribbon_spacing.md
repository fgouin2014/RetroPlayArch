# Implementation Plan - Refine Number Ribbon Spacing

The user noted excessive space between the First/Last buttons and the number list ("pourquoi tant d'espace").

## Proposed Changes

### [Component] UI Layer

#### [MODIFY] [PaginationFooter.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/PaginationFooter.kt)
- **Layout Adjustment**:
    - **Remove**: `Modifier.weight(1f)` from the center `Box`. This was forcing the numbers to center by filling all available space, pushing the buttons to the far edges.
    - **Change**: Use a `Layout` or `Row` configuration that wraps the content more tightly, or simply `Arrangement.Center` for the parent Row and fixed/intrinsic width for the list if needed.
    - **New Approach**:
        - Parent `Row` uses `Arrangement.Center` (centering the whole block).
        - Center `LazyRow`:
            - Define a `maxWidth` or `widthIn` to prevent it from stretching too far if not needed.
            - Or simply let `LazyRow` exist between buttons with minimal spacer.
- **Padding**: Reduce `contentPadding` in `LazyRow` if it contributes to the gap.
- **Goal**: The buttons `|<` and `>|` should sit close to the numbers: `|< [1] [2] [3] >|`.

## Verification Plan

### Manual Verification
1.  Open Library.
2.  **Verify**: The gap between `|<` and the number list is minimal (standard padding).
3.  **Verify**: The gap between the number list and `>|` is minimal.
4.  **Verify**: The whole controls group stays centered on screen.
