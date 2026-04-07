import sqlite3

def verify_nintendo():
    conn = sqlite3.connect('assets/database/libretrodb.sqlite')
    c = conn.cursor()
    c.execute("""
        SELECT p.name, COUNT(*) 
        FROM games g 
        JOIN platforms p ON g.platform_id = p.id 
        WHERE g.users IS NOT NULL AND p.name LIKE '%Nintendo%'
        GROUP BY p.name
    """)
    results = c.fetchall()
    print(f"Nintendo Players Metadata Summary:")
    for platform, count in results:
        print(f"- {platform}: {count} games with player info")
    conn.close()

if __name__ == "__main__":
    verify_nintendo()
