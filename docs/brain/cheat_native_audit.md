# Audit Report: Native RetroArch Cheat Loading Logic

This audit examines how the original RetroArch C/C++ core handles cheat file detection and loading.

## 1. Filename Construction (Native)
In **`runloop.c`** (line 8177) and **`cheat_manager.c`** (line 707), RetroArch defines the "expected" cheat filename as:
- `[ROM_BASENAME].cht`
- **Example**: If the game is `Super Mario World (USA).sfc`, the native cheat file searched is `Super Mario World (USA).cht`.

## 2. Directory Resolution & Hierarchy
The native function `cheat_manager_get_game_specific_filename` (in `cheat_manager.c`) follows this logic:
1.  **Root Directory**: Reads the `cheat_database_path` from `retroarch.cfg`.
2.  **Sub-folder**: Uses `sysinfo.library_name` (e.g., `Snes9x`, `FCEUmm`). 
    > [!NOTE]
    > While the code uses the core's internal library name, most localized repositories (like the one Phoenix uses) organize by **System Name** (e.g., `Nintendo - Game Boy Advance`).
3.  **Final Path**: `{cheat_database_path}/{CORE_NAME}/{ROM_BASENAME}.cht`

## 3. Configuration & Overrides
The cheat system is heavily dependent on the following configuration keys:

| Key | Config File | Description |
| :--- | :--- | :--- |
| `cheat_database_path` | `retroarch.cfg` | The base directory where console/core subfolders are located. |
| `apply_cheats_after_load` | `retroarch.cfg` | If `true`, RetroArch automatically applies codes upon loading the `.cht` file. |
| `cheat_directory` | `retroarch.cfg` | Often used as a secondary fallback for user-saved cheats. |

### Game-Specific Overrides (`jeu.cfg`)
If a user creates an override for a specific game, they can change the `cheat_database_path`. In this case, the native C++ logic will respect the new path defined in the override.

## 4. Native Loading Sequence
1.  During content init, `retroarch.c` calls `command_event_init_cheats`.
2.  It attempts to load `[ROM_BASENAME].cht` from the directory structure above.
3.  If found, the codes are parsed into the `cheat_manager_state` struct.
4.  The "Apply" loop in `runloop.c` then starts writing these values to memory 60 times per second if enabled.

## Conclusion for Phoenix
To align perfectly with native behavior, Phoenix should:
- Use the `cheat_database_path` from the authoritative `retroarch.cfg`.
- Prioritize detection based on the exact ROM filename, but continue allowing the manual browser as a fallback since many cheat databases don't match ROM basenames perfectly.
