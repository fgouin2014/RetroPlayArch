import sqlite3

def check_mame_md5():
    conn = sqlite3.connect('assets/database/libretrodb.sqlite')
    c = conn.cursor()
    
    print("MAME MD5 Distribution in libretrodb.sqlite:")
    c.execute("""
        SELECT 
            SUM(CASE WHEN r.md5 IS NULL OR r.md5 = '' THEN 1 ELSE 0 END) as no_md5,
            SUM(CASE WHEN r.md5 IS NOT NULL AND r.md5 != '' THEN 1 ELSE 0 END) as with_md5,
            COUNT(*) as total
        FROM roms r 
        JOIN games g ON r.id = g.id
        JOIN platforms p ON g.platform_id = p.id 
        WHERE p.name LIKE '%MAME%'
    """)
    no_md5, with_md5, total = c.fetchone()
    print(f"- Roms without MD5: {no_md5} (Likely Clones/Parents relying on XML)")
    print(f"- Roms with MD5: {with_md5}")
    print(f"- Total MAME Games: {total}")
    
    # Check if 'users' (player count) is populated for games without MD5
    c.execute("""
        SELECT COUNT(*) 
        FROM games g 
        JOIN platforms p ON g.platform_id = p.id 
        JOIN roms r ON r.id = g.id
        WHERE p.name LIKE '%MAME%' AND (r.md5 IS NULL OR r.md5 = '') AND g.users IS NOT NULL
    """)
    clones_with_players = c.fetchone()[0]
    print(f"- Clones without MD5 but WITH player info: {clones_with_players}")
    
    conn.close()

if __name__ == "__main__":
    check_mame_md5()
