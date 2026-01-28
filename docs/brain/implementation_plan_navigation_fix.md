# Implementation Plan: KISS Navigation Rules

Enforce a simple and predictable back navigation flow:
1.  **Library Screen** -> always returns to **Dashboard**.
2.  **Game Details** -> always returns to the **system's Library**.

## Proposed Changes

### [Component] Navigation Logic

#### [MODIFY] [MainActivity.kt](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/MainActivity.kt)
- **Rule 1 (Library -> Dashboard)**:
    - Update `onBackClick` in the `library` composable to use `navController.popBackStack("dashboard", inclusive = false)`. This ensures that regardless of the navigation depth within the library (e.g., system switching), "Back" always lands on the Dashboard.
    - Ensure system switching in `LibraryScreen` continues to use `popUpTo("dashboard")`.
- **Rule 2 (Details -> Library)**:
    - **Dashboard Clicks**: Maintain the "Priming" logic in `onGameClick`. When a game is clicked from the Dashboard, navigate to `library/{system}` FIRST, then immediately to `game_details`. 
    - This creates a backstack of `[Dashboard, Library, Details]`.
    - **Library Clicks**: Standard `navigate("game_details")` is sufficient as the `library` is already in the backstack.

### [Component] Manifest Configuration

#### [MODIFY] [AndroidManifest.xml](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/AndroidManifest.xml)
- Add `android:enableOnBackInvokedCallback="true"` to the `<application>` tag to support the predictable back gesture, improving the "native" feel of the navigation.

## Verification Plan

### Automated Tests
- `./gradlew assembleAarch64Debug`

### Manual Verification
1.  **Dashboard -> Details**:
    - Click a game on Dashboard.
    - Press Back.
    - **Expected**: Arrive at the **Library** for that game's system.
    - Press Back again.
    - **Expected**: Arrive at the **Dashboard**.
2.  **Library System Switch**:
    - Go to Library (NES) -> Switch to SNES.
    - Press Back.
    - **Expected**: Arrive at the **Dashboard** (Rule 1).
3.  **Library -> Details**:
    - Go to Library -> Click a game.
    - Press Back.
    - **Expected**: Arrive at the **Library**.
