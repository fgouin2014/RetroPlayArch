import os
import json
import glob

# Audit both main and sub-directories 
PLAYLIST_ROOT = r"C:\androidProject\RetroPlayArch\docs\brain\playlist"
DIRS_TO_AUDIT = [
    PLAYLIST_ROOT,
    os.path.join(PLAYLIST_ROOT, "autres")
]

EXPECTED_ROOT = "/data/user/0/com.retroplayarch.aarch64/cores/"
REPORT_FILE = r"C:\androidProject\RetroPlayArch\docs\brain\playlist\playlist_audit_report.md"

def load_json_robust(path):
    try:
        with open(path, 'r', encoding='utf-8') as f:
            return json.load(f), 'utf-8'
    except UnicodeDecodeError:
        with open(path, 'r', encoding='latin-1') as f:
            return json.load(f), 'latin-1'

def audit_playlists():
    report = []
    report.append("# Playlist Core Audit Report (Unified & Robust)\n")
    
    total_files = 0
    total_issues = 0
    
    for directory in DIRS_TO_AUDIT:
        if not os.path.exists(directory):
            continue
            
        report.append(f"## Directory: {directory}")
        files = sorted(glob.glob(os.path.join(directory, "*.lpl")))
        
        for lpl_path in files:
            total_files += 1
            filename = os.path.basename(lpl_path)
            file_issues = []
            
            try:
                data, encoding = load_json_robust(lpl_path)
                
                # 1. Audit Default Core Path
                def_path = data.get("default_core_path", "")
                if def_path and def_path != "DETECT":
                    if not def_path.startswith(EXPECTED_ROOT):
                        file_issues.append(f"- **Default Core Path Root Mismatch**: `{def_path}`")
                    if "_libretro.so" in def_path and "_libretro_android.so" not in def_path:
                        file_issues.append(f"- **Default Core Suffix Mismatch** (Missing `_android`?): `{def_path}`")
                
                # 2. Audit ROM Paths and Scan Dir for Windows remnants
                scan_dir = data.get("scan_content_dir", "")
                if "O:/" in scan_dir:
                    file_issues.append(f"- **Scan Dir contains Windows path**: `{scan_dir}`")
                
                # 3. Audit Items
                items = data.get("items", [])
                for item in items:
                    # Item Core Path
                    i_core_path = item.get("core_path", "")
                    if i_core_path and i_core_path != "DETECT":
                        if not i_core_path.startswith(EXPECTED_ROOT):
                            file_issues.append(f"- **Item '{item.get('label')}' Core Root Mismatch**: `{i_core_path}`")
                        if "_libretro.so" in i_core_path and "_libretro_android.so" not in i_core_path:
                            file_issues.append(f"- **Item '{item.get('label')}' Core Suffix Mismatch**: `{i_core_path}`")
                    
                    # Item ROM Path
                    rom_path = item.get("path", "")
                    if "O:/" in rom_path:
                        file_issues.append(f"- **Item '{item.get('label')}' ROM Path contains Windows path**: `{rom_path}`")

                if file_issues:
                    total_issues += 1
                    report.append(f"### [MISMATCH] {filename} (Encoding: {encoding})")
                    report.extend(file_issues)
                else:
                    report.append(f"### [OK] {filename} (Encoding: {encoding})")
                    report.append("- No issues found.")
                
                report.append("")

            except Exception as e:
                report.append(f"### [ERROR] {filename}")
                report.append(f"- Failed to audit: {str(e)}")
                report.append("")

    summary = f"Audit complete. Processed {total_files} files, found issues in {total_issues} playlists.\n"
    report.insert(2, summary)
    
    with open(REPORT_FILE, 'w', encoding='utf-8') as f:
        f.write("\n".join(report))
    
    print(summary)
    print(f"Full report generated at: {REPORT_FILE}")

if __name__ == "__main__":
    audit_playlists()
