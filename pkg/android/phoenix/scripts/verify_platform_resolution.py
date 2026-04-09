import sqlite3

db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
# Simulate the aggressive platform resolution logic
prefixes = [
    "Nintendo - ", "Sega - ", "Sony - ", "NEC - ", "SNK - ", "Atari - ", 
    "Commodore - ", "Microsoft - ", "Bandai - ", "Panasonic - ", 
    "Amstrad - ", "Sinclair - ", "The 3DO Company - "
]

def resolve_platform(system_name):
    clean_name = system_name
    for prefix in prefixes:
        if clean_name.lower().startswith(prefix.lower()):
            clean_name = clean_name[len(prefix):].strip()
            break
            
    # Hardcoded logic match
    if "PC Engine" in clean_name and "TurboGrafx" in clean_name:
        mapping = "PC Engine - TurboGrafx 16"
    elif "Mega Drive" in clean_name or "Genesis" in clean_name:
        mapping = "Mega Drive - Genesis"
    elif "Master System" in clean_name:
        mapping = "Master System - Mark III"
    else:
        mapping = clean_name
        
    return mapping

test_cases = [
    "Sega - Master System - Mark III",
    "Nintendo - Nintendo Entertainment System",
    "Sony - PlayStation",
    "NEC - PC Engine - TurboGrafx 16",
    "Amstrad - CPC",
    "Favoris", # Should fail to find a direct mapping, but we test the resolution
]

conn = sqlite3.connect(db_path)
c = conn.cursor()

print("--- Testing Platform Resolution Logic ---")
for tc in test_cases:
    resolved = resolve_platform(tc)
    print(f"Input: '{tc}' -> Resolved: '{resolved}'")
    
    # Precise match
    c.execute("SELECT id, name FROM platforms WHERE name = ?", (resolved,))
    res = c.fetchone()
    if res:
        print(f"  FOUND Precise: ID={res[0]} Name='{res[1]}'")
    else:
        # Fuzzy match
        c.execute("SELECT id, name FROM platforms WHERE name LIKE ?", (f"%{resolved}%",))
        res = c.fetchone()
        if res:
            print(f"  FOUND Fuzzy: ID={res[0]} Name='{res[1]}'")
        else:
            print("  NOT FOUND in DB")

conn.close()
