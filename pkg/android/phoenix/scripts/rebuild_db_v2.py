import sqlite3
import os
import re

source_db = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'
target_db = r'pkg/android/phoenix/assets/database/libretrodb_v2.sqlite'
tmp_db = r'pkg/android/phoenix/assets/database/libretrodb_v2_tmp.sqlite'

if os.path.exists(tmp_db):
    try:
        os.remove(tmp_db)
    except:
        pass

conn_src = sqlite3.connect(source_db)
c_src = conn_src.cursor()

conn_tgt = sqlite3.connect(tmp_db)
c_tgt = conn_tgt.cursor()

# Extension to Platform Mapping (Hints)
EXT_MAP = {
    '.gba': 73,
    '.nds': 80,
    '.nes': 1,
    '.sfc': 2, '.smc': 2,
    '.gb': 4,
    '.gbc': 11,
    '.n64': 14, '.z64': 14, '.v64': 14,
    '.md': 18, '.gen': 18,
    '.sms': 17,
    '.gg': 19,
    '.pce': 68,
    '.vb': 16,
    '.ngp': 30, '.ngc': 30,
    '.ws': 31, '.wsc': 31,
    '.a26': 29,
    '.a52': 40,
    '.a78': 41,
    '.lnx': 42,
    '.int': 43,
    '.col': 44,
}

def get_lookup_maps():
    print("Pre-loading lookup maps (Dev, Pub, Gen, Plat, Manu)...")
    maps = {'dev': {}, 'pub': {}, 'gen': {}, 'plat': {}, 'reg': {}, 'manu': {}}
    
    c_src.execute("SELECT id, name FROM developers")
    for r in c_src.fetchall(): maps['dev'][r[0]] = r[1]
    
    c_src.execute("SELECT id, name FROM publishers")
    for r in c_src.fetchall(): maps['pub'][r[0]] = r[1]
    
    c_src.execute("SELECT id, name FROM genres")
    for r in c_src.fetchall(): maps['gen'][r[0]] = r[1]
    
    c_src.execute("SELECT id, name FROM regions")
    for r in c_src.fetchall(): maps['reg'][r[0]] = r[1]

    # Special handling for manufacturers and platform names
    c_src.execute("SELECT id, name FROM manufacturers")
    for r in c_src.fetchall(): maps['manu'][r[0]] = r[1]

    c_src.execute("SELECT id, name, manufacturer_id FROM platforms")
    for r in c_src.fetchall(): 
        maps['plat'][r[0]] = (r[1], maps['manu'].get(r[2], "Unknown"))

    return maps

def load_games_to_memory():
    print("Pre-loading games into namespaced memory...")
    # Dict[platform_id, Dict[key, row]]
    serials = {}
    names = {}
    prefixes = {}
    
    # 0:id, 1:serial, 2:dev_id, 3:pub_id, ..., 7:year, ..., 11:disp, 12:full, 13:plat_id
    c_src.execute("SELECT * FROM games")
    while True:
        rows = c_src.fetchmany(10000)
        if not rows: break
        for g in rows:
            plat_id = g[13]
            if plat_id not in serials:
                serials[plat_id] = {}
                names[plat_id] = {}
                prefixes[plat_id] = {}
            
            if g[1]: serials[plat_id][g[1]] = g
            if g[12]: names[plat_id][g[12]] = g
            if g[11]: names[plat_id][g[11]] = g
            
            if g[12]:
                pre = re.split(r'\(|\[', g[12])[0].strip().lower()
                if len(pre) > 5:
                    prefixes[plat_id][pre] = g
                    
    return serials, names, prefixes

def create_target_schema():
    print("Creating target schema...")
    # Copy platforms table as is
    c_tgt.execute("CREATE TABLE platforms (id INTEGER PRIMARY KEY, name TEXT, manufacturer_id INTEGER)")
    c_src.execute("SELECT id, name, manufacturer_id FROM platforms")
    c_tgt.executemany("INSERT INTO platforms VALUES (?,?,?)", c_src.fetchall())

    c_tgt.execute("""
    CREATE TABLE games_v2 (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        md5 TEXT,
        serial_id TEXT,
        name TEXT,
        display_name TEXT,
        platform_id INTEGER,
        platform_name TEXT,
        manufacturer TEXT,
        developer TEXT,
        publisher TEXT,
        release_year INTEGER,
        genre TEXT,
        players TEXT,
        region TEXT,
        description TEXT
    )
    """)
    c_tgt.execute("CREATE INDEX idx_md5 ON games_v2(md5)")
    c_tgt.execute("CREATE INDEX idx_name ON games_v2(name)")
    c_tgt.execute("CREATE INDEX idx_platform ON games_v2(platform_id)")

