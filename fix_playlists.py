import os
import json
import glob

# Process both main and sub-directories
PLAYLIST_ROOT = r"C:\androidProject\RetroPlayArch\docs\brain\playlist"
DIRS_TO_PROCESS = [
    PLAYLIST_ROOT,
    os.path.join(PLAYLIST_ROOT, "autres")
]

EXPECTED_ROOT = "/data/user/0/com.retroplayarch.aarch64/cores/"
LOG_FILE = r"C:\androidProject\RetroPlayArch\docs\brain\playlist\playlist_fix_report.md"

def fix_core_path(path):
    if not path or path == "DETECT":
        return path
    
    filename = os.path.basename(path)
    if not path.startswith(EXPECTED_ROOT):
        path = EXPECTED_ROOT + filename
    
    if "_libretro.so" in path and "_libretro_android.so" not in path:
        path = path.replace("_libretro.so", "_libretro_android.so")
    
    return path

def fix_rom_path(path):
    mapping = {
        "O:/batocera/roms/fbneo": "/storage/emulated/0/GameLibrary-Data_/roms/FBNeo - Arcade Games"
    }
    
    for old_base, new_base in mapping.items():
        if path.startswith(old_base):
            return path.replace(old_base, new_base)
            
    return path

def load_json_robust(path):
    # Try UTF-8 first
    try:
        with open(path, 'r', encoding='utf-8') as f:
            return json.load(f), 'utf-8'
    except UnicodeDecodeError:
        # Fallback to latin-1
        with open(path, 'r', encoding='latin-1') as f:
            return json.load(f), 'latin-1'

def fix_playlists():
    report = []
    report.append("# Playlist Fix Report (Unified & Robust)\n")
    processed_count = 0
    fixed_count = 0
    
    for directory in DIRS_TO_PROCESS:
        if not os.path.exists(directory):
            continue
            
        report.append(f"## Directory: {directory}")
        files = glob.glob(os.path.join(directory, "*.lpl"))
        
        for lpl_path in files:
            processed_count += 1
            filename = os.path.basename(lpl_path)
            try:
                data, encoding = load_json_robust(lpl_path)
                
                modified = False
                file_fixes = []
                
                # Fix Default Core
                old_def_path = data.get("default_core_path", "")
                if old_def_path:
                    new_def_path = fix_core_path(old_def_path)
                    if new_def_path != old_def_path:
                        data["default_core_path"] = new_def_path
                        modified = True
                        file_fixes.append(f"- Fixed Default Core Path: `{old_def_path}` -> `{new_def_path}`")

                # Fix Scan Dir
                old_scan_dir = data.get("scan_content_dir", "")
                if old_scan_dir:
                    new_scan_dir = fix_rom_path(old_scan_dir)
                    if new_scan_dir != old_scan_dir:
                        data["scan_content_dir"] = new_scan_dir
                        modified = True
                        file_fixes.append(f"- Fixed Scan Dir: `{old_scan_dir}` -> `{new_scan_dir}`")

                # Fix Items
                items = data.get("items", [])
                items_updated_count = 0
                for item in items:
                    item_modified = False
                    # Core Path
                    old_i_path = item.get("core_path", "")
                    if old_i_path:
                        new_i_path = fix_core_path(old_i_path)
                        if new_i_path != old_i_path:
                            item["core_path"] = new_i_path
                            item_modified = True
                    
                    # ROM Path
                    old_rom_path = item.get("path", "")
                    if old_rom_path:
                        new_rom_path = fix_rom_path(old_rom_path)
                        if new_rom_path != old_rom_path:
                            item["path"] = new_rom_path
                            item_modified = True
                    
                    if item_modified:
                        items_updated_count += 1
                        modified = True

                if modified:
                    fixed_count += 1
                    # Save back with same encoding, but prefer UTF-8 for future compatibility if possible
                    # However, to be safe and avoid character corruption, we stick to the detected encoding
                    with open(lpl_path, 'w', encoding=encoding) as f:
                        json.dump(data, f, indent=2, ensure_ascii=False)
                    
                    report.append(f"### [FIXED] {filename} (Encoding: {encoding})")
                    report.extend(file_fixes)
                    if items_updated_count > 0:
                        report.append(f"- Items updated: {items_updated_count}")
                    report.append("")
                else:
                    report.append(f"### [OK] {filename}")
                    report.append("- No changes needed.")
                    report.append("")

            except Exception as e:
                report.append(f"### [ERROR] {filename}")
                report.append(f"- Failed to process: {str(e)}")
                report.append("")

    report.insert(1, f"Processed {processed_count} files, fixed {fixed_count} files.\n")
    
    with open(LOG_FILE, 'w', encoding='utf-8') as f:
        f.write("\n".join(report))
    
    print(f"Fix complete. Report generated at: {LOG_FILE}")

if __name__ == "__main__":
    fix_playlists()
