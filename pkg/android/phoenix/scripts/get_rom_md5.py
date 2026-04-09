import sqlite3
import os

db_path = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'
if not os.path.exists(db_path):
    print("Database not found!")
    exit(1)

conn = sqlite3.connect(db_path)
c = conn.cursor()

# Query for the specific game
search = "%Nightmare on Elm Street%"
c.execute("SELECT name, md5 FROM roms WHERE name LIKE ?", (search,))
rows = c.fetchall()

print("--- Matches found in libretrodb.sqlite ---")
if not rows:
    print("No matches found.")
else:
    for row in rows:
        print(f"Name: {row[0]}")
        print(f"MD5: {row[1]}")
        print("-" * 20)

conn.close()
