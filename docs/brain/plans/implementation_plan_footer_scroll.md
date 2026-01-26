# Implementation Plan - Footer Scroll Selector

The user requested moving the "Scroll" functionality out of the dialog and directly into the footer ("selecteur scroll dans le footer"), while keeping the dialog simple ("juste un simple spinner").

## Proposed Changes

### [Component] UI Layer

#### [MODIFY] [PageJumpDialog.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/PageJumpDialog.kt)
- **Remove**: The `Slider` component and the large preview number.
- **Simplify**: Keep only the `OutlinedTextField` (Number Input) and standard buttons.
- **Style**: Make it a compact, clean input dialog.

#### [MODIFY] [PaginationFooter.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/PaginationFooter.kt)
- **Layout Update**: Change the root container from `Row` to `Column`.
- **Row 1**: The existing navigation buttons (`<<`, `<`, `Capsule`, `>`, `>>`).
- **Row 2**: A **Page Slider** (Seekbar).
    - **Visibility**: Always visible OR visible only when total pages > 5? (Assume always for consistent look).
    - **Interaction**: Dragging the slider rapidly changes the page.
    - **Feedback**: The "Page X / Y" capsule updates in real-time as the slider drags.

## Verification Plan

### Manual Verification
1.  Open Library.
2.  **Verify**: Footer now shows navigation buttons AND a Slider below them.
3.  **Action**: Drag the footer slider.
4.  **Verify**: Page number in the capsule updates rapidly.
5.  Release Slider.
6.  **Verify**: Library refreshes to the new page.
7.  Click the Capsule.
8.  **Verify**: Dialog opens WITHOUT a slider (Input only).
