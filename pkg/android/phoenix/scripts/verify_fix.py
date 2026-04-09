import sqlite3
import os

db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
# Simulate the fuzzy mapping from RDBManager/RDBSqliteHelper
system_query = "Nintendo Entertainment System" # Resolved name
game_query = "Super Mario Bros."

conn = sqlite3.connect(db_path)
c = conn.cursor()

print(f"Testing lookup for '{game_query}' on '{system_query}'...")

# 1. Resolve Platform ID (Fuzzy)
c.execute("SELECT id FROM platforms WHERE name LIKE ? COLLATE NOCASE", (f"%{system_query}%",))
platform_res = c.fetchone()
if not platform_res:
    print("Platform NOT found!")
    exit(1)

platform_id = platform_res[0]
print(f"Platform ID: {platform_id}")

# 2. Simulate findByNameBulk logic
# Try exact and cleaned
variants = [game_query, "Super Mario Bros. (USA)"]
placeholders = ",".join(["?"] * len(variants))

# Multi-link JOIN
sql = f"""
    SELECT g.full_name, g.users, g.release_year, r.md5
    FROM roms r
    LEFT JOIN games g ON (r.serial_id = g.serial_id AND r.serial_id != '') OR (r.id = g.id)
    WHERE g.platform_id = ? AND (g.full_name IN ({placeholders}) OR g.display_name IN ({placeholders}) OR r.name IN ({placeholders}))
"""
params = [platform_id] + variants + variants + variants
c.execute(sql, params)
rows = c.fetchall()

if rows:
    for row in rows:
        print(f"MATCH FOUND: Title='{row[0]}' Players='{row[1]}' Year='{row[2]}' MD5='{row[3]}'")
else:
    print("No matches found with new JOIN logic.")

conn.close()
