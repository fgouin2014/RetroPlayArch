import re

def audit_roms(filename):
    with open(filename, 'r', encoding='utf-8', errors='ignore') as f:
        lines = f.readlines()

    current_dir = None
    dirs_with_roms = {}
    dirs_without_roms = {}
    
    # Common ROM extensions
    rom_extensions = {'.zip', '.7z', '.bin', '.cue', '.iso', '.nes', '.sfc', '.smc', '.gba', '.gb', '.gbc', '.n64', '.z64', '.nds', '.chd', '.pbp', '.rp2', '.img', '.lha', '.m3u'}
    
    for line in lines:
        line = line.strip()
        if line.endswith(':'):
            current_dir = line[:-1]
            # Only track top-level system dirs for the main audit
            if current_dir.startswith('/storage/emulated/0/GameLibrary-Data_/roms/'):
                parts = current_dir.split('/')
                # Depth 6 is e.g. /storage/emulated/0/GameLibrary-Data_/roms/snes
                if len(parts) == 7:
                    system = parts[-1]
                    if system not in dirs_with_roms:
                        dirs_with_roms[system] = []
                        dirs_without_roms[system] = []
        elif current_dir and line:
            # Check if line looks like a file with a ROM extension
            ext = '.' + line.split('.')[-1].lower() if '.' in line else ''
            if ext in rom_extensions:
                parts = current_dir.split('/')
                if len(parts) >= 7:
                    system = parts[6]
                    if system in dirs_with_roms:
                        dirs_with_roms[system].append(line)
            else:
                # If it's a file but not a ROM, we don't necessarily care,
                # but we want to know if a dir has ONLY non-ROM files.
                pass

    print("# ROM Audit Report")
    print("\n## Directories with ROMs")
    for system, roms in sorted(dirs_with_roms.items()):
        if roms:
            print(f"- **{system}**: {len(roms)} ROMs detected (e.g., {roms[0]})")
    
    print("\n## Empty or Non-ROM Directories")
    for system, roms in sorted(dirs_with_roms.items()):
        if not roms:
            print(f"- **{system}**: No ROMs found (only subdirs or non-game files)")

if __name__ == "__main__":
    audit_roms('rom_audit.txt')
