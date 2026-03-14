# Overlay Asset Audit

The user is reporting that `arcade-retroplay` overlays are not appearing in RetroArch, even though they are present in the filesystem and work in the RetroPad Editor.

## Status Checklist

- [ ] Verify `AssetsDownloader.kt` extraction logic for `arcade-retroplay` [/]
- [ ] Check file permissions and ownership of extracted assets [ ]
- [ ] Confirm the exact absolute path used by RetroArch at runtime [ ]
- [ ] Audit `.cfg` file contents for path correctness [ ]
- [ ] Test if moving images out of `img/` subdirectory fixes resolution [ ]
- [ ] Investigate if `retroarch.cfg` requires a trailing slash or specific path format [ ]

## Findings

### Pathing
- `retroarch.cfg` says: `overlay_directory = "/data/user/0/com.retroplayarch/overlays"`
- `AssetsDownloader` uses: `context.applicationInfo.dataDir + "/overlays"`
- Usually `/data/data/com.retroplayarch` is a symlink to `/data/user/0/com.retroplayarch`.

### Folder Structure (from previous view)
- `overlays/gamepads/arcade-retroplay/retroplay-*.cfg`
- `overlays/gamepads/arcade-retroplay/img/*.png`

### Possible Issues
1. **Case sensitivity**: Android (Linux) is case-sensitive. "img" vs "Img" or "IMG".
2. **Relative paths in CFG**: `overlay0_desc0_overlay = img/start.png`. If RetroArch doesn't resolve from the `.cfg` location, it might fail.
3. **Extraction Failure**: Maybe `ensureArcadeRetroPlayOverlays` isn't being called or is failing silently.
