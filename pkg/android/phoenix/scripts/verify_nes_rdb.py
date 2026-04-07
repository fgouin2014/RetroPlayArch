import sqlite3

def verify_nes_rdb():
    conn = sqlite3.connect('assets/database/libretrodb.sqlite')
    c = conn.cursor()
    
    # Check for SMB (World) MD5 which is famously 811b027eaf99c2e2a9333951801646ad
    print("Searching for Super Mario Bros. entries in RDB...")
    c.execute("""
        SELECT r.md5, g.full_name, g.users, r.id
        FROM roms r 
        JOIN games g ON r.id = g.id
        WHERE g.full_name LIKE '%Super Mario Bros.%'
        LIMIT 10
    """)
    rows = c.fetchall()
    
    if not rows:
        print("No Super Mario Bros. entries found in games table with current join.")
    else:
        for row in rows:
            print(f"MD5: {row[0]} | Name: {row[1]} | Users: {row[2]} | ID: {row[3]}")
            
    conn.close()

if __name__ == "__main__":
    verify_nes_rdb()
