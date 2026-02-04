import json
import xml.etree.ElementTree as ET
import os

ARCADE_JSON = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\arcade_mapping.json'
CONTROLS_XML = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\controls.xml'
LISTINFO_XML = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\ListInfo.xml'
OUTPUT_JSON = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\arcade_mapping_updated.json'

def parse_controls():
    print("Parsing controls.xml...")
    controls_data = {}
    try:
        tree = ET.parse(CONTROLS_XML)
        root = tree.getroot()
        for game in root.findall('game'):
            rom = game.get('romname')
            players = game.get('numPlayers')
            p1 = game.find("player[@number='1']")
            buttons = {}
            if p1 is not None:
                labels = p1.find('labels')
                if labels is not None:
                    for label in labels.findall('label'):
                        name = label.get('name')
                        value = label.get('value')
                        if name.startswith('P1_BUTTON'):
                            btn_idx = name.replace('P1_BUTTON', '')
                            buttons[btn_idx] = value
            controls_data[rom] = {
                'players': int(players) if players and players.isdigit() else 0,
                'buttons': buttons
            }
    except Exception as e:
        print(f"Error parsing controls.xml: {e}")
    return controls_data

def parse_listinfo():
    print("Parsing ListInfo.xml (Large file)... Discovering ALL games with full rich metadata.")
    listinfo_data = {}
    clones_map = {}
    
    try:
        context = ET.iterparse(LISTINFO_XML, events=('end',))
        for event, elem in context:
            if elem.tag == 'game':
                rom = elem.get('name')
                parent = elem.get('cloneof')
                if parent:
                    clones_map[rom] = parent
                
                desc_elem = elem.find('description')
                year_elem = elem.find('year')
                manuf_elem = elem.find('manufacturer')
                display_elem = elem.find('display')
                input_elem = elem.find('input')
                
                info = {
                    'description': desc_elem.text if desc_elem is not None else None,
                    'year': year_elem.text if year_elem is not None else "Unknown",
                    'manufacturer': manuf_elem.text if manuf_elem is not None else "Unknown",
                    'players': 0,
                    'buttons_count': 0,
                    'orientation': "Horizontal",
                    'resolution': "Unknown",
                    'control_types': []
                }
                
                if display_elem is not None:
                    rotate = display_elem.get('rotate')
                    info['orientation'] = "Vertical" if rotate in ["90", "270"] else "Horizontal"
                    w, h = display_elem.get('width'), display_elem.get('height')
                    if w and h:
                        info['resolution'] = f"{w}x{h}"

                if input_elem is not None:
                    players = input_elem.get('players')
                    buttons = input_elem.get('buttons')
                    info['players'] = int(players) if players and players.isdigit() else 0
                    info['buttons_count'] = int(buttons) if buttons and buttons.isdigit() else 0
                    info['control_types'] = list(set([c.get('type') for c in input_elem.findall('control')]))
                
                listinfo_data[rom] = info
                elem.clear()
    except Exception as e:
        print(f"Error: {e}")
    return listinfo_data, clones_map

def main():
    controls_map = parse_controls()
    listinfo_map, clones_map = parse_listinfo()
    
    final_db = {}
    if os.path.exists(ARCADE_JSON):
        with open(ARCADE_JSON, 'r', encoding='utf-8') as f:
            final_db = json.load(f)

    print("Building final rich mapping...")
    for rom in listinfo_map.keys():
        if rom not in final_db:
             final_db[rom] = {'buttons': {"start": "P1 Start", "coin": "Coin"}}

        entry = final_db[rom]
        source_rom = rom
        if rom not in listinfo_map and rom in clones_map:
            source_rom = clones_map[rom]
        
        m_info = listinfo_map.get(source_rom, {})
        
        # Metadata Waterfall
        entry['name'] = entry.get('name') or m_info.get('description') or rom
        if entry['name'] == "null": entry['name'] = m_info.get('description') or rom
        
        entry['year'] = m_info.get('year', "Unknown")
        entry['manufacturer'] = m_info.get('manufacturer', "Unknown")
        entry['orientation'] = m_info.get('orientation', "Horizontal")
        entry['resolution'] = m_info.get('resolution', "Unknown")
        entry['control_type'] = m_info.get('control_types', [])

        # Technical Data
        mame_players = m_info.get('players', 0)
        if mame_players == 0 and source_rom in controls_map:
            mame_players = controls_map[source_rom]['players']
        entry['players'] = mame_players if mame_players > 0 else 2

        mame_buttons = m_info.get('buttons_count', 0)
        if mame_buttons > 0:
            entry['count'] = mame_buttons
        
        # Cave Logic
        cave_prefixes = ['ddp', 'esp', 'mmp', 'pink', 'death', 'guwange', 'ketsui', 'muchi', 'dodon', 'donpachi', 'agalleta']
        is_cave = any(rom.startswith(p) for p in cave_prefixes)
        if is_cave and entry.get('count', 0) <= 0:
            entry['count'] = 2

        # Labels
        labels = controls_map.get(source_rom, {}).get('buttons', {})
        if not labels and rom in clones_map:
            labels = controls_map.get(clones_map[rom], {}).get('buttons', {})

        new_buttons = {}
        new_buttons['start'] = entry['buttons'].get('start', "P1 Start")
        new_buttons['coin'] = entry['buttons'].get('coin', "Coin")
        
        target_count = entry.get('count', 0)
        for i in range(1, target_count + 1):
            idx = str(i)
            if idx in labels:
                new_buttons[idx] = labels[idx]
            else:
                current_label = entry['buttons'].get(idx)
                if current_label:
                    new_buttons[idx] = current_label
                else:
                    if is_cave:
                        if idx == "1": new_buttons[idx] = "Shot"
                        elif idx == "2": new_buttons[idx] = "Bomb"
                        elif idx == "3": new_buttons[idx] = "Special"
                        else: new_buttons[idx] = f"Button {i}"
                    else:
                        new_buttons[idx] = f"Button {i}"
        entry['buttons'] = new_buttons

    with open(OUTPUT_JSON, 'w', encoding='utf-8') as f:
        json.dump(final_db, f, indent=2)
    
    print(f"Done! 100% Rich Mapping generated. Saved to {OUTPUT_JSON}")

if __name__ == "__main__":
    main()
