# Walkthrough - Advanced UX & Contextual Cores

This update introduces intelligent core management and a more flexible, discovery-focused UI.

## 🛡️ Contextual Core Management
The **Core Manager** now recognizes the context from which it was opened.
- **Game Details**: Clicking "Sélecteur de Cœurs" from a game page automates a filter for that specific console (e.g., Nintendo 64).
- **Library (Game List)**: Accessing the Core Manager from the unified gear menu now applies a filter for the currently selected system.
- **UI Feedback**: A "Filter: [System]" badge appears in the Core Manager header to confirm the contextual view.

## 🎨 UI/UX Overhaul: Retractable Actions & Discovery

### 1. Retractable Header Actions
To simplify the interface, the group of header icons (Search, Explore, Alphabet) can now be tucked away.
- **Default State**: Both menus are now **closed by default** to maximize screen real estate upon entering a view.
- **Auto-Collapse Trigger**: Clicking any action inside the retractable bar (Search, Alphabet, Favorite) or selecting a menu item from the gear icon now triggers an **automatic retraction**.
- **Smooth Animation**: Uses `AnimatedVisibility` for a premium feel.
- **Availability**: Implemented in both the **Library** and **Game Details** screens.

### 2. FAB-Based Discovery
Two new Floating Action Buttons (FABs) provide quick access to core features:
- **Main FAB (Search)**: Toggles the **Search Shade** (modular search bar).
- **Small FAB (Alphabet)**: Toggles the **Alphabet Index** for rapid library scrolling.
- **Benefit**: Keeps the top bar clean while maintaining rapid discovery tools at thumb-reach.

### 3. Unified Gear Menu Polish
- **Priority**: The **Sélecteur de Cœurs** is now the first item in the consolidated gear menu.
- **Contextual**: Inside the Library, it defaults to the filtered view of the current console.

### 4. Search Refinement
- The search placeholder has been shortened to "Rechercher..." for better readability on smaller screens.

## ✅ Verification
- Verified horizontal retraction animations in Library & Details.
- Verified system-name passing via NavHost parameters (`cores?system={system}`).
- Confirmed FAB positioning and shade toggling logic.
