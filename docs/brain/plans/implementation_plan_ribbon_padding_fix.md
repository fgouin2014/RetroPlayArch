# Implementation Plan - Remove Ribbon Content Padding

The user reported "crazy space" ("espace de fou") between the navigation buttons and the number list.
This is identified as the `contentPadding = PaddingValues(horizontal = 32.dp)` in `PaginationFooter.kt`.

## Proposed Changes

### [Component] UI Layer

#### [MODIFY] [PaginationFooter.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/components/PaginationFooter.kt)
- **Remove**: Excessive `contentPadding` (32dp) from `LazyRow`.
- **Set**: `contentPadding = PaddingValues(horizontal = 2.dp)` (Minimal gap).
- **Verify**: `width(230.dp)` ensures a consistent size, but now the numbers will fill it edge-to-edge.

## Verification Plan

### Manual Verification
1.  Open Library.
2.  **Verify**: Page 1 appears immediately next to the `<` button (only ~4dp margin).
3.  **Verify**: Last Page appears immediately next to `>` button.
