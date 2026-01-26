# Implementation Plan - UI Polish & Pagination Fix

The user requested:
1.  **Pagination**: Verify/Fix missing `>|` (Last Page) button.
2.  **Library Visuals**: During loading, the Header/System Selector displays a long fallback name (e.g. "Nintendo - SNES").
    -   **Request**: Replace this fallback with just the **Manufacturer** name (e.g. "Nintendo").

## Proposed Changes

### [Component] UI Layer

#### [MODIFY] [PaginationFooter.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/PaginationFooter.kt)
- **Investigation**: Ensure the `LastPage` button is present and not pushed out of view.
- **Action**: Check the `Row` validation. If `LastPage` is present in code but not visible, it might be a width issue.
- **Fix**: Ensure the `LazyRow` container width allows space for all 4 buttons + numbers on all screen densities. `230.dp` might be tight if margins are large.

#### [MODIFY] [LibraryScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt)
- **TopAppBar Title**:
    - Current Logic: `if (Success) { ... } else { Text(systemName) }`
    - New Logic:
        ```kotlin
        val fallbackTitle = systemName.split(" - ").firstOrNull() ?: systemName
        Text(fallbackTitle, fontWeight = FontWeight.Bold)
        ```
    - This ensures that while loading (or on error), the user sees "Nintendo" instead of "Nintendo - Super Nintendo Entertainment System".

## Verification Plan

### Manual Verification
1.  **Pagination**: Open a large playlist (e.g. SNES with many pages).
    -   Verify `|<`, `<`, `[Ribbon]`, `>`, `>|` are ALL visible.
2.  **Loading State**:
    -   Open a playlist (System).
    -   Observe the Header Text *before* the logo loads.
    -   Verify it says "Nintendo" (or "Sega") instead of the full long string.
