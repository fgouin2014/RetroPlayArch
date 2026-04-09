import sqlite3
import os

db_path = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

def get_schema(table_name):
    c.execute(f"PRAGMA table_info({table_name})")
    return [col[1] for col in c.fetchall()]

print("--- SCHEMA AUDIT ---")
print(f"ROMS: {get_schema('roms')}")
print(f"GAMES: {get_schema('games')}")
print(f"PLATFORMS: {get_schema('platforms')}")

# Find any table that might be a join table
c.execute("SELECT name FROM sqlite_master WHERE type='table'")
tables = [t[0] for t in c.fetchall()]
print(f"\nALL TABLES: {tables}")

# Check content of a 'Nightmare' game to see what's in the columns
print("\n--- Nightmare Game Row ---")
c.execute("SELECT * FROM games WHERE full_name LIKE '%Nightmare on Elm Street%' OR display_name LIKE '%Nightmare on Elm Street%' LIMIT 1")
row = c.fetchone()
if row:
    cols = get_schema('games')
    for i, val in enumerate(row):
        print(f"{cols[i]}: {val}")
else:
    print("Game not found.")

conn.close()
