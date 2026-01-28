# Plan: Fix Missing NEC TurboGrafx 16 Logo

The system uses the ROM directory name as a hint to find logos in `Colorlogos`. For NEC TurboGrafx 16, the directory is `pce`, but the logo files are named differently.

## Proposed Changes

### [Colorlogos](file:///C:/androidProject/RetroPlayArch/pkg/android/phoenix/Colorlogos) [RENAME/COPY]
- Copy `tg16.svg` to `pce.svg`.
- Copy `pcengine.png` to `pce.png` (as fallback).

## Verification Plan

### Manual Verification
1. Verify `pce.svg` and `pce.png` exist in the `Colorlogos` folder.
2. Run the app and check if the NEC system now displays the TurboGrafx 16 logo.
