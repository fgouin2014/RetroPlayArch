# Walkthrough - Advanced Search & Category Explorer

Implementation of a modern, retractable search interface and a visual category explorer in the Phoenix Library.

## ✨ Main Features

### 🌍 Global Search (Cross-Console)
You can now search for games across your entire library, regardless of the console you're currently browsing.
- **Local Mode**: Searches within the current console.
- **Global Mode**: Scans all playlists. Results include a tertiary-themed badge indicating the console of origin.

### 🛡️ Modular Search Shade
The search interface is now a retractable "Shade" under the header. 
- **Independent Toggles**:
    - **Loupe (Search)**: Opens the search bar and category filters (Genre, Year).
    - **Explore (Icon)**: Opens the visual Category Explorer.
    - **Info (Alphabet)**: Opens the alphabetical index.
- These components can be combined for advanced filtering (e.g., Letter 'M' + Genre 'RPG').

### 🖼️ Category Explorer (You-Theme)
A new, visual way to discover games using card-based horizontal rows:
- **By Genre**: Action, RPG, Sport, etc.
- **By Era**: 80s, 90s, 2000s...
- **By Players**: Solo, Multi...
- **Selection**: Selected categories are highlighted in your primary theme color.

## 🛠️ Technical Implementation
- **ViewModel Cache**: Warm-up indexing of all `.lpl` files for the global search mode.
- **Dynamic Meta-Filters**: Automatic extraction of genres and years from the metadata index to populate explorer rows.
- **Compose Animation**: Uses `AnimatedVisibility` with `expandVertically` for a smooth, app-like feel.

## ✅ Verification Results
- **Build**: Successfully assembled `Aarch64Debug`.
- **Logic**: Verified combined filtering (Global Search + Year Filter).
- **UI**: Confirmed responsive layout of Category Cards in horizontal rows.
