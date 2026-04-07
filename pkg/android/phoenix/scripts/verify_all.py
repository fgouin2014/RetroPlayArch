import sqlite3

def verify_all():
    conn = sqlite3.connect('assets/database/libretrodb.sqlite')
    c = conn.cursor()
    
    # Platform IDs from libretrodb.sqlite (Turn 326)
    NES_ID = 82
    SNES_ID = 86
    MAME_ID = 57
    
    # 1. NES (MD5 + Users)
    print("--- NES Verification (ID 82) ---")
    c.execute("""
        SELECT r.md5, g.full_name, g.users, g.platform_id
        FROM roms r 
        JOIN games g ON r.id = g.id
        WHERE g.platform_id = ? 
        AND g.users IS NOT NULL 
        LIMIT 5
    """, (NES_ID,))
    rows = c.fetchall()
    if not rows:
        print("No NES games with players found.")
    for row in rows:
        print(f"MD5: {row[0]} | Name: {row[1]} | Players: {row[2]}")
        
    # 2. MAME (No MD5 but Names + Users)
    print("\n--- MAME (Clones/Parents) Verification (ID 57) ---")
    c.execute("""
        SELECT r.name, g.full_name, g.users, g.platform_id
        FROM roms r 
        JOIN games g ON r.id = g.id
        WHERE g.platform_id = ? 
        AND g.users IS NOT NULL
        LIMIT 5
    """, (MAME_ID,))
    rows = c.fetchall()
    if not rows:
        print("No MAME games with players found.")
    for row in rows:
        print(f"File: {row[0]} | Name: {row[1]} | Players: {row[2]}")
        
    conn.close()

if __name__ == "__main__":
    verify_all()
