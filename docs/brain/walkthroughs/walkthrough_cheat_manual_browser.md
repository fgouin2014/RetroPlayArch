# Walkthrough - Manual Cheat Browser

I have implemented a purely manual cheat browser that gives you full control over selecting cheat files.

## Changes Made

### 1. Unified Console Browser
In [CheatManager.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/cheat/CheatManager.kt), I removed the automatic filtering by game name.
- **Effect**: When you open the cheat menu, you now see **every** `.cht` file available for that console in the official database.

### 2. Context-Aware Search
In [CheatViewModel.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatViewModel.kt) and [CheatDialog.kt](file:///c:/androidProject/RetroPlayArch/pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ui/screen/CheatDialog.kt):
- **Browse Mode**: The search bar now shows "Rechercher un fichier (.cht)..." and filters the list of available cheat files.
- **Code Mode**: Once a file is selected, the search bar switches to "Rechercher un code..." and filters the actual cheats inside that file.
- **Auto-Reset**: The search is automatically cleared when you select a new file to avoid confusion.

### 3. UI Stability & Filter
- Added layout weights to ensure the lists take up all available space.
- Improved the "Back" button behavior.
- **Fix**: Added a security check to filter out files with blank names (like `.cht` or hidden files) that were appearing as invisible items at the top of the list.

## How to Verify
1.  Open Cheats for any game.
2.  **Browser**: Use the search bar to find a specific game by file name (ex: "Metroid").
3.  **Selection**: Select a file.
4.  **Cheats**: Use the search bar again to find a specific code (ex: "Infini").
5.  **Switch**: Click **MODIFIER LA SOURCE** to return to the full console library.
