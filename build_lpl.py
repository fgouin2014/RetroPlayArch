import json
import os

with open('c:/androidProject/RetroPlayArch/genesis_files.txt', 'r', encoding='utf-8') as f:
    lines = [line.strip() for line in f if line.strip()]

items = []
for line in lines:
    filename = os.path.basename(line)
    label = os.path.splitext(filename)[0]
    
    items.append({
        "path": line,
        "label": label,
        "core_path": "DETECT",
        "core_name": "DETECT",
        "crc": "00000000",
        "db_name": "Sega - Mega Drive - Genesis.rdb"
    })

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

with open('c:/androidProject/RetroPlayArch/Sega - Mega Drive - Genesis.lpl', 'w', encoding='utf-8') as f:
    json.dump(playlist, f, indent=2)

print(f"Generated LPL with {len(items)} items.")