def rebuild():
    maps = get_lookup_maps()
    serials, names, prefixes = load_games_to_memory()
    create_target_schema()
    
    print("Processing ROMs...")
    c_src.execute("SELECT serial_id, name, md5 FROM roms")
    
    count = 0
    matched = 0
    batch = []
    
    while True:
        rows = c_src.fetchmany(10000)
        if not rows: break
        
        for rom_serial, rom_name, rom_md5 in rows:
            count += 1
            game = None
            
            # Identify platform hint from extension
            ext = os.path.splitext(rom_name)[1].lower() if rom_name else ""
            hint_plat = EXT_MAP.get(ext)
            
            # Candidate platforms to search: hint first, then all others
            search_order = []
            if hint_plat and hint_plat in names:
                search_order.append(hint_plat)
            
            # 1. Try Serial match in hint platform
            if hint_plat and rom_serial and rom_serial in serials.get(hint_plat, {}):
                game = serials[hint_plat][rom_serial]
            
            # 2. Try Name match in hint platform
            if not game and hint_plat and rom_name:
                clean_name = rom_name.rsplit('.', 1)[0] if '.' in rom_name else rom_name
                if clean_name in names.get(hint_plat, {}):
                    game = names[hint_plat][clean_name]
                
                # Fuzzy Prefix in hint platform
                if not game:
                    pre = re.split(r'\(|\[', clean_name)[0].strip().lower()
                    if pre in prefixes.get(hint_plat, {}):
                        game = prefixes[hint_plat][pre]

            # 3. GLOBAL FALLBACK (if hint fails or no hint)
            if not game:
                for plat_id in serials:
                    if plat_id == hint_plat: continue # Already tried
                    if rom_serial and rom_serial in serials[plat_id]:
                        game = serials[plat_id][rom_serial]
                        break
                    
                if not game and rom_name:
                    clean_name = rom_name.rsplit('.', 1)[0] if '.' in rom_name else rom_name
                    for plat_id in names:
                        if plat_id == hint_plat: continue
                        if clean_name in names[plat_id]:
                            game = names[plat_id][clean_name]
                            break
            
            if game:
                matched += 1
                p_id = game[13]
                p_info = maps['plat'].get(p_id, ("Unknown", "Unknown"))
                
                batch.append((
                    rom_md5, rom_serial or game[1], rom_name,
                    game[11] or game[12], p_id,
                    p_info[0], p_info[1], # Platform Name, Manufacturer
                    maps['dev'].get(game[2], ""),
                    maps['pub'].get(game[3], ""),
                    game[7], maps['gen'].get(game[10], ""),
                    game[5], maps['reg'].get(game[9], ""), ""
                ))
        
        if batch:
            c_tgt.executemany("INSERT INTO games_v2 (md5, serial_id, name, display_name, platform_id, platform_name, manufacturer, developer, publisher, release_year, genre, players, region, description) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)", batch)
            conn_tgt.commit()
            batch = []
        
        if count % 50000 == 0:
            print(f"Processed: {count} | Matched: {matched} ({matched*100/count:.1f}%)")
    
    print(f"\nFinal: {count} ROMs processed. {matched} games identified.")

if __name__ == "__main__":
    rebuild()
    conn_src.close()
    conn_tgt.close()
    
    # Try to replace target with tmp
    try:
        if os.path.exists(target_db):
            # Move old to backup first
            backup = target_db + ".bak"
            if os.path.exists(backup): os.remove(backup)
            os.rename(target_db, backup)
        
        os.rename(tmp_db, target_db)
        print("Database v2.0 Successfully Replaced!")
    except Exception as e:
        print(f"Warning: Could not replace target database (locked). New database is at: {tmp_db}")
        print(f"Error: {e}")

    print("Database build operation complete.")
