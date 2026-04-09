import sqlite3

# Test explicitly on the V2 file which is now the active file in the app
db_path = r'pkg/android/phoenix/assets/database/libretrodb_v2.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

# Simulation of MD5 for "Nightmare on Elm Street, A (USA).zip"
# MD5: D7A2695E6F69D0F04D6D63E0B599C614
search_md5 = "D7A2695E6F69D0F04D6D63E0B599C614"

print(f"--- Verification libretrodb_v2 (MD5: {search_md5}) ---")
try:
    c.execute("SELECT name, display_name, release_year, developer, publisher FROM games_v2 WHERE md5 = ? OR md5 = ? LIMIT 1", (search_md5.upper(), search_md5.lower()))
    row = c.fetchone()

    if row:
        print("SUCCESS! Game Identified in v2.0 Database.")
        print(f"Internal Name: {row[0]}")
        print(f"Display Name: {row[1]}")
        print(f"Year: {row[2]}")
        print(f"Dev: {row[3]}")
    else:
        print("MD5 not found in v2.0. Checking table structure...")
        c.execute("PRAGMA table_info(games_v2)")
        for col in c.fetchall():
            print(f"Column: {col[1]} (type: {col[2]})")
            
except Exception as e:
    print(f"SQL Error: {e}")

conn.close()
