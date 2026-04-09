import sqlite3

db_path = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

# Get all columns from roms and games
c.execute("PRAGMA table_info(roms)")
rom_cols = [col[1] for col in c.fetchall()]
c.execute("PRAGMA table_info(games)")
game_cols = [col[1] for col in c.fetchall()]

print(f"ROM columns: {rom_cols}")
print(f"Game columns: {game_cols}")

# Search for the specific game
query = """
SELECT g.display_name, r.md5, r.serial_id 
FROM roms r 
JOIN games g ON r.md5 = g.md5 
WHERE g.display_name LIKE '%Nightmare on Elm Street%'
"""
c.execute(query)
results = c.fetchall()

print("\n--- Match Results ---")
for res in results:
    print(f"Display Name: {res[0]}")
    print(f"MD5: {res[1]}")
    print(f"Serial: {res[2]}")
    print("-" * 20)

conn.close()
