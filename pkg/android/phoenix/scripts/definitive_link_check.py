import sqlite3
db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

# Find a ROM that has a Serial
c.execute("SELECT id, name, serial_id FROM roms WHERE serial_id IS NOT NULL AND serial_id != '' LIMIT 10")
roms_with_serial = c.fetchall()
print("ROMS WITH SERIAL:")
for r in roms_with_serial:
    rid, rname, rserial = r
    # Find matching game by Serial
    c.execute("SELECT id, full_name, serial_id FROM games WHERE serial_id = ?", (rserial,))
    game = c.fetchone()
    print(f"  ROM: {rname} (id={rid}, s={rserial}) -> GAME: {game}")

# Find a ROM that has NO Serial
c.execute("SELECT id, name, serial_id FROM roms WHERE (serial_id IS NULL OR serial_id = '') LIMIT 10")
roms_no_serial = c.fetchall()
print("\nROMS WITHOUT SERIAL:")
for r in roms_no_serial:
    rid, rname, rserial = r
    # Find matching game by Name
    c.execute("SELECT id, full_name, serial_id FROM games WHERE full_name = ?", (rname,))
    game = c.fetchone()
    print(f"  ROM: {rname} (id={rid}) -> GAME: {game}")

conn.close()
