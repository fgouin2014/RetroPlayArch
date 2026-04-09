import sqlite3
db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

print("--- ROMS (ID, SERIAL, NAME, MD5) ---")
c.execute("SELECT * FROM roms LIMIT 3")
for r in c.fetchall(): print(r)

print("\n--- GAMES (ID, SERIAL, ...) ---")
c.execute("SELECT * FROM games LIMIT 3")
for g in c.fetchall(): print(g)

print("\n--- TEST JOIN ON MARIO ---")
c.execute("SELECT r.id, r.serial_id, g.id, g.serial_id, g.full_name FROM roms r JOIN games g ON r.id = g.id WHERE g.full_name LIKE '%Super Mario Bros.%' LIMIT 2")
for m in c.fetchall(): print(m)

print("\n--- TEST JOIN ON SERIAL ---")
c.execute("SELECT r.id, r.serial_id, g.id, g.serial_id, g.full_name FROM roms r JOIN games g ON r.serial_id = g.serial_id WHERE g.full_name LIKE '%Super Mario Bros.%' AND r.serial_id != '' LIMIT 2")
for m in c.fetchall(): print(m)

conn.close()
