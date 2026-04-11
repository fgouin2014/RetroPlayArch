#!/usr/bin/env python3
"""
audit_mame_roms.py - Phoenix MAME ROM Collection Audit Tool
============================================================

Compare your local MAME ROM collection against the arcade_mapping.json
to identify:
  - RECOGNIZED:   ROMs that are correctly named and fully known.
  - BIOS/SYSTEM:  Support files (not games, safe to ignore).
  - UNRECOGNIZED: ROMs not found in the mapping (MAME-only, wrong name, or clone).
  - SUGGESTIONS:  Potential correct names for unrecognized ROMs (fuzzy match).

Usage:
    python audit_mame_roms.py --roms /path/to/your/mame/roms
    python audit_mame_roms.py --roms /path/to/mame/roms --mapping /path/to/arcade_mapping.json

Required for ADB pull (optional):
    adb pull /storage/emulated/0/retroplayarch/roms/MAME /tmp/mame_roms_list
"""

import json
import os
import sys
import argparse
from pathlib import Path
from difflib import get_close_matches

# ─────────────────────────────────────────────
# KNOWN BIOS/SYSTEM FILES (not real games)
# ─────────────────────────────────────────────
KNOWN_BIOS = {
    "neogeo", "pgm", "skns", "awbios", "naomi", "naomigd", "cpis", "qsound",
    "dc_boot", "dc_flash", "hod2bios", "konamigx", "namco", "taitobio", "stvbios",
    "midssio", "midyunit", "midwunit", "midtunit", "midxunit", "midvunit",
    "decocass", "pgm2", "cave", "midas", "jalmah", "plygonet",
}

# ─────────────────────────────────────────────
# DEFAULT PATHS
# ─────────────────────────────────────────────
DEFAULT_MAPPING = Path(__file__).parent.parent / "assets" / "database" / "arcade_mapping.json"


def load_mapping(mapping_path: Path) -> dict:
    """Load arcade_mapping.json into a dict keyed by ROM ID."""
    with open(mapping_path, "r", encoding="utf-8") as f:
        return json.load(f)


def get_rom_ids_from_dir(rom_dir: Path) -> list[str]:
    """Collect all .zip and .7z file stems from a directory."""
    roms = []
    for ext in ("*.zip", "*.7z", "*.ZIP", "*.7Z"):
        roms.extend(rom_dir.glob(ext))
    return sorted(set(p.stem.lower() for p in roms))


def get_rom_ids_from_file(list_file: Path) -> list[str]:
    """Read a plain text file of ROM filenames (one per line)."""
    ids = []
    with open(list_file, "r", encoding="utf-8") as f:
        for line in f:
            name = line.strip()
            if name:
                stem = Path(name).stem.lower()
                ids.append(stem)
    return sorted(set(ids))


def find_fuzzy_suggestion(rom_id: str, mapping: dict, cutoff: float = 0.7) -> str | None:
    """Try to find the closest matching key in the mapping."""
    all_keys = list(mapping.keys())
    matches = get_close_matches(rom_id, all_keys, n=3, cutoff=cutoff)
    if matches:
        suggestions = []
        for m in matches:
            entry = mapping[m]
            name = entry.get("name", "?")
            manufacturer = entry.get("manufacturer", "?")
            suggestions.append(f"  → '{m}' = \"{name}\" ({manufacturer})")
        return "\n".join(suggestions)
    return None


