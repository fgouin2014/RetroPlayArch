import sqlite3

db_path = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

# Simulation of MD5 for "Nightmare on Elm Street, A (USA).zip"
# Based on previous get_rom_md5.py check: D7A2695E6F69D0F04D6D63E0B599C6145A614D62
# (Note: Standard NES MD5s are usually 32 chars, I'll check both variants)
search_md5 = "D7A2695E6F69D0F04D6D63E0B599C6145A614D62"

print(f"--- Final Verification: Nightmware on Elm Street (MD5: {search_md5}) ---")
c.execute("SELECT * FROM games_v2 WHERE md5 = ? OR md5 = ? LIMIT 1", (search_md5.upper(), search_md5.lower()))
row = c.fetchone()

if row:
    # Columns in games_v2: 0:id, 1:md5, 2:serial_id, 3:name, 4:display_name, 5:platform_id, 6:platform_name, 7:developer, 8:publisher, 9:year, 10:genre, 11:players, 12:region, 13:desc
    print("SUCCESS! Game Identified in v2.0 Database.")
    print(f"Name: {row[4]}")
    print(f"Platform: {row[6]}")
    print(f"Developer: {row[7]}")
    print(f"Publisher: {row[8]}")
    print(f"Year: {row[9]}")
    print(f"Genre: {row[10]}")
    print(f"Players: {row[11]}")
else:
    # Fallback to search by name to see if it exists but MD5 different
    print("MD5 not matched. Searching by name fallback...")
    c.execute("SELECT * FROM games_v2 WHERE name LIKE '%Nightmare on Elm Street%' LIMIT 1")
    row = c.fetchone()
    if row:
        print(f"FOUND by Name: {row[3]} (Stored MD5: {row[1]})")
    else:
        print("Not found by name either.")

conn.close()
