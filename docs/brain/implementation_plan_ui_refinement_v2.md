# Implementation Plan: Library & Details Refinement (v2)

Address specific visual and functional refinements for the Library and Game Details screens.

## Proposed Changes

### [LibraryScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/LibraryScreen.kt) [MODIFY]
- **Image-Only Spinner**:
    - Update the `DropdownMenuItem` content to show *only* the `AsyncImage` (logo) if `logoFile` is resolved.
    - Remove the text label from the menu item unless the logo is missing.
    - Ensure the header also stays image-only as per the previous requirement (already partially implemented, but will ensure clean fallback logic).

### [GameDetailsScreen.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/GameDetailsScreen.kt) [MODIFY]
- **Core Installation Option**:
    - Update `CoreSelectorDialog` to include a persistent "Installer un cœur" (Install a Core) button at the top or bottom of the core list.
    - This button will navigate to the `OnlineUpdaterScreen` (via a new callback `onInstallCoreClick`).
- **MainActivity.kt Integration**:
    - Handle the `onInstallCoreClick` callback in `MainActivity` to navigate to the `online_updater` route.

## Verification Plan

### Manual Verification
1. **Library Spinner**:
    - Open the Library console switcher.
    - Verify that the dropdown entries show *only* the console logos.
    - Confirm that systems without a logo still show their name as text.
2. **Core Selector**:
    - Open a game's details and click the core selector.
    - Verify a new "Installer un cœur" option is visible even if cores are already listed.
    - Click it and confirm it navigates to the Online Updater screen.
