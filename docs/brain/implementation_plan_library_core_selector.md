# Implementation Plan - Library Core Selection

This plan implements a functional "Sélecteur de Cœurs" in the Game List (Library) gear menu, allowing users to define a default core for all games in the current console.

## User Review Required
> [!IMPORTANT]
> The "Sélecteur de Cœurs" in the Library gear menu will now open a dialog to **choose an installed core** for the current console, instead of navigating to the downloader. To download new cores, users should use the "Online Updater" in Settings.

## Proposed Changes

### 🧠 Logic & Data
Add core selection and persistence capabilities to `LibraryViewModel`.

#### [MODIFY] [LibraryViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch\browser\retroplay\ui\screen\LibraryViewModel.kt)
- **State Update**: Add `currentDefaultCorePath` and `compatibleCores` to `LibraryUiState.Success`.
- **Initialization**: 
    - In `loadPlaylist`, load the default core for the playlist using `PlaylistManager.getPlaylistDefaultCore`.
    - Load installed cores and filter them for the current system (similar to `GameDetailsViewModel` logic).
- **Core Update**: Implement `setDefaultCore(context, corePath)` which calls `PlaylistManager.setPlaylistDefaultCore` and updates the UI state.

### 🎨 UI & Navigation
Integrate the `CoreSelectorDialog` into the `LibraryScreen`.

#### [MODIFY] [LibraryScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt)
- **Local State**: Add `var showCoreDialog by remember { mutableStateOf(false) }`.
- **Gear Menu**: Change "Sélecteur de Cœurs" action to set `showCoreDialog = true`.
- **Dialog Integration**:
    - Add the `CoreSelectorDialog` component (using data from `uiState`).
    - On selection, call `viewModel.setDefaultCore(context, corePath)`.
- **Polishing**: Ensure the "Online Updater" option is easily accessible if no compatible cores are found.

## Verification Plan

### Automated Tests
- Build verification: `./gradlew installAarch64Debug`

### Manual Verification
1.  **Selection**: Open a system list (e.g., SNES) -> Click Gear -> Click "Sélecteur de Cœurs".
2.  **Persistence**: Select a different compatible core -> Close app -> Reopen -> Verify the default core remains selected.
3.  **LPL Integrity**: Check the `.lpl` file manually or via logs to ensure `default_core_path` is updated.
