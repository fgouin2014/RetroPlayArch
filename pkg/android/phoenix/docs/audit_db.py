import json

ARCADE_JSON = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\arcade_mapping.json'

def audit():
    with open(ARCADE_JSON, 'r', encoding='utf-8') as f:
        db = json.load(f)

    zero_buttons = []
    zero_players = []
    
    for rom, entry in db.items():
        if entry.get('count', 0) == 0:
            zero_buttons.append(rom)
        if entry.get('players', 0) == 0:
            zero_players.append(rom)

    print(f"Total entries: {len(db)}")
    print(f"Entries with 0 buttons: {len(zero_buttons)}")
    print(f"Entries with 0 players: {len(zero_players)}")
    
    if zero_buttons:
        print("\nFirst 20 games with 0 buttons:")
        print(", ".join(zero_buttons[:20]))
        
    if zero_players:
        print("\nFirst 20 games with 0 players:")
        print(", ".join(zero_players[:20]))

if __name__ == "__main__":
    audit()
