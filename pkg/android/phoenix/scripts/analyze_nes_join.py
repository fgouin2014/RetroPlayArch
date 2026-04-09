import sqlite3

db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

print("Analyzing NES Linkage...")
# NES Platform ID is 82 (from previous audit)
c.execute("SELECT r.id, g.id, r.name, g.full_name, r.serial_id, g.serial_id FROM roms r, games g WHERE r.name LIKE g.full_name || '%' AND g.platform_id = 82 LIMIT 10")
rows = c.fetchall()
for row in rows:
    print(f"Match: ROM_ID={row[0]} GAME_ID={row[3]} ROM_NAME='{row[2]}' GAME_NAME='{row[4]}' ROM_SERIAL='{row[4]}' GAME_SERIAL='{row[5]}'")

print("\nChecking if IDs ever match directly:")
c.execute("SELECT COUNT(*) FROM roms r JOIN games g ON r.id = g.id")
print(f"Direct ID matches: {c.fetchone()[0]}")

print("\nChecking if serial_ids match:")
c.execute("SELECT COUNT(*) FROM roms r JOIN games g ON r.serial_id = g.serial_id WHERE r.serial_id != ''")
print(f"Serial ID matches: {c.fetchone()[0]}")

conn.close()
