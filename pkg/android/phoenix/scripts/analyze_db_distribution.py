import sqlite3
import os

db_path = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'
if not os.path.exists(db_path):
    print("Database not found!")
    exit(1)

conn = sqlite3.connect(db_path)
c = conn.cursor()

c.execute("SELECT COUNT(*) FROM roms")
rom_count = c.fetchone()[0]
c.execute("SELECT COUNT(*) FROM games")
game_count = c.fetchone()[0]

print(f"Total ROMs: {rom_count}")
print(f"Total Games: {game_count}")

# Check average ROMs per game if they were linked
# Since they aren't linked by ID, let's see how many share the same name or serial
c.execute("SELECT COUNT(DISTINCT serial_id) FROM roms WHERE serial_id IS NOT NULL AND serial_id != ''")
distinct_rom_serials = c.fetchone()[0]
c.execute("SELECT COUNT(DISTINCT serial_id) FROM games WHERE serial_id IS NOT NULL AND serial_id != ''")
distinct_game_serials = c.fetchone()[0]

print(f"Distinct ROM Serials: {distinct_rom_serials}")
print(f"Distinct Game Serials: {distinct_game_serials}")

conn.close()
