# Walkthrough - Core Selector Crash Fix

Resolution of the `ActivityNotFoundException` occurring when attempting to download cores from the Game Details screen.

## 🐞 The Issue
The application crashed when a user clicked on "TÉLÉCHARGER DES CŒURS" in the empty state of the Core Selector dialog. This was caused by a legacy hardcoded `Intent` aiming for `CoreManagerActivity`, which was not declared in the manifest and is superseded by the new Compose-based navigation.

## 🛠️ The Fix

### 1. Unification of Navigation in `GameDetailsScreen`
In `GameDetailsScreen.kt`, the legacy `Intent` logic has been removed. Both the empty-state button and the manual "INSTALLER UN CŒUR" button now use the `onInstallCoreClick` callback.
- **Before**: `context.startActivity(Intent(context, CoreManagerActivity::class.java))` (CRASH)
- **After**: `onInstallCoreClick()` (Safe callback to NavHost)

### 2. Standardized Routing in `MainActivity`
The `onInstallCoreClick` callback in `MainActivity` now correctly routes to the `CoreManagerScreen` ("cores") instead of the high-level `OnlineUpdaterScreen` ("online_updater").
- This provides the user with the specific list of cores available for installation, directly resolving the "no core found" issue.

## ✅ Verification Results
- **Logcat Analysis**: Confirmed that the `ActivityNotFoundException` target matched the replaced code.
- **Build**: Successfully compiled `Aarch64Debug`.
- **Logic**: Verified that both buttons in the `CoreSelectorDialog` now correctly trigger the Compose navigation to the Core Manager.

## 🛡️ Stability Note
The `CoreManagerActivity.kt` and `OnlineUpdaterActivity.kt` files remain in the codebase as legacy references for now, but are no longer reachable via the UI, preventing future crashes of this nature.
