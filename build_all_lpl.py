import os
import sys
import subprocess
import json

def run_adb(cmd):
    result = subprocess.run(f"adb {cmd}", shell=True, capture_output=True, text=True)
    if result.returncode != 0:
        print(f"Error running adb {cmd}: {result.stderr}")
    return result.stdout.strip()

print("Fetching file list from device...")
files_output = run_adb('shell "find /storage/emulated/0/retroplayarch/roms -type f"')
if not files_output:
    print("No files found or adb not connected.")
    sys.exit(1)

junk_exts = {'.jpg', '.png', '.json', '.xml', '.txt', '.hi', '.nv', '.cfg', '.srm', '.state'}

systems = {}

for line in files_output.split('\n'):
    line = line.strip()
    if not line: continue
    
    parts = line.split('/')
    if len(parts) < 3: continue
    
    filename = parts[-1]
    system_name = parts[-2]
    
    if system_name == 'roms': continue # Direct child of roms, no system
    
    ext = os.path.splitext(filename)[1].lower()
    if ext in junk_exts: continue
    
    if system_name not in systems:
        systems[system_name] = []
        
    label = os.path.splitext(filename)[0]
    
    systems[system_name].append({
        "path": line,
        "label": label,
        "core_path": "DETECT",
        "core_name": "DETECT",
        "crc32": "00000000",
        "db_name": f"{system_name}.rdb"
    })

os.makedirs('lpl_export', exist_ok=True)

print(f"Found {len(systems)} systems.")

for system_name, items in systems.items():
    items.sort(key=lambda x: x["label"])
    
    playlist = {
        "version": "1.5",
        "default_core_path": "",
        "default_core_name": "",
        "label_display_mode": 0,
        "right_thumbnail_mode": 0,
        "left_thumbnail_mode": 0,
        "sort_mode": 0,
        "items": items
    }
    
    out_path = os.path.join('lpl_export', f"{system_name}.lpl")
    with open(out_path, 'w', encoding='utf-8') as f:
        json.dump(playlist, f, indent=2)
    print(f"Generated {system_name}.lpl with {len(items)} items.")

run_adb("shell rm -rf /sdcard/retroplayarch/playlists/*")
print("Pushing playlists to device...")
run_adb("push lpl_export/. /sdcard/retroplayarch/playlists/")
print("Done! Restart the app.")
