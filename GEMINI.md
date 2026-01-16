# RetroPlayArch

## Project Overview

**RetroPlayArch** is a customized "Hard Fork" of the official RetroArch Android project. Unlike the standard RetroArch which uses a unified cross-platform range of UIs (Ozone, XMB, GLUI), RetroPlayArch implements a completely native Android Experience named **"Phoenix"**.

The goal is to combine the power of the LibRetro ecosystem with the usability of a modern native Android application.

## Key Differences from Upstream

*   **Architecture**: Replaces the standard `RetroActivity` entry point with a custom Activity stack (`MainMenuActivity`, `PhoenixGameDetailsActivity`).
*   **UIEngine**: Uses native Android XML Layouts and Activities instead of RetroArch's internal menu drivers.
*   **Data Management**: Implements strict data control for Saves, Playlists, and Cores to prevent user error and improve stability.

## Development Conventions

### Technologies

*   **Languages**: Kotlin (UI/Logic), Java (Legacy Bridge), C/C++ (LibRetro Core).
*   **UI**: Native Android Views (XML) & Custom Drawables.
*   **Core**: LibRetro API (JNI hooking into `RetroArch`).

### Project Structure (Custom)

Unlike the standard Android project or the previous `RetroPlay` iteration, this project organizes its specific native code in a dedicated package structure:

*   **`pkg/android/phoenix/`**: The core of this fork. Contains all native UI code, layouts, and custom managers.
    *   `src/com/retroplayarch/browser/retroplay/`: Main application logic (Activities, Fragments).
    *   `res/layout/`: Custom XML interfaces (modern design).
*   **`libretro-common/` & `media/`**: Standard RetroArch components (kept compatible with upstream).

## **CRITICAL: Project History & Architecture**
> **[ ! ] READ THIS FIRST**
> For a complete understanding of the custom "Phoenix" architecture, unique features, and development history of this hard fork, YOU MUST READ:
> **[comprehensive_project_history.md](comprehensive_project_history.md)**
> This file contains the definitive context for:
> *   The "Phoenix" UI Architecture
> *   Strict Save & Favorites Systems
> *   Memory/OOM Stability Fixes
