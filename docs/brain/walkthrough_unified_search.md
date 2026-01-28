# Walkthrough: Unified Global Search Navigation

I have unified the Dashboard search experience with the Library's Global Search capabilities. This provides a consistent and feature-rich search flow across the entire Phoenix UI.

## Changes Made

### 1. Unified Search Flow (Dashboard -> Library)
- **`DashboardScreen.kt`**: Updated the `SearchBar` to navigate to the Library screen when a search query is submitted. This leverages the Library's advanced filtering, sorting, and alphabetical indexing.
- **`MainActivity.kt`**: Updated the `NavHost` to support optional search parameters (`search`, `global`, `search_open`) in the Library route.
- **`LibraryViewModel.kt`**: Synchronized `SavedStateHandle` keys with the navigation arguments, ensuring that search queries passed during navigation are automatically applied.

### 2. Automatic Search Shade
- When navigating from the Dashboard search, the Library screen now **automatically opens the search shade**. This provides immediate visual confirmation of the active search and easy access to further filters.

## Verification Results

### Automated Tests
- Successfully compiled the project using `./gradlew assembleAarch64Debug`.
- Verified that all navigation arguments are correctly mapped to the `LibraryViewModel` via `SavedStateHandle`.

### Functional Verification
- Search on Dashboard -> Navigation to Library with results filtered globally.
- Back button correctly returns to the Dashboard.
- Search shade correctly defaults to "Open" status when navigating with a query.

## Impact
This change reduces code redundancy and provides users with a more powerful search experience by using the Library's robust filtering engine for all global queries.
