# Implementation Plan (Step 1.2): Advanced Search Persistence

Ensure that the Search Results overlay stays visible even when the soft keyboard is dismissed.

## Proposed Changes

### [Component] Dashboard Screen

#### [MODIFY] [DashboardScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardScreen.kt)
- **Problem**: In Material 3 `SearchBar`, the "Active" state (the full-screen overlay) is often dismissed when the user clicks the "Back" button to close the keyboard.
- **Solution**: 
    1.  **Hiding Keyboard on "Search"**: Use `LocalFocusManager.current.clearFocus()` inside `onSearch`. This hides the keyboard but keeps the `SearchBar` in its `active = true` state.
    2.  **Back Handling**: Add a `BackHandler` specifically when `isSearchActive` is true. This can be used to distinguish between closing the search overlay and other actions, or simply to ensure a more stable experience.
    3.  **Removal of Auto-Clear**: Ensure that `onActiveChange` NEVER calls `viewModel.updateSearchQuery("")`. The query should only be cleared via the "X" button or the explicit "Back" arrow icon.

## Verification Plan

### Automated Tests
- `./gradlew assembleAarch64Debug`

### Manual Verification
1.  **Search & Done**:
    - Open Search, type "Zelda".
    - Click the "Search" button on the keyboard.
    - **Expected**: Keyboard closes, but the list of Zelda games remains visible in the full-screen overlay.
2.  **System Back**:
    - With search results visible and keyboard closed.
    - Press system Back.
    - **Expected**: Search overlay closes, and the search bar on the dashboard still shows "Zelda".
3.  **Explicit Dismissal**:
    - Click the custom "Back" arrow inside the SearchBar.
    - **Expected**: Search overlay closes AND the query is cleared.
