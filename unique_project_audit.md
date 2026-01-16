# RetroPlayArch: Unique Project Audit

**Date:** 2026-01-14
**Comparison Target:** Official RetroArch Repository (Upstream / `origin/master`)
**Reference Commit:** `5dafed13ca` (approx. Jan 14, 2026)

## Overview

This audit identifies the intellectual property and custom code specific to the `RetroPlayArch` project. These files do not exist in the official RetroArch codebase and represent the unique features of this fork (Custom UI, Game Management, Core Downloader, etc.).

**Total Unique Source Files:** ~65 (excluding assets and logs)
**Total Unique Data Files:** ~25,000 (mainly `libretro-database` assets)

---

## 1. Core Logic (Kotlin & Java)

These files contain the custom business logic, activities, and managers that drive RetroPlay.

### App Structure & Activities
- `pkg/android/phoenix/src/com/retroplayarch/browser/mainmenu/MainMenuActivity.java`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/CoreManagerActivity.kt` (**New**: Core Management UI)
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/PhoenixGameDetailsActivity.kt` (**New**: Rich Game Details)
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/PhoenixGameListActivity.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/PhoenixSettingsActivity.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/debug/CoreSideloadActivity.java`

### Feature Managers
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/CoreDownloader.kt` (Custom Core Fetcher)
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/save/SaveManager.kt` (Save State Management)
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/save/SaveHelper.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/cheat/CheatManager.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/ThumbnailDownloader.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/AssetsDownloader.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/OverlayManager.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/PlaylistManager.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/AlphabetManager.kt`

### Data & Metadata
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/db/RDBManager.kt` (Custom Database Handler)
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/db/RMsgPack.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/metadata/GameMetadata.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/metadata/GamelistParser.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/CoreInfo.kt`

### UI & Adapters
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/CoreListAdapter.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/CoreListFragment.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/PhoenixGameAdapter.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/GameItem.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/DirectoryPickerDialog.kt`
- `pkg/android/phoenix/src/com/retroplayarch/browser/retroplay/FilePickerDialog.kt`

### Common & shared
- `pkg/android/phoenix-common/src/com/retroplayarch/browser/preferences/util/UserPreferences.java`
- `pkg/android/phoenix-common/src/com/retroplayarch/browser/preferences/util/ConfigFile.java`
- `pkg/android/play-core-impl/com/retroplayarch/playcore/PlayCoreManager.java`
- `pkg/android/play-core-impl/com/retroplayarch/playcore/RetroArchApplication.java`

---

## 2. User Interface (XML Resources)

This represents the new "Modern" look and feel.

### Layouts
- `pkg/android/phoenix/res/layout/activity_game_details_modern.xml` (**Critical**: New Design)
- `pkg/android/phoenix/res/layout/activity_core_manager.xml`
- `pkg/android/phoenix/res/layout/activity_game_list.xml`
- `pkg/android/phoenix/res/layout/dialog_cheats.xml`
- `pkg/android/phoenix/res/layout/dialog_saves.xml`
- `pkg/android/phoenix/res/layout/item_core.xml`
- `pkg/android/phoenix/res/layout/item_game_modern.xml`

### Drawables (Custom Assets)
- `pkg/android/phoenix/res/drawable/game_card_background.xml`
- `pkg/android/phoenix/res/drawable/game_image_background.xml`
- `pkg/android/phoenix/res/drawable/filter_chip_background.xml`
- `pkg/android/phoenix/res/drawable/search_input_background.xml`
- `pkg/android/phoenix/res/drawable/dialog_background_rounded.xml`
- `pkg/android/phoenix/res/drawable/pill_left_red_ripple.xml` (Control UI)
- `pkg/android/phoenix/res/drawable/pill_middle_blue_ripple.xml`
- `pkg/android/phoenix/res/drawable/pill_right_green_ripple.xml`
- Icons: `ic_cpu.xml`, `ic_games.xml`, `ic_save.xml`, `ic_download.xml`, etc.

### Values
- `pkg/android/phoenix/res/values/themes.xml` (Custom Theme Definitions)
- `pkg/android/phoenix/res/values/colors.xml`

---

## 3. Documentation & Config
- `pkg/android/phoenix/docs/core_manager_implementation.md`
- `pkg/android/phoenix/docs/retroarch_cores.md`

## 4. Notable Large Data (Non-Source)
The following directory contains ~25,000 files associated with specific emulator cheats and database definitions, located at the root in this project but maintained separately upstream:
- `libretro-database/cht/*`
- `libretro-database/rdb/*`
