import json
import os
import csv
from collections import Counter

# Paths
MAPPING_FILE = r"c:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\arcade_mapping.json"
PLAYLIST_DIR = r"K:\RetroArchPlay\playlists"
REPORT_DIR = r"c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs"

# Grouping Configuration
THRESHOLD = 14
MAJOR_MANUFACTURERS = {
    "Capcom", "Sega", "Konami", "Namco", "SNK", "Taito", "Data East", "Irem", 
    "Technos", "Atari", "Midway", "Cave", "Psikyo", "Banpresto", "Jaleco", "Visco"
}

# Normalization Map
NORMALIZATION = {
    "Taito Corporation": "Taito",
    "Taito Corporation Japan": "Taito",
    "Taito America Corporation": "Taito",
    "Data East Corporation": "Data East",
    "Data East USA": "Data East",
    "Technos Japan": "Technos",
    "Atari Games": "Atari",
    "Bally Midway": "Midway",
    "Sega / Westone": "Sega",
    "Sanritsu / Sega": "Sega",
    "Coreland / Sega": "Sega",
    "Alpha Denshi Co.": "Alpha Denshi",
    "Video System Co.": "Video System",
}

def parse_lpl(file_path):
    items = []
    try:
        with open(file_path, 'r', encoding='utf-8') as f:
            content = f.read()
            if content.strip().startswith('{'):
                data = json.loads(content)
                for item in data.get('items', []):
                    path = item.get('path', '')
                    rom_name = os.path.splitext(os.path.basename(path))[0]
                    items.append(rom_name)
            else:
                lines = content.splitlines()
                for i in range(0, len(lines), 6):
                    if i + 1 < len(lines):
                        path = lines[i]
                        rom_name = os.path.splitext(os.path.basename(path))[0]
                        items.append(rom_name)
    except Exception as e:
        print(f"Error parsing {file_path}: {e}")
    return items

def get_normalized_manufacturer(rom, mapping):
    entry = mapping.get(rom)
    if not entry or "manufacturer" not in entry:
        return "Unknown"
    
    raw = entry["manufacturer"]
    # Apply direct normalization
    norm = NORMALIZATION.get(raw, raw)
    
    # Fuzzy merge for major brands if they start with the name
    for major in MAJOR_MANUFACTURERS:
        if norm.startswith(major):
            return major
            
    return norm

def generate_report():
    print("Loading arcade mapping...")
    with open(MAPPING_FILE, 'r', encoding='utf-8') as f:
        mapping = json.load(f)

    # Specific Playlist Overrides (User requested CPS-I, PGM, etc.)
    # If a ROM is in these playlists, we label them by Hardware/Set name
    SET_OVERLAY = {
        "FBNeo - CPS-I - Arcade Games.lpl": "CPS-I",
        "FBNeo - CPS-II - Arcade Games.lpl": "CPS-II",
        "FBNeo - CPS-III - Arcade Games.lpl": "CPS-III",
        "PGM.lpl": "PGM",
        "Psikyo.lpl": "Psikyo",
    }

    playlists = {
        "FBNeo": ["FBNeo - Arcade Games.lpl", "FBNeo - CPS-I - Arcade Games.lpl", "FBNeo - CPS-II - Arcade Games.lpl", "FBNeo - CPS-III - Arcade Games.lpl", "PGM.lpl", "Psikyo.lpl"],
        "MAME": ["MAME.lpl", "MAME 2003-Plus.lpl", "MAME 2003.lpl", "MAME 2010.lpl"]
    }

    results = {}

    for category, files in playlists.items():
        rom_to_label = {}
        
        for file_name in files:
            path = os.path.join(PLAYLIST_DIR, file_name)
            if os.path.exists(path):
                print(f"Parsing {file_name}...")
                roms = parse_lpl(path)
                label_override = SET_OVERLAY.get(file_name)
                
                for rom in roms:
                    if label_override:
                        rom_to_label[rom] = label_override
                    elif rom not in rom_to_label:
                        rom_to_label[rom] = get_normalized_manufacturer(rom, mapping)
        
        # Calculate Counts
        counts = Counter(rom_to_label.values())
        
        # Grouping Logic
        final_counts = Counter()
        others_count = 0
        
        for m, count in counts.items():
            if m == "Unknown":
                final_counts["Unknown"] += count
            elif m in MAJOR_MANUFACTURERS or m in SET_OVERLAY.values() or count >= THRESHOLD:
                final_counts[m] += count
            else:
                others_count += count
        
        if others_count > 0:
            final_counts["Autres Manufacturers"] = others_count

        results[category] = {
            "counts": final_counts,
            "total": len(rom_to_label),
            "original_distinct": len(counts)
        }

    # Write CSVs
    os.makedirs(REPORT_DIR, exist_ok=True)
    for category, data in results.items():
        csv_path = os.path.join(REPORT_DIR, f"arcade_distribution_grouped_{category}.csv")
        with open(csv_path, 'w', newline='', encoding='utf-8') as csvfile:
            writer = csv.writer(csvfile)
            writer.writerow(['Category/Manufacturer', 'Game Count'])
            # SORT ALPHABETICALLY
            for m in sorted(data["counts"].keys()):
                writer.writerow([m, data["counts"][m]])
        print(f"Grouped Report generated: {csv_path}")

    # Generate Markdown Summary
    md_path = os.path.join(REPORT_DIR, "arcade_distribution_grouped_summary.md")
    with open(md_path, 'w', encoding='utf-8') as f:
        f.write("# Grouped Arcade Distribution Report (Alphabetical)\n\n")
        f.write(f"> Audit Threshold: < {THRESHOLD} games (excluding major brands)\n\n")
        
        for category, data in results.items():
            f.write(f"## {category}\n")
            f.write(f"- **Total Games**: {data['total']}\n")
            f.write(f"- **Original Classes**: {data['original_distinct']}\n")
            f.write(f"- **Refined Groups**: {len(data['counts'])}\n\n")
            
            f.write("| Group | Game Count |\n")
            f.write("| :--- | :--- |\n")
            # SORT ALPHABETICALLY
            for m in sorted(data["counts"].keys()):
                f.write(f"| {m} | {data['counts'][m]} |\n")
            f.write("\n")
    
    print(f"Grouped Summary generated: {md_path}")

if __name__ == "__main__":
    generate_report()
