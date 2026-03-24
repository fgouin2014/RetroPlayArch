# Architecture: Strict Manual Save State Loading

## Overview
RetroPlayArch implements a custom "Strict" mechanism to force the loading of user-selected save states. This architecture bypasses the standard RetroArch `savestate_auto_load` configuration, which proved unreliable on Android.

Instead, we use a direct pipeline from the Phoenix UI (Kotlin) to the RetroArch Core (C/C++), guaranteeing that a specific state file is loaded immediately after initialization.

---

## 1. The Pipeline (How it works)

The process follows a strict 4-step sequence:

### Step 1: Selection (Phoenix UI)
*   **Location:** `PhoenixGameDetailsActivity.kt`
*   **Action:** User selects a specific Save State (Slot or File) from the "Visual Save Manager".
*   **Component:** `SaveHelper.kt` scans and identifies valid `.state` files.

### Step 2: Intent Injection (Kotlin)
*   **Location:** `RetroArchLauncher.kt`
*   **Action:** The absolute path of the selected state is injected into the launch Intent.
*   **Code:** `intent.putExtra("SAVESTATE", stateFile.absolutePath)`
*   **Validation:** `validateStatePath()` ensures the file belongs to the selected Core (prevents cross-core loading errors).

### Step 3: Native Reception (C - Driver)
*   **Location:** `frontend/drivers/platform_unix.c`
*   **Function:** `frontend_unix_get_env`
*   **Action:** The Native Activity intercepts the Android Intent startup. It extracts the string value of `SAVESTATE` and assigns it to the global structure `args->state_path`.
*   **Note:** At this stage, the path is stored in memory but NOT yet loaded.

### Step 4: Forced Execution (C - Core)
*   **Location:** `retroarch.c`
*   **Function:** `retroarch_main_init`
*   **Action:** Immediately after the Emulator Core initializes (and before the first frame is drawn), we verify if `args->state_path` is set.
*   **The Bypass:** If a path exists, we explicitly trigger the command `command_event(CMD_EVENT_LOAD_STATE, NULL)`.
*   **Result:** This overrides any internal configuration or auto-save settings, forcing the engine to load the requested file instantly.

---

## 2. Standard Behavior vs. Manual Load

*   **Normal Launch (Play):**
    *   No `SAVESTATE` extra is sent.
    *   The "Forced Execution" block in `retroarch.c` is skipped.
    *   RetroArch behaves normally (loading standard auto-saves if configured in settings).

*   **Manual Load (Select State -> Play):**
    *   `SAVESTATE` extra IS sent.
    *   The "Forced Execution" block activates.
    *   The specific chosen state is loaded, ignoring the standard auto-save.

---

## 3. Critical Failure Points (Troubleshooting)

If save loading fails, check these specific links in the chain:

1.  **File Visibility (`SaveHelper.kt`):**
    *   Does the interface actually *see* the file?
    *   *Check:* correct folder scanning and file extensions (`.state`, `.stateX`).

2.  **Intent Transmission (`RetroArchLauncher.kt`):**
    *   Is the path passed correctly to `launch()`?
    *   *Check:* `validateStatePath` might block the launch if the folder structure is invalid (Strict Core Mapping).

3.  **Native Build (`platform_unix.c` / `retroarch.c`):**
    *   Has the native library (`libretroarch-activity.so`) been rebuilt?
    *   *Check:* Verify build logs. A simple Git Restore does NOT restore the compiled binaries. You must run `installAarch64Debug` after any native code change.

4.  **Core Compatibility:**
    *   Is the `.state` file compatible with the currently loaded Core version?
    *   *Check:* Version mismatches between the Core that created the save and the Core trying to load it can cause silent failures.
