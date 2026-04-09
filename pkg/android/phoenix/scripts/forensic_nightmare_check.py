import sqlite3
import os

db_path = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'

def simulate_lookup(rom_name, md5, platform_name):
    print(f"--- Simulating Lookup for: {rom_name} ---")
    conn = sqlite3.connect(db_path)
    c = conn.cursor()
    
    # 1. Resolve Platform
    clean_platform = platform_name.replace("Nintendo - ", "").strip()
    c.execute("SELECT id FROM platforms WHERE name LIKE ?", (f"%{clean_platform}%",))
    plat_id = c.fetchone()
    if not plat_id:
        print(f"FAIL: Platform '{platform_name}' not found.")
        return
    plat_id = plat_id[0]
    print(f"Platform Resolved: {platform_name} -> ID {plat_id}")
    
    # 2. Find by MD5 (The core issue)
    # Using the exact same logic as RDBSqliteHelper
    query = """
    SELECT g.display_name, g.release_year, r.md5, r.serial_id
    FROM roms r
    LEFT JOIN games g ON r.md5 = g.md5 OR r.serial_id = g.serial_id
    WHERE (r.md5 = ? OR r.md5 = ?)
    AND r.platform_id = ?
    """
    c.execute(query, (md5.upper(), md5.lower(), plat_id))
    result = c.fetchone()
    
    if result:
        print(f"SUCCESS (MD5): Found '{result[0]}' (Year: {result[1]})")
    else:
        print(f"FAIL (MD5): No match for {md5}")
        
        # 3. Fallback to Name (Secondary issue)
        query_name = """
        SELECT g.display_name, g.release_year, r.md5
        FROM roms r
        LEFT JOIN games g ON r.md5 = g.md5
        WHERE r.name = ?
        AND r.platform_id = ?
        """
        c.execute(query_name, (rom_name, plat_id))
        result_name = c.fetchone()
        if result_name:
             print(f"SUCCESS (Name): Found '{result_name[0]}' via Name match")
        else:
             print(f"FAIL (Name): No match for '{rom_name}'")

    conn.close()

# TEST CASE: Nightmare on Elm Street
# The user's ROM likely has this standard clean MD5
simulate_lookup(
    rom_name="Nightmare on Elm Street, A (USA).nes",
    md5="6e2bea2f28a368e36c30dad9486fbf4b",
    platform_name="Nintendo - Nintendo Entertainment System"
)
