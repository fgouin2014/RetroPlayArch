import csv
import os
import shutil

# Paths
AUDIT_CSV = r'K:\mame_1g1r_audit.csv'
ROM_2026_MAME = r'K:\roms_2026\retroplayarch\roms\mame'
RETRO_MAME = r'K:\RetroArchPlay\roms\mame'

CLONES_DIR = os.path.join(ROM_2026_MAME, '_Clones')
EXTRAS_DIR = os.path.join(ROM_2026_MAME, 'MAME - Extras')

def main():
    if not os.path.exists(CLONES_DIR): os.makedirs(CLONES_DIR)
    if not os.path.exists(EXTRAS_DIR): os.makedirs(EXTRAS_DIR)
    
    roms_in_2026 = set()
    clones_in_2026 = []
    missing_parents_in_retro = []
    
    # 1. Read Audit
    with open(AUDIT_CSV, 'r', encoding='utf-8') as f:
        reader = csv.DictReader(f)
        for row in reader:
            if row['Source'] == 'roms_2026':
                roms_in_2026.add(row['ROM'])
                if row['Status'] == 'CLONE':
                    clones_in_2026.append(row)
            elif row['Source'] == 'RetroArchPlay':
                if row['Status'] == 'PARENT':
                    missing_parents_in_retro.append(row)

    # 2. Cleanup Clones in 2026
    print(f"Cleaning Clones in roms_2026...")
    for clone in clones_in_2026:
        src = os.path.join(ROM_2026_MAME, clone['Path'])
        dest = os.path.join(CLONES_DIR, clone['File'])
        if os.path.exists(src):
            shutil.move(src, dest)
            print(f"Moved clone to quarantine: {clone['File']}")

    # 3. Merge Missing Parents from RetroArchPlay
    print(f"\nMerging missing Parents from RetroArchPlay to Extras...")
    merged_count = 0
    for parent in missing_parents_in_retro:
        if parent['ROM'] not in roms_in_2026:
            src = os.path.join(RETRO_MAME, parent['File'])
            dest = os.path.join(EXTRAS_DIR, parent['File'])
            if os.path.exists(src) and not os.path.exists(dest):
                shutil.copy2(src, dest)
                merged_count += 1
                if merged_count % 100 == 0:
                    print(f"Merged {merged_count} games...")
                    
    print(f"\nFinished!")
    print(f"- Clones quarantined: {len(clones_in_2026)}")
    print(f"- Parents merged: {merged_count}")

if __name__ == "__main__":
    main()
