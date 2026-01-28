# Implementation Plan: Phase 43 - Advanced Cheat Management

This plan aims to upgrade the current primitive cheat management system into a robust, "RetroArch-like" manager using Jetpack Compose.

## Proposed Changes

### 1. Data Layer: `CheatManager.kt`
- **Expand `Cheat` Data Class**: Add `address`, `value`, and `memorySearchSize` fields.
- **Update Parser/Serializer**: Support reading and writing these additional fields in `.cht` files.
- **Add Value Formatting**: Ensure addresses and values are handled correctly (Hex vs Dec).

### 2. ViewModel Layer: `CheatViewModel.kt`
- **Multi-Selection State**:
  - `val selectedCheatIndexes: Set<Int>`
  - `fun toggleSelect(index: Int)`
  - `fun selectAll(type: CheatType)`
  - `fun deselectAll()`
- **Batch Actions**:
  - `fun batchEnable(enabled: Boolean)`
  - `fun batchDelete()`
- **Edit Logic**:
  - `fun editCheat(index: Int, updatedDescription: String, updatedCode: String, updatedValue: String?, updatedAddress: String?)`

### 3. UI Layer: `CheatManagerScreen.kt` (NEW)
- **Transition from Dialog to Screen**: Create a full-screen implementation for a better "Manager" experience.
- **Multi-Selection UI**:
  - Checkboxes next to each cheat.
  - Contextual action bar (TopBar) appearing when cheats are selected.
- **Expanded Cheat Row**: Show more info (Address/Value) if present.
- **Advanced Edit Dialog**: A richer version of `AddCheatDialog` that supports editing all fields.

## Verification Plan

### Automated Tests
- No existing unit tests for Cheats found. I will create `CheatManagerTest.kt` to verify:
  - Correct parsing of complex `.cht` files (with address/value).
  - Correct serialization (saving) of these files.

### Manual Verification
1. **Load Variants**: Open the new Cheat Manager and ensure the file browser (variants) still works.
2. **Cheat Editing**: Edit an existing cheat's description and code, verify it saves and persists.
3. **Multi-Selection**: Select 3 cheats and toggle them "ON" at once. Verify the final `.cht` file reflects this.
4. **Value Management**: Add a cheat with an address and value (e.g., CodeBreaker format or simple Value). Verify it's saved correctly in the `.cht` file according to RetroArch standards.
