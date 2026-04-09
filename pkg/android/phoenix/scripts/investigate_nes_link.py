import sqlite3
db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

# Find NES Mario
c.execute("SELECT id, serial_id, full_name FROM games WHERE platform_id = 82 AND full_name LIKE 'Super Mario Bros. %' LIMIT 5")
games = c.fetchall()
print("NES MARIO GAMES:", games)

for g in games:
    gid, gserial, gname = g
    print(f"\nChecking links for Game: {gname} (ID: {gid}, Serial: {gserial})")
    
    # 1. Try link by ID
    c.execute("SELECT name, md5, serial_id FROM roms WHERE id = ?", (gid,))
    res_id = c.fetchall()
    print(f"  Matches by ID: {len(res_id)}")
    
    # 2. Try link by Serial
    if gserial:
        c.execute("SELECT name, md5, serial_id FROM roms WHERE serial_id = ?", (gserial,))
        res_serial = c.fetchall()
        print(f"  Matches by Serial: {len(res_serial)}")
        if res_serial: print(f"    Sample: {res_serial[0][0]}")
    else:
        print("  Serial is NULL, cannot link by serial.")

    # 3. Try fuzzy link by Name (last resort to find if there is ANY link)
    c.execute("SELECT id, name, serial_id FROM roms WHERE name LIKE ? LIMIT 3", (f"%{gname.split(' (')[0]}%",))
    res_name = c.fetchall()
    print(f"  Fuzzy Name Matches in ROMS: {len(res_name)}")
    for r in res_name:
        print(f"    ROM: {r[1]} (id={r[0]}, serial={r[2]})")

conn.close()
