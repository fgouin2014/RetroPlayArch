# Implementation Plan - Advanced UX & Contextual Cores

This plan outlines two major tracks of work: contextual automation for core management and a significant UI/UX overhaul for the Phoenix interface.

## Proposed Changes

### 🛡️ Contextual Core Management
Automatically filter the Core Manager when accessed from a specific game or console.

#### [MODIFY] [CoreManagerViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CoreManagerViewModel.kt)
- Add `initialSystemFilter: String?` to the UI State or as a private property.
- Update `filterList` logic: if `initialSystemFilter` is present, further filter cores by `core.systems.contains(filter)`.
- Add `setSystemFilter(system: String?)` method.

#### [MODIFY] [MainActivity.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
- Update NavHost route: `"cores?system={systemName}"`.
- Update `GameDetailsScreen` -> `OnlineUpdater` navigation to pass `systemName`.
- Inside `composable("cores")`, extract `systemName` and call `viewModel.setSystemFilter()`.

---

### 🎨 UI Overhaul & Advanced Interactions
Modernize the header, unify menus, and introduce FAB-based discovery.

#### [MODIFY] [LibraryScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt)
- **Header**: Shorten `OutlinedTextField` placeholder to "Rechercher...".
- **Unified Menu**: 
    - Move Core Selector to the top.
    - Filter Core Selector to show only cores compatible with the current console.
- **Retractable Actions**: 
    - Implement an `AnimatedVisibility` (horizontal expand/shrink) for the group of header buttons (Explore, Search, Settings).
    - Add a "Chevron" toggle to collapse/expand these actions.
- **FAB Discovery**:
    - Add a `FloatingActionButton` for toggling the **Search Shade**.
    - Add a `FloatingActionButton` (small) for toggling the **Alphabet Banner**.
    - Reposition filters to feel more "native Android" (bottom-anchored FABs).

#### [MODIFY] [GameDetailsScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt)
- **Top Bar**: 
    - Move Core Selector (currently a badge in the list) into the Unified Menus (gear icon).
    - Position Core Selector at the very top of the DropdownMenu.
- **Retractable Actions**: Implement the same Right-to-Left collapse logic as the Library.

## Verification Plan

### Automated Tests
- Build `Aarch64Debug` to ensure no regression in Compose layouts.

### Manual Verification
1.  **Contextual Cores**: Open "Game Boy" game details -> click "Install Core" -> Verify Core Manager only shows Game Boy cores.
2.  **Retractable UI**: Toggle the header chevron and verify smooth Right-to-Left withdrawal of buttons.
3.  **FAB Discovery**: Click the new FABs and ensure Search/Alphabet shades work correctly.
4.  **Header Polish**: Check if the search placeholder is shorter and easier to read.
