# Implementation Plan - Dashboard Header Navigation

The user requested: "header click on RetroPlay title with chevron down -> jumps to System".

## Proposed Changes

### [Component] UI Layer

#### [MODIFY] [DashboardScreen.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/DashboardScreen.kt)
- **TopAppBar Title**:
    - Replaces static "🎮 RetroPlay" Text with a `Row`.
    - **Content**:
        - Text "RetroPlay".
        - Icon `ExpandMore` (Chevron Down).
    - **Interaction**:
        - `Modifier.clickable` on the Row.
        - **Action**: Scrolls the `LazyColumn` to the "Systems Grid Section" index (Index 2, typically).
- **Scrolling Logic**:
    - Pass a `LazyListState` to `DashboardScreen` (hoisted or internal).
    - Expose a `scrollToSystems` lambda or handle it internally via a `rememberCoroutineScope`.

## Verification Plan

### Manual Verification
1.  Open Dashboard.
2.  **Verify**: Title shows "RetroPlay [v]".
3.  **Action**: Click the title.
4.  **Verify**: Dashboard scrolls down automatically to the Systems list.
