# Walkthrough: State Recovery & Exit Fix

I have implemented a robust state recovery system to solve the "Black Screen on Exit" bug.

## The "Real" Cause
RetroArch's Android activities often call `System.exit(0)` upon quitting. This kills the entire application process. When the user returns, Android recreation occurred, but the **Phoenix UI** was losing its "Selected Game" state because it was stored as a transient variable in the ViewModel. This left the `GameDetailsScreen` with no data to display, resulting in a black screen.

## Changes Made

### 1. Persistent Models
- **GameItem & SaveStateItem**: Both are now `@Parcelize` and implement `Parcelable`. This allows them to be bundled and saved by the Android system during process death.

### 2. ViewModel Persistence
- **DashboardViewModel**: Now utilizes `SavedStateHandle`. The `selectedGame` state is no longer a simple `MutableStateFlow`; it's a `getStateFlow` backed by the system-managed state bundle.
- **Result**: Even if the process is killed, the game you were looking at is remembered when the app restarts.

### 3. UI Safety Net
- **MainActivity**: Added a `LaunchedEffect` in the `game_details` route. If for any reason the game data is still missing after a restoration attempt, the app gracefully pops back to the Dashboard instead of hanging on a black screen.

## Verification

### Scenario: Return from RetroArch
1. Launch a game.
2. Quit RetroArch (Process is killed).
3. **Observation**: `MainActivity onCreate` is logged.
4. **Observation**: `DashboardViewModel` restores `selected_game` from handle.
5. **Result**: The user sees the game details again, ready for the next action.

### Scenario: OS Kill
1. Open a game card.
2. Background the app.
3. Kill process via ADB: `adb shell am kill com.retroplayarch`.
4. Return to app.
5. **Result**: App restores directly to the game card.
