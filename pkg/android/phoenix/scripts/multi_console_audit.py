import sqlite3
import os

db_path = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'
if not os.path.exists(db_path):
    print("Database not found!")
    exit(1)

conn = sqlite3.connect(db_path)
c = conn.cursor()

# 1. Get all platforms
c.execute("SELECT id, name FROM platforms")
platforms = c.fetchall()

print("--- Multi-Console Audit Report ---")
for plat_id, plat_name in platforms:
    # Count games for this platform
    # NOTE: In previous audit, games had platform_id but roms did NOT.
    c.execute("SELECT COUNT(*) FROM games WHERE platform_id = ?", (plat_id,))
    game_count = c.fetchone()[0]
    
    if game_count == 0:
        continue # Skip empty platforms
        
    print(f"\n[Platform {plat_id}] {plat_name}")
    print(f"Games: {game_count}")
    
    # Check linkage sanity for a sample of 1 game
    c.execute("SELECT full_name, serial_id FROM games WHERE platform_id = ? LIMIT 1", (plat_id,))
    game_sample = c.fetchone()
    if game_sample:
        full_name, serial = game_sample
        print(f"Sample Game: {full_name} (Serial: {serial})")
        
        # Check if we can find a matching ROM by Serial
        found_by_serial = False
        if serial:
            c.execute("SELECT name, md5 FROM roms WHERE serial_id = ?", (serial,))
            rom = c.fetchone()
            if rom:
                print(f"  FOUND by Serial: {rom[0]} (MD5: {rom[1]})")
                found_by_serial = True
        
        # Check if we can find a matching ROM by Name (if serial failed or is missing)
        if not found_by_serial:
            # Try to find rom starting with game name (handles side/disk variants)
            c.execute("SELECT name, md5 FROM roms WHERE name LIKE ? LIMIT 1", (f"{full_name}%",))
            rom = c.fetchone()
            if rom:
                print(f"  FOUND by Name: {rom[0]} (MD5: {rom[1]})")
            else:
                print("  WARNING: No ROM match found for sample.")

conn.close()
