# Implementation Plan - Advanced Search Shade & Filtering

Overhaul the library search interface with a retractable Material You-themed "shade" that consolidates search, alphabetical indexing, and advanced filters (Genre, Year, etc.).

## Proposed Changes

### [Component] Data & Logic

#### [MODIFY] [LibraryViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryViewModel.kt)
- **Refactor `LibraryUiState.Success`**:
    - Add `selectedGenre: String = ""`
    - Add `selectedYear: String = ""`
    - Add `availableGenres: Set<String> = emptySet()`
    - Add `availableYears: Set<String> = emptySet()`
- **Update `loadPlaylist`**: Extract unique genres and years from metadata.
- **Update `updateDisplay`**: 
    - Incorporate genre and year filtering along with search and alphabet query.
    - Filtering precedence: Search > Alphabet > Genre/Year (or combined).
- **New functions**: `filterByGenre(genre: String)`, `filterByYear(year: String)`, `toggleSearch()`, `toggleAlphabet()`.
- **Note**: Alphabet and Search filters should be additive (Combined) to allow narrowing down a specific letter by a search term.

### [Component] UI Layer

#### [MODIFY] [LibraryScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt)
- **TopAppBar**: Remove the expanded search `TextField`. Always show the title (Console Switcher).
- **LibraryFilterShade**: 
    - A unified `Surface` container below `TopAppBar`.
    - **Modular Content**:
        - `AnimatedVisibility` for **Search Section**: `OutlinedTextField` + **Filter Buttons** (Genre/Year).
        - `AnimatedVisibility` for **Alphabet Section**: The existing `AlphabetBanner` logic.
    - **Independent Toggles**:
        - `Loupe` icon -> Toggles Search/Filter visibility.
        - `Info` icon -> Toggles Alphabet visibility.
    - **Visuals**: Modern "You-theme" styling with subtle elevation and rounded corners.

## Verification Plan

### Manual Verification
1.  Open the Library for a console.
2.  Click the **Loupe (Search)** icon.
3.  **Verify**: The shade slides down smoothly.
4.  **Search**: Type a name; games should filter.
5.  **Filter**: Select a Genre from the dropdown; list should update.
6.  **Alphabet**: Click a letter in the shade; list should update.
7.  **Close**: Click the loupe again; shade should retract and filters (optional) clear or persist depending on final UX choice.
