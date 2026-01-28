# Implementation Plan - Page Selector & Scrubber

The user wants to move beyond simple chevrons (`<`, `>`) and implement a "scroll" mechanism for the page indicator ("un scroll pour l'indicateur").

## Proposed Changes

### [Component] UI Layer

#### [NEW] [PageJumpDialog.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/PageJumpDialog.kt)
- **Concept**: A dedicated interaction dialog for rapid page scrolling.
- **UI Elements**:
    1.  **Page Scrubber (Slider)**: A horizontal slider allowing the user to "scroll" instantly from Page 1 to Page N.
    2.  **Visual Feedback**: As the user drags the slider, a large preview of the page number appears.
    3.  **Direct Input**: Alternative text field for keyboard entry.
- **Behavior**:
    - Clicking the "Page X / Y" capsule in the footer opens this dialog.
    - Dragging the slider updates the target page value immediately.
    - Confirming loads the target page.

#### [MODIFY] [PaginationFooter.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/PaginationFooter.kt)
- **Indicator**:
    - Add `Modifier.clickable` to the Page Capsule.
    - Add a "visual hint" (e.g., a small edit icon or touch ripple) to indicate it interacts.

## Verification Plan

### Manual Verification
1.  Open Library.
2.  Tap "Page 1 / 50".
3.  **Verify**: Dialog appears with a Slider (Scrubber).
4.  **Action**: Drag slider from left to right (Scroll).
5.  **Verify**: Number updates rapidly (e.g., 1 -> 25 -> 50).
6.  Release and Confirm.
7.  **Verify**: Library jumps to the selected page.
