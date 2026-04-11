#!/usr/bin/env python3
"""
list_unrecognized.py - Liste les ROMs MAME non reconnues dans arcade_mapping.json
"""
import json
import sys
from pathlib import Path
from difflib import get_close_matches

MAPPING_PATH = Path(__file__).parent.parent / "assets" / "database" / "arcade_mapping.json"
LIST_PATH    = Path(__file__).parent / "mame_roms_list.txt"
OUTPUT_PATH  = Path(__file__).parent / "unrecognized_roms.txt"

BIOS = {
    "neogeo","pgm","skns","awbios","naomi","naomigd","cpis","qsound",
    "dc_boot","dc_flash","hod2bios","konamigx","namco","taitobio","stvbios",
    "midssio","midyunit","midwunit","midtunit","midxunit","midvunit",
    "decocass","pgm2","cave","midas","jalmah","plygonet","playch10"
}

def main():
    mapping = json.loads(MAPPING_PATH.read_text(encoding="utf-8"))
    all_keys = list(mapping.keys())
    lines    = LIST_PATH.read_text(encoding="utf-8", errors="replace").splitlines()

    unrecognized = []

    for line in lines:
        rom_id = Path(line.strip()).stem.lower().strip("\ufeff")
        if not rom_id:
            continue
        if rom_id in BIOS:
            continue
        if mapping.get(rom_id):
            continue

        # Clone heuristic (strip 1-3 chars)
        found_parent = False
        for i in range(1, 4):
            if len(rom_id) > i:
                guess = rom_id[:-i]
                if mapping.get(guess, {}).get("manufacturer"):
                    found_parent = True
                    break
        if found_parent:
            continue

        # No match at all → unrecognized
        matches = get_close_matches(rom_id, all_keys, n=1, cutoff=0.78)
        if matches:
            m = matches[0]
            e = mapping[m]
            sugg = f"  -> {m!r} = {e.get('name', '?')} ({e.get('manufacturer', '?')})"
        else:
            sugg = None

        unrecognized.append((rom_id, sugg))

    # Sort alphabetically and write
    unrecognized.sort(key=lambda x: x[0])

    lines_out = [f"Total non reconnues : {len(unrecognized)}\n"]
    for rom_id, sugg in unrecognized:
        lines_out.append(f"  [{rom_id}.zip]")
        if sugg:
            lines_out.append(sugg)

    report = "\n".join(lines_out)
    print(report)
    OUTPUT_PATH.write_text(report, encoding="utf-8")
    print(f"\nRapport sauvegarde: {OUTPUT_PATH}")

if __name__ == "__main__":
    main()
