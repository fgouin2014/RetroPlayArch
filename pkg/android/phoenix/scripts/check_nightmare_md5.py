import sqlite3
import os

db_path = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'
if os.path.exists(db_path):
    conn = sqlite3.connect(db_path)
    c = conn.cursor()
    # Looking for 'Nightmare on Elm Street' (NES)
    c.execute("SELECT n.name, r.md5, g.release_year FROM roms r JOIN games g ON r.game_id = g.id JOIN names n ON g.name_id = n.id WHERE n.name LIKE '%Nightmare on Elm Street%'")
    results = c.fetchall()
    print("--- Libretro Database Entries ---")
    for r in results:
        print(f"Name: {r[0]}, MD5: {r[1]}, Year: {r[2]}")
    conn.close()
else:
    print(f"Database not found at {db_path}")

# Note: I'll also try to calculate it if the user provided the ROM in the workspace, 
# but they likely meant what the FRONTEND saw on their phone.
# I'll check last_enrichment.txt which I saw in the file list.
log_path = 'last_enrichment.txt'
if os.path.exists(log_path):
    print("\n--- Searching logs for matches ---")
    with open(log_path, 'r', encoding='utf-8', errors='ignore') as f:
        for line in f:
            if 'Nightmare on Elm Street' in line:
                print(line.strip())
