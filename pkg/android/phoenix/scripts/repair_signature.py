import sqlite3
import os

def repair():
    db_path = 'C:/androidProject/RetroPlayArch/backups/PhoenixLibrary_from_phone.db'
    
    # PHOENIX V18: New Identity Hash after adding 'joueurs' column.
    target_hash = 'eb17706e01ae73a2b242efc8c4315798'
    
    print(f"Repairing Signature for: {db_path}")
    if not os.path.exists(db_path):
        print("ERROR: File not found.")
        return

    try:
        conn = sqlite3.connect(db_path)
        c = conn.cursor()
        
        # Ensure table exists
        c.execute("SELECT name FROM sqlite_master WHERE type='table' AND name='room_master_table'")
        if not c.fetchone():
            print("Creating missing room_master_table...")
            c.execute("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            c.execute("INSERT INTO room_master_table (id, identity_hash) VALUES (42, ?)", (target_hash,))
        else:
            print(f"Updating identity_hash to {target_hash}...")
            c.execute("UPDATE room_master_table SET identity_hash = ?", (target_hash,))
            
        conn.commit()
        
        # Verify
        c.execute("SELECT identity_hash FROM room_master_table")
        actual = c.fetchone()[0]
        print(f"Verification: Hash is now {actual}")
        
        # Final count check
        c.execute("SELECT count(*) FROM games")
        print(f"Final verify: {c.fetchone()[0]} games found.")
        
        conn.close()
        print("Repair Successful.")
    except Exception as e:
        print(f"Repair Failed: {e}")

if __name__ == "__main__":
    repair()
