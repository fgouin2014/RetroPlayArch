# Implementation Plan - Pagination UI Overhaul (You-Theme)

The user reports that the current pagination only shows a left chevron and wants a "beautiful You-Theme" plan. The goal is to implement a fully featured, centered pagination control.

## Proposed Changes

### [Component] UI Layer

#### [MODIFY] [LibraryScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt)
- **`PaginationFooter` Composable**:
    - **Layout**: Switch to a centered `Row` with 5 elements.
    - **Elements**: 
        1.  `[<<]` (First Page) - `Icons.Default.FirstPage`
        2.  `[<]` (Previous) - `Icons.Default.NavigateBefore`
        3.  `Text "Page X / Y"` (Centered, formatted)
        4.  `[>]` (Next) - `Icons.Default.NavigateNext`
        5.  `[>>]` (Last Page) - `Icons.Default.LastPage`
    - **Styling**:
        - Use `IconButton` with `FilledTonalIconButton` style or standard `IconButton` with Primary color tint.
        - Disable buttons when at start/end bounds.
        - Add nice spacing and typography.

## Verification Plan

### Automated
- **Compilation Check**: Run `:compileAarch64DebugKotlin` to ensure all Icons are resolved.

### Manual Verification
1.  Open Library.
2.  **Verify**: Footer shows "Page 1 / X".
3.  **Verify**: Left buttons are disabled.
4.  Click Next (`>`).
5.  **Verify**: Page changes to 2.
6.  Click Last (`>>`).
7.  **Verify**: Jumps to valid last page.
