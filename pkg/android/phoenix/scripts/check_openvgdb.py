import sqlite3

def check_openvgdb():
    conn = sqlite3.connect('assets/database/openvgdb.sqlite')
    c = conn.cursor()
    
    print("Tables in openvgdb.sqlite:")
    c.execute("SELECT name FROM sqlite_master WHERE type='table'")
    tables = [row[0] for row in c.fetchall()]
    print(f"- {tables}")
    
    if 'ROMS' in tables:
        print("\nColumns in ROMS table:")
        c.execute("PRAGMA table_info(ROMS)")
        cols = [row[1] for row in c.fetchall()]
        print(f"- {cols}")
        
    conn.close()

if __name__ == "__main__":
    check_openvgdb()
