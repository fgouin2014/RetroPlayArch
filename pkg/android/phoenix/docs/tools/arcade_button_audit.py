import xml.etree.ElementTree as ET
import json
import os
import re

# Paths
CONTROLS_XML = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\controls.xml'
PLAYLISTS_DIR = r'c:\androidProject\RetroPlayArch\pulled_playlists\playlists'
OUTPUT_JSON = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\arcade_mapping.json'

def parse_controls_xml(xml_path):
    if not os.path.exists(xml_path):
        print(f"Error: {xml_path} not found.")
        return {}

    print(f"Parsing {xml_path}...")
    try:
        tree = ET.parse(xml_path)
        root = tree.getroot()
    except Exception as e:
        print(f"Error parsing controls.xml: {e}")
        return {}
    
    mapping = {}
    
    # Iterate over games
    for game in root.findall('.//game'):
        rom = game.get('romname')
        if not rom: continue
        
        # numPlayers attribute on <game>
        num_players = 0
        try:
            val = game.get('numPlayers')
            if val: num_players = int(val)
        except:
            pass
            
        # We focus on Player 1 for the default arcade layout
        p1 = game.find("./player[@number='1']")
        
        if p1 is not None:
            buttons = {}
            labels_tag = p1.find('labels')
            if labels_tag is not None:
                for label in labels_tag.findall('label'):
                    name = label.get('name') # e.g. P1_BUTTON1
                    value = label.get('value')
                    if name and name.startswith('P1_BUTTON'):
                        btn_num = name.replace('P1_BUTTON', '')
                        buttons[btn_num] = value

            # Try to get numButtons from attribute
            num_buttons = 0
            try:
                val = p1.get('numButtons')
                if val: num_buttons = int(val)
            except:
                pass
                
            # FALLBACK: If num_buttons is 0 but we have labels, count the unique functional labels
            if num_buttons == 0 and buttons:
                num_buttons = len(buttons)

            # Standard defaults
            buttons['start'] = "P1 Start"
            buttons['coin'] = "Coin"
            
            mapping[rom] = {
                "count": num_buttons,
                "players": num_players,
                "buttons": buttons,
                "name": game.get('gamename')
            }
        
    return mapping

def scan_arcade_playlists(mapping):
    arcade_roms = set()
    
    if not os.path.exists(PLAYLISTS_DIR):
        print(f"Warning: {PLAYLISTS_DIR} not found. Scanning rom names from XML only.")
        return list(mapping.keys())

    # Expanded Arcade keywords
    arcade_patterns = [
        'MAME', 'Arcade', 'FBNeo', 'Capcom', 'Neogeo', 'Taito', 'Technos', 
        'PGM', 'Psikyo', 'Sega', 'Namco', 'Konami', 'Data East', 'Irem', 'Midway'
    ]
    
    excluded_patterns = ['Nintendo Entertainment System', 'Super Nintendo', 'Game Gear', 'Master System', 'Mega Drive', 'Genesis', 'PlayStation']

    for root, dirs, files in os.walk(PLAYLISTS_DIR):
        for file in files:
            if not file.endswith('.lpl'): continue
            
            is_arcade = any(p.lower() in file.lower() for p in arcade_patterns)
            is_excluded = any(p.lower() in file.lower() for p in excluded_patterns)
            
            if is_arcade and not is_excluded:
                try:
                    with open(os.path.join(root, file), 'r', encoding='utf-8') as f:
                        data = json.load(f)
                        for item in data.get('items', []):
                            path = item.get('path', '')
                            rom_match = re.search(r'([^/\\]+)\.(zip|7z|rar)$', path, re.I)
                            if rom_match:
                                arcade_roms.add(rom_match.group(1).lower())
                            else:
                                rom_name = os.path.splitext(os.path.basename(path))[0].lower()
                                arcade_roms.add(rom_name)
                except Exception as e:
                    print(f"Error reading {file}: {e}")
                    
    return sorted(list(arcade_roms))

# Parent-Clone Metadata Paths
MAME_XML_2003 = r'c:\androidProject\RetroPlayArch\libretro-database\metadat\mame\MAME 2003-Plus XML.xml'
MAME_XML_2016 = r'c:\androidProject\RetroPlayArch\libretro-database\metadat\mame\MAME 2016 XML (Arcade Only).xml'

