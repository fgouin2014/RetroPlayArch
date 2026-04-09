import sqlite3

db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

print("--- Database Internal Check ---")
c.execute("SELECT md5, typeof(md5) FROM roms WHERE md5 != '' LIMIT 3")
rows = c.fetchall()
for row in rows:
    print(f"MD5 Sample: '{row[0]}' (Type: {row[1]})")

print("\n--- Platform Name Matching ---")
# Systems expected by Phoenix
systems = ["Nintendo Entertainment System", "Super Nintendo Entertainment System", "PlayStation"]
for s in systems:
    c.execute("SELECT id FROM platforms WHERE name = ?", (s,))
    res = c.fetchone()
    if res:
        print(f"System '{s}' -> ID {res[0]}")
    else:
        print(f"System '{s}' -> NOT FOUND")

print("\n--- Sample Join Check (NES) ---")
# Join NES games and ROMs
c.execute("""
    SELECT r.name, g.full_name, g.users, g.release_year 
    FROM roms r 
    INNER JOIN games g ON r.id = g.id 
    WHERE g.platform_id = 82 AND g.users IS NOT NULL 
    LIMIT 3
""")
rows = c.fetchall()
for row in rows:
    print(f"Joined Match: ROM='{row[0]}' Game='{row[1]}' Users={row[2]} Year={row[3]}")

conn.close()
