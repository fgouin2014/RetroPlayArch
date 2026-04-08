import sqlite3
import os
import re

source_db = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'
target_db = r'pkg/android/phoenix/assets/database/libretrodb_v2.sqlite'

if os.path.exists(target_db):
    os.remove(target_db)

conn_src = sqlite3.connect(source_db)
c_src = conn_src.cursor()

conn_tgt = sqlite3.connect(target_db)
c_tgt = conn_tgt.cursor()

def get_lookup_maps():
    print("Pre-loading lookup maps (Dev, Pub, Gen, Plat)...")
    maps = {'dev': {}, 'pub': {}, 'gen': {}, 'plat': {}, 'reg': {}}
    c_src.execute("SELECT id, name FROM developers")
    for r in c_src.fetchall(): maps['dev'][r[0]] = r[1]
    c_src.execute("SELECT id, name FROM publishers")
    for r in c_src.fetchall(): maps['pub'][r[0]] = r[1]
    c_src.execute("SELECT id, name FROM genres")
    for r in c_src.fetchall(): maps['gen'][r[0]] = r[1]
    c_src.execute("SELECT id, name FROM platforms")
    for r in c_src.fetchall(): maps['plat'][r[0]] = r[1]
    c_src.execute("SELECT id, name FROM regions")
    for r in c_src.fetchall(): maps['reg'][r[0]] = r[1]
    return maps

def load_games_to_memory():
    print("Pre-loading 600k+ games into memory for instant matching...")
    # Serial map and Name map
    serials = {}
    names = {}
    prefixes = {}
    
    # Games columns: 0:id, 1:serial, 2:dev_id, 3:pub_id, 4:rat_id, 5:users, 6:fran_id, 7:year, 8:month, 9:reg_id, 10:gen_id, 11:disp, 12:full, 13:plat_id
    c_src.execute("SELECT * FROM games")
    while True:
        rows = c_src.fetchmany(10000)
        if not rows: break
        for g in rows:
            # Store full row
            if g[1]: serials[g[1]] = g
            if g[12]: names[g[12]] = g
            if g[11]: names[g[11]] = g
            
            # Prefix for fuzzy fallback (before first paren)
            if g[12]:
                pre = re.split(r'\(|\[', g[12])[0].strip().lower()
                if len(pre) > 5:
                    prefixes[pre] = g
    return serials, names, prefixes

def create_target_schema():
    print("Creating target schema...")
    c_tgt.execute("""
    CREATE TABLE games_v2 (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        md5 TEXT,
        serial_id TEXT,
        name TEXT,
        display_name TEXT,
        platform_id INTEGER,
        platform_name TEXT,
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

def rebuild():
    maps = get_lookup_maps()
    serials, names, prefixes = load_games_to_memory()
    create_target_schema()
    
    print("Processing 700k+ ROMs via in-memory matching...")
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
            
            # 1. Serial (Highest Confidence)
            if rom_serial and rom_serial in serials:
                game = serials[rom_serial]
            
            # 2. Exact Name (No extension)
            if not game and rom_name:
                clean_name = rom_name.rsplit('.', 1)[0] if '.' in rom_name else rom_name
                if clean_name in names:
                    game = names[clean_name]
                
                # 3. Fuzzy Prefix
                if not game:
                    pre = re.split(r'\(|\[', clean_name)[0].strip().lower()
                    if pre in prefixes:
                        game = prefixes[pre]
            
            if game:
                matched += 1
                batch.append((
                    rom_md5, rom_serial or game[1], rom_name,
                    game[11] or game[12], game[13],
                    maps['plat'].get(game[13], ""),
                    maps['dev'].get(game[2], ""),
                    maps['pub'].get(game[3], ""),
                    game[7], maps['gen'].get(game[10], ""),
                    game[5], maps['reg'].get(game[9], ""), ""
                ))
        
        if batch:
            c_tgt.executemany("INSERT INTO games_v2 (md5, serial_id, name, display_name, platform_id, platform_name, developer, publisher, release_year, genre, players, region, description) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)", batch)
            conn_tgt.commit()
            batch = []
        
        if count % 50000 == 0:
            print(f"Processed: {count} | Matched: {matched} ({matched*100/count:.1f}%)")

    print(f"\nFinal: {count} ROMs processed. {matched} games identified.")

if __name__ == "__main__":
    rebuild()
    conn_src.close()
    conn_tgt.close()
    print("Database v2.0 Ready!")
