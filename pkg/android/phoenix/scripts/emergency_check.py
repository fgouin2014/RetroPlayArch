import sqlite3
import os

def check_db(db_path):
    print(f"\n--- Checking: {db_path} ---")
    if not os.path.exists(db_path):
        print("ERROR: File does not exist.")
        return
    
    try:
        conn = sqlite3.connect(db_path)
        c = conn.cursor()
        c.execute("SELECT name FROM sqlite_master WHERE type='table'")
        tables = [t[0] for t in c.fetchall()]
        print(f"Tables found: {tables}")
        
        if 'games' in tables:
            c.execute("SELECT count(*) FROM games")
            count = c.fetchone()[0]
            print(f"Games found in 'games' table: {count}")
            
            c.execute("SELECT system, count(*) FROM games GROUP BY system")
            systems = c.fetchall()
            print(f"Systems: {systems}")
        else:
            print("WARNING: Table 'games' NOT FOUND.")
            
        conn.close()
    except Exception as e:
        print(f"ERROR: {e}")

# Check all potential DBs in backups
backup_dir = 'C:/androidProject/RetroPlayArch/backups/'
if os.path.exists(backup_dir):
    for f in os.listdir(backup_dir):
        if f.endswith('.db') or f.endswith('.sqlite') or 'Library' in f:
            check_db(os.path.join(backup_dir, f))
else:
    print("Backups directory not found.")
