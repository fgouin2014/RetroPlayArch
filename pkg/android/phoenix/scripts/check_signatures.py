import sqlite3
import os

def check_signature(db_path):
    print(f"\n--- Checking Signature: {db_path} ---")
    if not os.path.exists(db_path):
        print("ERROR: File does not exist.")
        return
    
    try:
        conn = sqlite3.connect(db_path)
        c = conn.cursor()
        c.execute("SELECT name FROM sqlite_master WHERE type='table' AND name='room_master_table'")
        if c.fetchone():
            c.execute("SELECT identity_hash FROM room_master_table")
            print(f"Signature (Identity Hash): {c.fetchone()[0]}")
        else:
            print("WARNING: room_master_table NOT FOUND.")
        conn.close()
    except Exception as e:
        print(f"ERROR: {e}")

# Check signatures
check_signature('C:/androidProject/RetroPlayArch/backups/PhoenixLibrary_FromPhone_SafeBackup.db')
# Check the one I pushed (in backups now)
check_signature('C:/androidProject/RetroPlayArch/backups/PhoenixLibrary_from_phone.db')
