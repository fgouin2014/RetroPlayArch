import sqlite3
import os

db_path = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

# 1. Check for 'A Nightmare on Elm Street' specifically in both tables
print("--- Targeted Search: Nightmare on Elm Street ---")
search = "%Nightmare on Elm Street%"

print("\n[roms]")
c.execute("SELECT * FROM roms WHERE name LIKE ?", (search,))
rom_rows = c.fetchall()
for r in rom_rows: print(r)

print("\n[games]")
c.execute("SELECT * FROM games WHERE display_name LIKE ?", (search,))
game_rows = c.fetchall()
for g in game_rows: print(g)

# 2. Check for common IDs or Serials
if rom_rows and game_rows:
    print("\n--- Potential Link Analysis ---")
    r0 = rom_rows[0]
    g0 = game_rows[0]
    print(f"ROM ID: {r0[0]}, Serial: {r0[1]}, Name: {r0[2]}")
    # GAMES: ['id', 'serial_id', 'developer_id', 'publisher_id', 'rating_id', 'users', 'release_year', 'display_name', 'full_name', 'description', 'genre_id']
    print(f"GAME ID: {g0[0]}, Serial: {g0[1]}, DisplayName: {g0[7]}")
    
    if r0[0] == g0[0]:
        print("MATCH FOUND: Joined by ID")
    if r0[1] == g0[1] and r0[1]:
        print("MATCH FOUND: Joined by Serial")
    if r0[2] == g0[8]: # full_name
        print("MATCH FOUND: Joined by Full Name")

# 3. Check table schema for hidden links (Foreign Keys)
print("\n--- Foreign Keys ---")
c.execute("PRAGMA foreign_key_list(roms)")
print("roms FKs:", c.fetchall())
c.execute("PRAGMA foreign_key_list(games)")
print("games FKs:", c.fetchall())

conn.close()
