import json

ARCADE_JSON = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\arcade_mapping.json'

def inspect(roms):
    with open(ARCADE_JSON, 'r', encoding='utf-8') as f:
        db = json.load(f)
    
    for rom in roms:
        if rom in db:
            print(f"\nROM: {rom}")
            print(json.dumps(db[rom], indent=2))
        else:
            print(f"\nROM: {rom} NOT FOUND")

if __name__ == "__main__":
    import sys
    roms = sys.argv[1:] if len(sys.argv) > 1 else ['bubbles', 'bwidow', 'angelkds']
    inspect(roms)
