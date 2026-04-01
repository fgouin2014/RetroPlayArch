import json
import collections
import os

MAJOR_BRANDS = {
    "Capcom", "Sega", "Konami", "Namco", "SNK", "Taito", "Data East", "Irem", 
    "Technos", "Atari", "Midway", "Cave", "Psikyo", "Banpresto", "Jaleco", "Visco",
    "Nintendo", "Sony", "Microsoft", "NEC", "Panasonic", "Bandai", "Williams",
    "Bally", "Gottlieb", "Exidy", "Universal", "Nichibutsu", "Toaplan", "Seibu",
    "Raizing", "Eighting", "Mitchell", "Tecmo", "Kaneko", "Sammy", "IGS", "Seta",
    "Epyx", "Nihon Bussan", "NMK", "UPL", "Valadon", "Stern", "Zaccaria", "Gaelco",
    "Comad", "Afega", "Aruze", "Video System", "Alpha Denshi", "ADK", "Hudson", "Atlus"
}

def normalize(raw):
    if not raw: return ""
    name = raw.strip()
    
    # 2. Bally Redirect
    if "Bally" in name or "Sente" in name:
        return "Midway"
        
    # 3. Delimiters
    delimiters = ["/", "(", "&", "+", ","]
    primary = name
    for d in delimiters:
        if d in primary:
            primary = primary.split(d)[0].strip()
            
    # 4. Suffixes
    suffixes = [
        "Corporation", "Corp.", "Corp", "Limited", "Co., Ltd.", "Co.,Ltd.", "Co. Ltd.", "Co Ltd", 
        ", Ltd.", "Ltd.", "Ltd", "Inc.", "Inc", "Japan", "USA", "of America"
    ]
    for s in suffixes:
        if primary.lower().endswith(s.lower()):
            primary = primary[:len(primary)-len(s)].strip().rstrip(",").strip()
            
    # 5. Major Brand Check
    for brand in MAJOR_BRANDS:
        if primary.lower() == brand.lower() or primary.lower().startswith(brand.lower()):
            return brand
            
    return primary

def analyze_others():
    json_path = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\arcade_mapping.json'
    with open(json_path, 'r', encoding='utf-8') as f:
        data = json.load(f)

    # We only care about MAME (assuming keys or some field identifies MAME)
    # Actually, the user asked for MAME specifically.
    
    normalized_counts = collections.defaultdict(int)
    raw_to_games = collections.defaultdict(list)
    
    for key, val in data.items():
        if isinstance(val, dict) and 'manufacturer' in val:
            man = val['manufacturer']
            norm = normalize(man)
            if norm not in MAJOR_BRANDS:
                 normalized_counts[norm] += 1
                 raw_to_games[norm].append(val.get('name', key))
    
    # Sort and output
    sorted_others = sorted(normalized_counts.items(), key=lambda x: x[1], reverse=True)
    
    with open('others_analysis.txt', 'w', encoding='utf-8') as out:
        out.write(f"ANALYSIS OF 'OTHER' MANUFACTURERS (NON-MAJOR)\n")
        out.write(f"{'Count':<6} | {'Manufacturer':<30} | {'Examples'}\n")
        out.write("-" * 80 + "\n")
        for man, count in sorted_others[:150]:
            examples = ", ".join(raw_to_games[man][:3])
            out.write(f"{count:<6} | {man:<30} | {examples}\n")

if __name__ == "__main__":
    analyze_others()
