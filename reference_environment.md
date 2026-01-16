# RetroArch Reference Environment

**Location:** `C:\androidProject\gitproject\RetroArch_Ref`
**Upstream URL:** `https://github.com/libretro/RetroArch.git`
**Branch:** `master`

## Purpose
This directory serves as the **Clean Official Reference** for the RetroPlayArch project. Since RetroPlayArch is a "Hard Fork" with significant custom code, this reference environment allows us to:
1.  **Compare Divergence:** Check how far our custom code (`pkg/android/phoenix`) has drifted from the offical upstream.
2.  **Source Assets:** Retrieve standard assets (Overlays, Shaders, Databases) that are too large to keep in our main development repo.
3.  **Cherry-Pick Fixes:** Identify and port critical core C/C++ fixes from the official project into our fork.

## Structure
Unlike a standard "clone", this environment has been hybrid-built:
*   **Git Repository**: It is a fully functional git repo tracking `origin/master` of the official RetroArch.
*   **Media Assets**: It contains the expanded contents of standard asset zips (libretro-database, overlays, shaders) in `media/`, which are often git-ignored or fetched via scripts in the official repo.

## How to Update
To update this reference code to the absolute latest version from GitHub:

```powershell
cd C:\androidProject\gitproject\RetroArch_Ref
git pull origin master
```

*Note: This will update the C/C++ core code. It will NOT automatically update the `media/` assets (databases/cheats), as these were extracted manually from zips. If you need new assets, you must download the latest zips from the LibRetro buildbot and extract them here.*

## Usage in Development
When we are unsure if a bug is caused by our custom "Phoenix" code or the underlying engine:
1.  Check if the file exists here in `RetroArch_Ref`.
2.  Compare the file contents.
3.  If the file is identical, the bug is likely in the core engine.
4.  If the file differs significantly (outside of `phoenix/`), we may have broken something in our fork.
