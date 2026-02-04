import xml.etree.ElementTree as ET
import sys

LISTINFO_XML = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\ListInfo.xml'

def search_roms(rom_list):
    print(f"Searching for {len(rom_list)} ROMs in ListInfo.xml...")
    found = {}
    try:
        context = ET.iterparse(LISTINFO_XML, events=('end',))
        for event, elem in context:
            if elem.tag == 'game':
                name = elem.get('name')
                if name in rom_list:
                    desc = elem.find('description')
                    input_elem = elem.find('input')
                    
                    data = {
                        'description': desc.text if desc is not None else "Unknown",
                        'players': input_elem.get('players') if input_elem is not None else "0",
                        'buttons': input_elem.get('buttons') if input_elem is not None else "0",
                        'controls': [c.get('type') for c in input_elem.findall('control')] if input_elem is not None else []
                    }
                    found[name] = data
                elem.clear()
    except Exception as e:
        print(f"Error: {e}")
    return found

if __name__ == "__main__":
    roms = sys.argv[1:] if len(sys.argv) > 1 else ['bubbles', 'bwidow', 'angelkds', 'barrier', 'beezer', 'bking']
    results = search_roms(roms)
    for rom, data in results.items():
        print(f"\nROM: {rom}")
        print(f"  Desc: {data['description']}")
        print(f"  Players: {data['players']}")
        print(f"  Buttons: {data['buttons']}")
        print(f"  Controls: {', '.join(data['controls'])}")
