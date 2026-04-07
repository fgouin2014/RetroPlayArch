import sqlite3

def check_platforms():
    conn = sqlite3.connect('assets/database/libretrodb.sqlite')
    c = conn.cursor()
    
    print("Platforms in libretrodb.sqlite:")
    c.execute("SELECT id, name FROM platforms WHERE name LIKE '%Nintendo%' OR name LIKE '%MAME%' OR name LIKE '%Neo Geo%'")
    rows = c.fetchall()
    for row in rows:
        print(f"ID: {row[0]} | Name: {row[1]}")
        
    conn.close()

if __name__ == "__main__":
    check_platforms()
