# Implementation Plan: Comprehensive Cheat Search Fix (Proposal 1 Restored)

Fix the cheat search filtering by moving all logic to the ViewModel for guaranteed reactivity, allowing search by both description and code, and adding UI polish.

## Proposed Changes

### [CheatViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatViewModel.kt) [MODIFY]
- **Explicit State Enrichment**:
    - Update `CheatUiState` to store `filteredReference`, `filteredUser`, and `filteredVariants` as explicit `List` properties.
    - Remove computed `get()` properties to ensure Compose detects state updates reliably.
- **Unified Filtering Core**:
    - Create a `refreshFilteredLists()` helper that triggers on search query changes or data reloads.
    - Filtering criteria: `title.contains(query) OR code.contains(query)`.
    - Also filters `availableVariants` for the initial file selection screen.

### [CheatDialog.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatDialog.kt) [MODIFY]
- **Advanced Search Bar**:
    - Implement a `trailingIcon` (X button) in the `OutlinedTextField` to clear the search query instantly.
- **Full Integration**:
    - Use the explicit filtered lists from `uiState` everywhere.
    - Update `ReferenceCheatTab` to filter the variant list if no cheat file is loaded.

## Verification Plan

### Manual Verification
1. **Multi-Field Search**:
    - Search by name (e.g., "Life") -> Verify match.
    - Search by code fragment (e.g., "800F") -> Verify match.
2. **Variant Filtering**:
    - Before loading a cheat file, verify you can filter the list of `.cht` files.
3. **Reactivity & UX**:
    - Verify instant updates while typing.
    - Confirm the 'X' button clears the search and restores all items.
