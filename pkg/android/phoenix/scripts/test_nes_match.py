import sqlite3

def test_nes_match():
    conn = sqlite3.connect('assets/database/libretrodb.sqlite')
    c = conn.cursor()
    # Super Mario Bros (World).nes headerless MD5
    md5 = "811b027eaf99c2e2a9333951801646ad"
    
    print(f"Testing ID join for MD5: {md5}")
    c.execute("""
        SELECT g.full_name, g.users, g.serial_id, r.id
        FROM roms r 
        JOIN games g ON r.id = g.id 
        WHERE r.md5 = ?
    """, (md5,))
    
    res = c.fetchall()
    if res:
        for row in res:
            print(f"MATCH: {row[0]} | Users: {row[1]} | Serial: {row[2]} | ID: {row[3]}")
    else:
        print("NO MATCH found with ID join.")
        
    conn.close()

if __name__ == "__main__":
    test_nes_match()
