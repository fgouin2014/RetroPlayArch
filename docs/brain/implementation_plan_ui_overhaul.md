# Implementation Plan: Library & Details UI Overhaul

Enhance the Library and Game Details screens with console selection, settings access, and improved layout.

## Proposed Changes

### [NEW] [SystemItem.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/common/SystemItem.kt)
- Move `SystemItem` data class from `DashboardViewModel.kt` to here for shared use.

### [DashboardViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardViewModel.kt) [MODIFY]
- Remove local `SystemItem` definition and import the shared one.

### [LibraryViewModel.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryViewModel.kt) [MODIFY]
- Add `availableSystems: List<SystemItem>` to `LibraryUiState.Success`.
- Update `loadPlaylist` to fetch all available systems once and store them in the state. This enables the console switcher.

### [LibraryScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt) [MODIFY]
- **Console Spinner**: Replace the static TopAppBar title with a clickable console selector.
    - **Visual Priority**: Display the current console's graphical logo (using `resolveConsoleLogo`).
    - **Fallback**: Show the console name text only if the logo is missing or fails to load.
    - **Switcher Menu**: Implement a `DropdownMenu` showing all available systems with their logos and names.
- **Settings Button**: Add an `IconButton` with `Icons.Default.Settings` in the `actions` block of `TopAppBar` to launch `PhoenixSettingsActivity`.

### [GameDetailsScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt) [MODIFY]
- **Reposition Core Selector**: Move the `Surface` component that currently displays and selects the core.
    - Remove it from the "Info Card" section (lines 189-209).
    - Insert it as a new `item` in the `LazyColumn` immediately after the boxart and description `item`.

## Verification Plan

### Manual Verification
1. **Library Console Switcher**:
    - Open the Library for any system.
    - Click the title/logo in the header.
    - Confirm the dropdown shows all systems with their logos.
    - Select a different system and verify the game list updates accordingly.
2. **Library Settings Button**:
    - Click the settings icon in the Library header.
    - Verify it opens the Phoenix Settings screen.
3. **Details Page Layout**:
    - Open a game's details.
    - Confirm the core selection badge (e.g., "Snes9x") is now positioned below the game image and description text.
    - Click it to ensure the core selector dialog still works.
