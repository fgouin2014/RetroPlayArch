# Implementation Plan - Scrollable Number Ribbon

The user explicitly requested to "display the numbers and scroll the numbers" (e.g., `|< 1 2 [3] 4 ... >|`) instead of using a slider or a static text capsule.

## Proposed Changes

### [Component] UI Layer

#### [MODIFY] [PaginationFooter.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/PaginationFooter.kt)
- **Remove**:
    - The `Slider` (Seekbar).
    - The "Page X / Y" text capsule.
- **Layout**:
    - **Left**: `First Page` (`|<`) button only.
    - **Center**: **Horizontal Scrollable List (`LazyRow`)** of page numbers.
        - **Behavior**: Scrollable list showing a window of pages around the current page.
        - **Auto-Scroll**: Automatically centers the selected page.
        - **Item Style**:
            - Selected: Filled Circle/Box (Primary Color).
            - Unselected: Text only (OnSurface).
    - **Right**: `Last Page` (`>|`) button only.

## Verification Plan

### Manual Verification
1.  Open Library.
2.  **Verify**: Footer shows a row of numbers in the center.
3.  **Action**: Click "Next" (`>`).
4.  **Verify**: Current page number selection moves to the right.
5.  **Action**: Swipe the number list directly.
6.  **Verify**: The numbers scroll freely.
7.  **Action**: Click a specific number (e.g., "10").
8.  **Verify**: Library jumps to Page 10.
