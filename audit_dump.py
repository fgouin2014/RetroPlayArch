import sqlite3
import json

db_path = 'roomdb_dump.db'

def audit_db():
    conn = sqlite3.connect(db_path)
    cursor = conn.cursor()
    
    # Check games table schema
    cursor.execute("PRAGMA table_info(games)")
    columns = [row[1] for row in cursor.fetchall()]
    print(f"Columns in 'games' table: {columns}")
    
    # Check some sample preferredOverlay values
    cursor.execute("SELECT title, preferredOverlay FROM games WHERE preferredOverlay != '' LIMIT 10")
    print("\nSample preferredOverlay values:")
    for row in cursor.fetchall():
        print(f"  {row[0]}: {row[1]}")
        
    # Check for potentially long descriptions or titles
    cursor.execute("SELECT title, length(description) as desc_len FROM games ORDER BY desc_len DESC LIMIT 5")
    print("\nGames with longest descriptions:")
    for row in cursor.fetchall():
        print(f"  {row[0]}: {row[1]} characters")

    conn.close()

if __name__ == "__main__":
    audit_db()
