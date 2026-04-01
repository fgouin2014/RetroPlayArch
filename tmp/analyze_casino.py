import json
import collections
import os

CASINO_MANUFACTURERS = {
    "Amcoe", "Merit", "BFM", "Igrosoft", "Cal Omega", "Greyhound Electronics", 
    "Aristocrat", "Barcrest", "JPM", "Bwb", "Status Games", "Omega System",
    "Funworld", "Tab Austria", "Coinmaster", "Electronic Projects", "American Alpha"
}

CASINO_KEYWORDS = ["Poker", "Slot", "Skill", "Cherry", "Bonus", "Bet", "Joker", "Card", "Gambling", "Winner", "Bingo"]

def analyze_casino():
    json_path = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\arcade_mapping.json'
    with open(json_path, 'r', encoding='utf-8') as f:
        data = json.load(f)

    total_casino = 0
    raw_to_games = collections.defaultdict(list)
    
    for key, val in data.items():
        if isinstance(val, dict):
            man = str(val.get('manufacturer', "") or "")
            name = str(val.get('name', key) or "")
            
            is_casino = False
            # Check manufacturer
            for cm in CASINO_MANUFACTURERS:
                if cm.lower() in man.lower():
                    is_casino = True
                    break
            
            # Check name keywords
            if not is_casino:
                for kw in CASINO_KEYWORDS:
                    if kw.lower() in name.lower():
                        is_casino = True
                        break
            
            if is_casino:
                total_casino += 1
                raw_to_games[man].append(name)
    
    print(f"Total 'Casino' games found: {total_casino}")
    # Print sample
    sorted_mans = sorted(raw_to_games.items(), key=lambda x: len(x[1]), reverse=True)
    for man, games in sorted_mans[:20]:
        print(f" - {man}: {len(games)} games")

if __name__ == "__main__":
    analyze_casino()