def audit(rom_ids: list[str], mapping: dict, verbose: bool = False):
    """Main audit logic."""
    recognized = []
    bios_files = []
    unrecognized = []
    suggestions_map = {}  # rom_id -> suggestion string

    for rom_id in rom_ids:
        if rom_id in KNOWN_BIOS:
            bios_files.append(rom_id)
            continue

        entry = mapping.get(rom_id)
        if entry:
            recognized.append((rom_id, entry.get("name", "?"), entry.get("manufacturer", "?")))
        else:
            # Try stripping 1-3 chars (clone/variant heuristic — same as Phoenix)
            parent_entry = None
            parent_id = None
            for i in range(1, 4):
                if len(rom_id) > i:
                    guess = rom_id[:-i]
                    candidate = mapping.get(guess)
                    if candidate and candidate.get("manufacturer"):
                        parent_entry = candidate
                        parent_id = guess
                        break

            if parent_entry:
                # It's a recognized clone/variant
                recognized.append((
                    rom_id,
                    f"{parent_entry.get('name', '?')} [clone of '{parent_id}']",
                    parent_entry.get("manufacturer", "?")
                ))
            else:
                unrecognized.append(rom_id)
                # Fuzzy match for suggestions
                sugg = find_fuzzy_suggestion(rom_id, mapping, cutoff=0.65)
                if sugg:
                    suggestions_map[rom_id] = sugg

    # ─────────────────────────────────────────────
    # PRINT REPORT
    # ─────────────────────────────────────────────
    total = len(rom_ids)
    print("\n" + "═" * 62)
    print("  🕹️  PHOENIX MAME ROM AUDIT REPORT")
    print("═" * 62)
    print(f"  Total ROMs scanned   : {total}")
    print(f"  ✅ Recognized        : {len(recognized)}")
    print(f"  🔧 BIOS/System files : {len(bios_files)}")
    print(f"  ❌ Unrecognized      : {len(unrecognized)}")
    print("═" * 62)

    if bios_files:
        print(f"\n🔧 BIOS / SYSTEM FILES ({len(bios_files)}) — Safe to ignore:")
        for b in sorted(bios_files):
            print(f"  [{b}.zip]")

    if verbose and recognized:
        print(f"\n✅ RECOGNIZED ({len(recognized)}):")
        for rom_id, name, mfr in sorted(recognized, key=lambda x: x[1]):
            print(f"  [{rom_id}] {name} — {mfr}")

    if unrecognized:
        print(f"\n❌ UNRECOGNIZED ROMs ({len(unrecognized)}) — Not in arcade_mapping.json:")
        print("   These will be SKIPPED by Phoenix during scan or shown with no metadata.\n")
        for rom_id in sorted(unrecognized):
            print(f"  [{rom_id}.zip]")
            if rom_id in suggestions_map:
                print("      Possible matches:")
                print(suggestions_map[rom_id])

    print("\n" + "═" * 62)
    
    # SPECIAL CASE: Report Splatterhouse specifically
    splatter_variants = ["splat", "splatter", "splattero", "splatterj", "splatterb"]
    found_splatter = [(v, v in mapping, v in [r[0] for r in recognized]) for v in splatter_variants]
    
    print("\n🔍 SPLATTERHOUSE DIAGNOSIS:")
    for variant, in_mapping, is_recognized in found_splatter:
        status = "✅ In mapping" if in_mapping else "❌ NOT in mapping"
        scan_status = "→ Would be scanned" if is_recognized else "→ NOT in your collection"
        print(f"  {variant}.zip : {status}  {scan_status}")
    
    print("\n  ℹ️  The correct MAME ROM name for Splatterhouse is:")
    print("       splatter.zip  (World)  or  splattero.zip  (old version)")
    print("  ℹ️  'splat.zip' = 'Splat!' by Williams (1982) — a DIFFERENT game!")
    print("═" * 62 + "\n")

    return recognized, bios_files, unrecognized


def main():
    parser = argparse.ArgumentParser(
        description="Phoenix MAME ROM Audit — Compare your collection with arcade_mapping.json",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog="""
Examples:
  # Scan a local folder of MAME ROMs
  python audit_mame_roms.py --roms /storage/emulated/0/retroplayarch/roms/MAME

  # Use a text file with ROM names (one per line) — useful after ADB pull
  python audit_mame_roms.py --list my_roms.txt

  # Show all recognized ROMs too (verbose)
  python audit_mame_roms.py --roms /path/to/roms --verbose

  # Pull ROM list from Android device via ADB then audit
  #   adb shell ls /storage/emulated/0/retroplayarch/roms/MAME/ > my_roms.txt
  #   python audit_mame_roms.py --list my_roms.txt
        """
    )
    parser.add_argument("--roms", type=Path, help="Path to the folder containing MAME .zip ROMs")
    parser.add_argument("--list", type=Path, dest="list_file", help="Text file with ROM filenames (one per line)")
    parser.add_argument("--mapping", type=Path, default=DEFAULT_MAPPING, help="Path to arcade_mapping.json (default: auto-detect)")
    parser.add_argument("--verbose", "-v", action="store_true", help="Show all recognized ROMs (not just unrecognized)")
    parser.add_argument("--output", "-o", type=Path, help="Save report to a text file")

    args = parser.parse_args()

    if not args.roms and not args.list_file:
        # Try to auto-detect if run from common paths
        parser.print_help()
        print("\n⚠️  Please provide --roms or --list argument.\n")
        sys.exit(1)

    # Load mapping
    if not args.mapping.exists():
        print(f"❌ arcade_mapping.json not found at: {args.mapping}")
        print("   Use --mapping to specify the path manually.")
        sys.exit(1)

    print(f"📂 Loading mapping from: {args.mapping}")
    mapping = load_mapping(args.mapping)
    print(f"   → {len(mapping)} entries loaded.")

    # Load ROM collection
    if args.roms:
        if not args.roms.exists():
            print(f"❌ ROM directory not found: {args.roms}")
            sys.exit(1)
        print(f"📂 Scanning ROMs from: {args.roms}")
        rom_ids = get_rom_ids_from_dir(args.roms)
    else:
        print(f"📄 Reading ROM list from: {args.list_file}")
        rom_ids = get_rom_ids_from_file(args.list_file)

    print(f"   → {len(rom_ids)} unique ROM IDs found.")

    # Redirect output if needed
    if args.output:
        import io
        buf = io.StringIO()
        old_stdout = sys.stdout
        sys.stdout = buf

    recognized, bios_files, unrecognized = audit(rom_ids, mapping, verbose=args.verbose)

    if args.output:
        sys.stdout = old_stdout
        report = buf.getvalue()
        print(report)
        args.output.write_text(report, encoding="utf-8")
        print(f"\n💾 Report saved to: {args.output}")


if __name__ == "__main__":
    main()
