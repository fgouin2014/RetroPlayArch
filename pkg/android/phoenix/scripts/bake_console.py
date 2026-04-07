import sqlite3
import os

RDB_PATH = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
VGDB_PATH = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\openvgdb.sqlite'

def bake_consoles():
    print("--- Console Baker Starting ---")
    
    if not os.path.exists(RDB_PATH):
        print(f"Error: {RDB_PATH} not found")
        return
    if not os.path.exists(VGDB_PATH):
        print(f"Error: {VGDB_PATH} not found")
        return

    # 1. Load VGDB Data into memory (MD5 -> Players, CRC -> Players)
    vgdb_conn = sqlite3.connect(VGDB_PATH)
    vgdb_c = vgdb_conn.cursor()
    
    # Check columns
    vgdb_c.execute("PRAGMA table_info(ROMS)")
    cols = {row[1].lower(): row[1] for row in vgdb_c.fetchall()}
    p_col = cols.get('players') or cols.get('romusers')
    md5_col = cols.get('romhashmd5')
    crc_col = cols.get('romhashcrc')
    
    if not p_col or (not md5_col and not crc_col):
        print(f"Error: Required columns not found in VGDB. Found: {list(cols.keys())}")
        return

    print(f"Using VGDB columns: Players={p_col}, MD5={md5_col}, CRC={crc_col}")
    
    query = f"SELECT {md5_col}, {crc_col}, {p_col} FROM ROMS WHERE {p_col} IS NOT NULL"
    vgdb_c.execute(query)
    vgdb_rows = vgdb_c.fetchall()
    
    md5_map = {}
    crc_map = {}
    for m, c, p in vgdb_rows:
        if m: md5_map[m.upper()] = p
        if c: crc_map[c.upper()] = p
    
    vgdb_conn.close()
    print(f"Loaded {len(md5_map)} MD5 and {len(crc_map)} CRC mappings from VGDB.")

    # 2. Update RDB
    rdb_conn = sqlite3.connect(RDB_PATH)
    rdb_c = rdb_conn.cursor()
    
    # Re-verify 'users' column exists in 'games' table
    rdb_c.execute("PRAGMA table_info(games)")
    if 'users' not in [col[1] for col in rdb_c.fetchall()]:
        print("Adding 'users' column to RDB games table...")
        rdb_c.execute("ALTER TABLE games ADD COLUMN users TEXT")

    # Get RDB ROMs (only consoles)
    rdb_c.execute("""
        SELECT id, md5, crc FROM roms 
        WHERE md5 IS NOT NULL OR crc IS NOT NULL
    """)
    rdb_rows = rdb_c.fetchall()
    
    updates = []
    for rid, m, c in rdb_rows:
        p_val = None
        if m and m.upper() in md5_map: p_val = md5_map[m.upper()]
        elif c and c.upper() in crc_map: p_val = crc_map[c.upper()]
        
        if p_val:
            updates.append((p_val, rid))
            
    if updates:
        print(f"Found {len(updates)} matches in RDB. Applying to games table...")
        # Since roms and games are ID-aligned in this DB
        rdb_c.executemany("UPDATE games SET users = ? WHERE id = ? AND users IS NULL", updates)
        print(f"Successfully updated {rdb_c.rowcount} console entries in RDB.")
    else:
        print("No matches found for console ROMs.")

    rdb_conn.commit()
    rdb_conn.close()
    print("--- Done ---")

if __name__ == "__main__":
    bake_consoles()
