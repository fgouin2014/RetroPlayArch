import sqlite3

def diagnose_nes():
    conn = sqlite3.connect('assets/database/libretrodb.sqlite')
    c = conn.cursor()
    
    # 1. Total NES
    c.execute("SELECT COUNT(*) FROM games WHERE platform_id = 82")
    total = c.fetchone()[0]
    
    # 2. NES with Players
    c.execute("SELECT COUNT(*) FROM games WHERE platform_id = 82 AND users IS NOT NULL")
    with_users = c.fetchone()[0]
    
    print(f"Total NES: {total}")
    print(f"With Users (Players): {with_users}")
    
    # 3. Sample
    if with_users > 0:
        print("\nSample 5 NES games WITH players:")
        c.execute("SELECT full_name, users FROM games WHERE platform_id = 82 AND users IS NOT NULL LIMIT 5")
        for row in c.fetchall():
            print(f"- {row[0]}: {row[1]}")
            
    print("\nSample 5 NES games WITHOUT players:")
    c.execute("SELECT full_name FROM games WHERE platform_id = 82 AND users IS NULL LIMIT 5")
    for row in c.fetchall():
        print(f"- {row[0]}")
        
    conn.close()

if __name__ == "__main__":
    diagnose_nes()
