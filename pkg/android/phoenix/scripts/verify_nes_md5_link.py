import sqlite3
import os

db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
# MD5 for Super Mario Bros. (USA) from a common RDB
# Note: Libretro MD5s are often stored as lowercase.
mario_md5 = "D445F69837549444EC0058EC0506C050".lower()

conn = sqlite3.connect(db_path)
c = conn.cursor()

print(f"Testing MD5 Lookup for '{mario_md5}'...")

# 1. Simulate findByMd5 logic
sql = """
    SELECT g.full_name, g.users, g.release_year, r.name, r.md5
    FROM roms r
    LEFT JOIN games g ON (r.serial_id = g.serial_id AND r.serial_id IS NOT NULL AND r.serial_id != '')
                      OR (r.name = g.full_name)
                      OR (r.name = g.display_name)
    WHERE r.md5 = ? OR r.md5 = ?
"""
# Test both upper and lower just in case
c.execute(sql, (mario_md5, mario_md5.upper()))
rows = c.fetchall()

if rows:
    for row in rows:
        print(f"MATCH FOUND: RomName='{row[3]}' GameTitle='{row[0]}' Players='{row[1]}' Year='{row[2]}'")
        if row[0] is None:
            print("  WARNING: Game metadata NOT linked (NULL 'games' columns)!")
else:
    print("NO MATCH found in 'roms' table for this MD5.")

# Secondary test: Any NES ROM
c.execute("SELECT name, md5, id FROM roms WHERE name LIKE 'Super Mario Bros. %' LIMIT 3")
rom_samples = c.fetchall()
for rs in rom_samples:
    print(f"\nChecking ROM sample: {rs[0]} (MD5: {rs[1]})")
    c.execute(sql, (rs[1].lower(), rs[1].upper()))
    res = c.fetchall()
    for row in res:
         print(f"  Result: GameTitle='{row[0]}' Players='{row[1]}' Year='{row[2]}'")

conn.close()
