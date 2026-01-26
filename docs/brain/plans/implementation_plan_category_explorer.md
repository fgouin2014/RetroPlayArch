# Implementation Plan - Category Explorer (You-Theme)

Create a dedicated "Category Explorer" view in the Library that allows users to browse games through visual, metadata-driven categories separate from the standard genre dropdown.

## Proposed Changes

### [Component] Data Layer

#### [MODIFY] [LibraryViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryViewModel.kt)
- **Automatic Collections**: Define logic to group games into "Collections" based on:
    - **Genre** (Action, RPG, etc. as cards)
    - **Year Decades** (The 80s, The 90s)
    - **Player Count** (Multiplayeur, Solo)
- **State**: Add `showCategoryExplorer: Boolean` to `LibraryUiState`.

### [Component] UI Layer

#### [MODIFY] [LibraryScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt)
- **Search Shade Update**:
    - Add a "Explorer les Catégories" (Category Explorer) button.
- **Category Explorer View**:
    - A retractable full-width surface that overlays the top of the grid.
    - Uses **Horizontal LazyRows** of "Category Cards" (Square with icon + title).
    - Styling: Glassmorphism effects, tinted by console color.

## Verification Plan

### Manual Verification
1.  Open Library.
2.  Open Search Shade.
3.  Click **Explorer les Catégories**.
4.  **Verify**: A screen appears showing "GENRES", "ANNÉES", and "JOUEURS" as visual categories.
5.  Select "RPG".
6.  **Verify**: The game grid updates to show only RPGs from that console (or globally if both are on).
