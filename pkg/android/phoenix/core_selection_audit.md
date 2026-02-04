# Audit: Core Selection & System Detection

## Problem Description
The Core Selection logic in the "Game Details" screen is failing for many users, either showing an empty list of compatible cores or failing to save/load the correct core for a game.

## Root Cause Analysis

### 1. Strict Mapping Bottleneck
The current logic in `GameDetailsViewModel.kt` relies EXCLUSIVELY on a hardcoded mapping in `CoreMapping.kt`:
```kotlin
val suggestedByMapping = CoreMapping.getCoresForConsole(game.system).toSet()
val compatibleResult = allLocalCores.filter { suggestedByMapping.contains(it.id) }
```
- **Issue**: If the system name doesn't match the hardcoded keys EXACTLY (case-sensitive, spacing), it fails.
- **Issue**: New cores or variants (e.g., experimental ones) are invisible because they aren't in the 2024 mapping.

### 2. "Floating" System Names in Favorites/History
Games in the "Favorites" playlist often have `system = "content_favorites"` if the metadata enrichment fails or if the playlist was built manually.
- **Issue**: `CoreMapping` has no entry for "content_favorites", so the core list is always empty for these games.

### 3. Metadata Ignorance
`CoreDownloader` parses `.info` files which contain `supported_extensions` and `systemname`, but this rich data is ignored by the Details screen in favor of the static mapping.

---

## Proposed Solution: The "Hybrid" Selection Engine

### Phase 1: Robust System Normalization
Update `CoreMapping` to use a "Normalizer" that can equate "NES", "Nintendo - NES", and "Nintendo Entertainment System".

### Phase 2: Metadata-First Discovery
Modify `GameDetailsViewModel` to discover cores in two tiers:
1.  **Tier 1 (Recommended)**: Cores from the hardcoded `CoreMapping` (Curated experience).
2.  **Tier 2 (Compatible)**: Cores whose `.info` file metadata (`systemname`) matches the game's system, OR whose `supported_extensions` match the ROM file extension.

### Phase 3: UI Enhancement
The `CoreSelectorDialog` should group these tiers:
- ⭐ **Recommended (Curated)**
- 📁 **Compatible (Detected)**
- ⚠️ **All Installed (Advanced)**

### Phase 4: Better Persistence
Ensure `PlaylistManager` correctly updates the `DEFAULT_CORE` in the `.lpl` file and that "Favorites" always reference their "Parent" system for core lookup.

---

## Verification Plan
1.  **Test Case**: Open a Game Boy game in Favorites. Verify "Gambatte" is suggested.
2.  **Test Case**: Install an unmapped core (e.g., a new port). Verify it appears under "Compatible" based on its `.info` file.
3.  **Test Case**: Change core and verify it's saved to the LPL file and persists after app restart.
