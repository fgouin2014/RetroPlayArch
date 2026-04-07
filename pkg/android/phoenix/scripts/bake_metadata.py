import sqlite3
import os

RDB_PATH = 'assets/database/libretrodb.sqlite'
OPEN_VGDB_PATH = 'assets/database/openvgdb.sqlite'
PLAYERS_INI_PATH = 'docs/category.ini/players.ini'

def bake_players():
    print(f"--- Metadata Baker (v4 ID-Aligned) starting ---")
    
    if not os.path.exists(RDB_PATH):
        print(f"ERROR: {RDB_PATH} not found!")
        return

    conn = sqlite3.connect(RDB_PATH)
    cursor = conn.cursor()

    # 1. Add 'users' column if it doesn't exist
    cursor.execute("PRAGMA table_info(games)")
    columns = [col[1] for col in cursor.fetchall()]
    if 'users' not in columns:
        print("Adding 'users' column...")
        cursor.execute("ALTER TABLE games ADD COLUMN users TEXT")
    
    stats = {"arcade": 0, "console": 0}

    # 2. ARCADE: Parse players.ini
    player_map = {} 
    if os.path.exists(PLAYERS_INI_PATH):
        print(f"Loading {PLAYERS_INI_PATH}...")
        with open(PLAYERS_INI_PATH, 'r', encoding='latin-1') as f:
            current_count = None
            for line in f:
                line = line.strip()
                if line.startswith('[') and '_Player' in line:
                    raw = line.strip('[]').replace('_', ' ')
                    current_count = raw.lower()
                    continue
                if current_count and line and not line.startswith(';') and not line.startswith('['):
                    player_map[line] = current_count

        print(f"Loaded {len(player_map)} arcade player mappings.")
        # PHOENIX V4.4: In this specific SQLite file, 'roms' and 'games' are ID-aligned.
        # We find the ROM name in 'roms' and update the 'games' table with the SAME ID.
        cursor.execute("SELECT id, name FROM roms WHERE name IS NOT NULL")
        rdb_roms = cursor.fetchall()
        
        updates = []
        for rid, name in rdb_roms:
            # Shorten name for MAME matching
            short_name = name.split('.')[0]
            if short_name in player_map:
                updates.append((player_map[short_name], rid))
        
        if updates:
            print(f"Applying {len(updates)} arcade updates by ID...")
            cursor.executemany("UPDATE games SET users = ? WHERE id = ? AND users IS NULL", updates)
            stats["arcade"] = cursor.rowcount
    
    # 3. CONSOLE: Merge from OpenVGDB via MD5/CRC
    if os.path.exists(OPEN_VGDB_PATH):
        print(f"Loading Console players from {OPEN_VGDB_PATH}...")
        vgdb_conn = sqlite3.connect(OPEN_VGDB_PATH)
        vgdb_cursor = vgdb_conn.cursor()
        
        vgdb_cursor.execute("PRAGMA table_info(ROMS)")
        cols = {row[1].lower(): row[1] for row in vgdb_cursor.fetchall()}
        p_col = cols.get('players') or cols.get('romusers')
        
        if p_col:
            vgdb_cursor.execute(f"SELECT romHashMD5, romHashCRC, {p_col} FROM ROMS WHERE {p_col} IS NOT NULL")
            vgdb_data = vgdb_cursor.fetchall()
            vgdb_conn.close()

            md5_map = {row[0].upper(): row[2] for row in vgdb_data if row[0]}
            crc_map = {row[1].upper(): row[2] for row in vgdb_data if row[1]}

            print("Mapping console metadata via hashes...")
            # We match roms.md5/crc and update games via ID alignment
            cursor.execute("SELECT id, md5, crc FROM roms")
            rdb_roms = cursor.fetchall()
            
            c_updates = []
            for rid, md5, crc in rdb_roms:
                count = None
                if md5 and md5.upper() in md5_map: count = md5_map[md5.upper()]
                elif crc and crc.upper() in crc_map: count = crc_map[crc.upper()]
                
                if count:
                    c_updates.append((count, rid))
            
            if c_updates:
                print(f"Applying {len(c_updates)} console updates...")
                cursor.executemany("UPDATE games SET users = ? WHERE id = ? AND users IS NULL", c_updates)
                stats["console"] = cursor.rowcount
    
    conn.commit()
    conn.close()
    print(f"SUCCESS. Arcade: {stats['arcade']}, Console: {stats['console']}")

if __name__ == "__main__":
    bake_players()
