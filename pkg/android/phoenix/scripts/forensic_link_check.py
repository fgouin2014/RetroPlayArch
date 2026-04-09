import sqlite3
db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

# 1. Find a ROM with an MD5
c.execute("SELECT id, name, md5, serial_id FROM roms WHERE md5 != '' AND name LIKE '%Super Mario Bros.%' LIMIT 5")
rom_matches = c.fetchall()
print("ROM SAMPLE:", rom_matches)

for r in rom_matches:
    rid, rname, rmd5, rserial = r
    print(f"\nROM: {rname} (MD5: {rmd5}, ID: {rid})")
    
    # 2. Find the GAME with the SAME NAME or ID
    c.execute("SELECT id, full_name, serial_id FROM games WHERE full_name = ? OR id = ?", (rname, rid))
    game_matches = c.fetchall()
    print(f"  Game Matches by Name/ID: {game_matches}")
    
    # 3. If no match, try to find the game by searching for parts of the name
    if not game_matches:
        search_name = rname.split(' (')[0]
        c.execute("SELECT id, full_name, serial_id FROM games WHERE full_name LIKE ? LIMIT 5", (f"%{search_name}%",))
        fuzzies = c.fetchall()
        print(f"  Fuzzy Game Matches: {len(fuzzies)}")
        for f in fuzzies:
            print(f"    G-ID: {f[0]} | G-Name: {f[1]}")

conn.close()
