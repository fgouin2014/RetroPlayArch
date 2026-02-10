# Task: Debugging Runtime Launch Failure

## Status
- [x] Fix redundant navigation and state clearing race condition in `DashboardScreen` <!-- id: 0 -->
- [x] Fix `selectedGame` state handling in `MainActivity` (prevent null value on transition) <!-- id: 1 -->
- [x] Audit and fix potential hangs/crashes in `GameDetailsViewModel` initialization <!-- id: 2 -->
- [x] Add explicit `Log.e` diagnostics for activity navigation and intent parameters <!-- id: 3 -->
- [x] Implement Library backstack context for Dashboard game clicks (Fix Surprise Me back behavior) <!-- id: 7 -->
- [x] Fix Black Screen on Exit (Implement State Persistence & Recovery) <!-- id: 5 -->
- [x] Optimize Dashboard Startup Performance (Async Enrichment)
- [x] Implement Library Filter Persistence (SavedStateHandle)
- [x] Verify 60FPS UI during enrichment
- [x] Verify State Recovery across Process Death
- [x] Fix Navigation Backstack Loop (State Clearing)
- [x] Fix `SavedStateHandle` Serialization Crash (Make `GameItem` Parcelable)
- [x] Fix Dashboard Search Crash & UX (Persistence) <!-- id: 13 -->
- [x] Implement Unified Global Search Navigation (Dashboard -> Library)
- [x] Implement Grouped Action Center (Quick Search, Surprise Me, Genres)
- [x] Refine Action Card Symmetry & Visual Polish
- [x] Optimize Action Center Height & Vertical Flow
- [x] Fix Dashboard Playtime Badge & Advanced Aggregations
    - [x] Research available metrics in `.lpl` and RetroArch core <!-- id: 14 -->
    - [x] Fix "Surprise Me" Navigation Bug (viewModel return + UI call) <!-- id: 20 -->
    - [x] Add `play_count` to `LplItem` and `GameItem` <!-- id: 15 -->
    - [x] Implement granular playtime calculation in `DashboardViewModel` <!-- id: 16 -->
    - [x] Calculate "Total Sessions" aggregation <!-- id: 17 -->
    - [x] Calculate "Most Played Console/Genre" aggregations <!-- id: 18 -->
    - [x] Update `StatsBanner` UI in `DashboardScreen.kt` <!-- id: 19 -->
- [x] Phase 46: Universal Dynamic Theming (Library Logos + Game Artwork) <!-- id: 8 -->
- [ ] Phase 47: Compact & Modern Premium Game Cards (Vertical Layout) <!-- id: 9 --> (ON HOLD)
- [x] Phase 48: Build Optimization & Metadata Enrichment (64-bit & Gallery) <!-- id: 12 -->
    - [x] Enable 64-bit build (`arm64-v8a`) <!-- id: 21 -->
    - [x] Integrate `RDBManager` for metadata lookup (`.rdb`) <!-- id: 22 -->
    - [x] Populate `GameItem` fields (Developer, Genre, Description) <!-- id: 23 -->
- [x] **Documentation Cleanup**
    - [x] Prune stale subdirectories (`plans`, `audits`, `walkthroughs`) in `docs/brain`.
    - [x] Prune stray `*.resolved` and `*.metadata.json` files.
    - [x] Verify clean state.

## Completed
- [x] Initial log analysis and UI audit <!-- id: 5 -->
- [x] Identified `selectedGame` race condition <!-- id: 6 -->
- [x] Enforce KISS Back Navigation (Details -> Library -> Dashboard) <!-- id: 11 -->
- [x] Fix `SavedStateHandle` Serialization Crash (Make `GameItem` Parcelable)
