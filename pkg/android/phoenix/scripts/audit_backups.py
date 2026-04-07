import sqlite3
import os

def audit_db(db_path):
    print(f"\n--- Auditing: {db_path} ---")
    if not os.path.exists(db_path): return
    try:
        conn = sqlite3.connect(db_path)
        c = conn.cursor()
        c.execute("SELECT name FROM sqlite_master WHERE type='table'")
        tables = [t[0] for t in c.fetchall()]
        print(f"Tables: {tables}")
        
        if 'room_master_table' in tables:
            c.execute("SELECT identity_hash FROM room_master_table")
            print(f"Room Hash: {c.fetchone()[0]}")
        
        if 'games' in tables:
            c.execute("SELECT count(*) FROM games")
            print(f"Games: {c.fetchone()[0]}")
            
        conn.close()
    except Exception as e:
        print(f"Error: {e}")

backup_dir = 'C:/androidProject/RetroPlayArch/backups/'
for f in os.listdir(backup_dir):
    if f.endswith('.db') or f.endswith('.sqlite') or 'Library' in f:
        audit_db(os.path.join(backup_dir, f))
