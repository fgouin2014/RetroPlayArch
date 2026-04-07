import sqlite3
import os

def check_db(db_path):
    print(f"\nScanning Database: {db_path}")
    if not os.path.exists(db_path):
        print("ERROR: File not found.")
        return
    
    try:
        conn = sqlite3.connect(db_path)
        c = conn.cursor()
        
        # List tables
        c.execute("SELECT name FROM sqlite_master WHERE type='table'")
        tables = [t[0] for t in c.fetchall()]
        print(f"Tables: {tables}")
        
        if 'game' in tables:
            # Check columns
            c.execute("PRAGMA table_info(game)")
            cols = [col[1] for col in c.fetchall()]
            
            # Sample NES entries
            c.execute("SELECT count(*) FROM game WHERE system LIKE '%Nintendo Entertainment System%'")
            total = c.fetchone()[0]
            
            c.execute("SELECT count(*) FROM game WHERE system LIKE '%Nintendo Entertainment System%' AND description IS NOT NULL AND description != ''")
            with_desc = c.fetchone()[0]
            
            print(f"NES Games: {total} total, {with_desc} with descriptions.")
            
        conn.close()
    except Exception as e:
        print(f"ERROR: {e}")

check_db('c:/androidProject/RetroPlayArch/pkg/android/phoenix/PhoenixLibrary.db')
check_db('c:/androidProject/RetroPlayArch/pkg/android/phoenix/PhoenixLibrary_AutoBackup.db')