def build_metadata_maps():
    """Builds parent-clone map AND fallback metadata (players, name)."""
    parent_map = {}
    metadata_fallback = {}
    sources = [MAME_XML_2003, MAME_XML_2016]
    
    for source in sources:
        if not os.path.exists(source):
            continue

        print(f"Parsing Metadata from {os.path.basename(source)}...")
        try:
            tree = ET.parse(source)
            root = tree.getroot()
            for game in root.findall('game'):
                name = game.get('name')
                cloneof = game.get('cloneof')
                if cloneof and name not in parent_map:
                    parent_map[name] = cloneof
                
                # Extract meta fallbacks
                if name not in metadata_fallback:
                    description = game.findtext('description')
                    input_tag = game.find('input')
                    players = 0
                    if input_tag is not None:
                        try:
                            players = int(input_tag.get('players', 0))
                        except: pass
                    
                    metadata_fallback[name] = {
                        "name": description,
                        "players": players
                    }
        except Exception as e:
            print(f"Error parsing XML: {e}")
    
    return parent_map, metadata_fallback

def find_best_match(rom, xml_data, parent_map, metadata_fallback):
    """Multi-stage matching with metadata fallback enrichment."""
    match = None
    match_type = None

    # 1. Exact match
    if rom in xml_data:
        match = xml_data[rom].copy()
        match_type = "exact"
        
    # 2. Parent-Clone match
    elif rom in parent_map:
        parent = parent_map[rom]
        if parent in xml_data:
            match = xml_data[parent].copy()
            match_type = "parent_map"

    # 3. Clean Name match
    if not match:
        clean_rom = rom.replace('_', '').replace('-', '')
        if clean_rom in xml_data:
            match = xml_data[clean_rom].copy()
            match_type = "clean_name"

    # 4. Heuristic stripping
    if not match:
        temp_rom = rom
        while len(temp_rom) > 3:
            temp_rom = temp_rom[:-1]
            if temp_rom in xml_data:
                match = xml_data[temp_rom].copy()
                match_type = "heuristic"
                break

    # ENRICHMENT: If match found, check for missing fields
    if match:
        # If players is 0, try fallback map
        if match.get('players') == 0 and rom in metadata_fallback:
            match['players'] = metadata_fallback[rom]['players']
        
        # If name is missing, try fallback map
        if not match.get('name') and rom in metadata_fallback:
            match['name'] = metadata_fallback[rom]['name']
            
    return match, match_type

def run_audit():
    xml_data = parse_controls_xml(CONTROLS_XML)
    parent_map, metadata_fallback = build_metadata_maps()
    
    print("Scanning playlists for Arcade ROMs...")
    arcade_roms = scan_arcade_playlists(xml_data)
    
    final_output = {}
    stats = {"exact": 0, "parent_map": 0, "clean_name": 0, "heuristic": 0}
    missing = []
    
    for rom in arcade_roms:
        match, match_type = find_best_match(rom, xml_data, parent_map, metadata_fallback)
        if match:
            final_output[rom] = match
            stats[match_type] += 1
        else:
            missing.append(rom)
            
    print(f"\nFinal Audit Stats:")
    print(f" - Exact Matches:        {stats['exact']}")
    print(f" - Parent-Clone Matches: {stats['parent_map']}")
    print(f" - Clean Name Matches:   {stats['clean_name']}")
    print(f" - Heuristic Matches:    {stats['heuristic']}")
    print(f" - Total Matches:        {len(final_output)}")
    print(f" - Missing in XML:       {len(missing)}")
    
    with open(OUTPUT_JSON, 'w', encoding='utf-8') as f:
        json.dump(final_output, f, indent=2)
        
    print(f"\nMetadata saved to {OUTPUT_JSON}")
    
    # Save a missing report
    report_path = OUTPUT_JSON.replace('.json', '_missing.txt')
    with open(report_path, 'w', encoding='utf-8') as f:
        f.write("\n".join(missing))
    print(f"Missing ROMs report saved to {report_path}")

if __name__ == "__main__":
    run_audit()
