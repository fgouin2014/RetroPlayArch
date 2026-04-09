import sqlite3
import os

BASE_DIR = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix'
DB_PATH = os.path.join(BASE_DIR, 'assets', 'database', 'libretrodb_v2.sqlite')
SRC_DB_PATH = os.path.join(BASE_DIR, 'assets', 'database', 'libretrodb.sqlite')

def audit_v2():
    print(f"--- Auditing V2 Database: {DB_PATH} ---")
    conn = sqlite3.connect(DB_PATH)
    c = conn.cursor()

    # 1. Distribution of 'Final Fantasy'
    print("\n[Audit 1] Distribution of 'Final Fantasy' by platform:")
    c.execute("SELECT platform_name, COUNT(*) FROM games_v2 WHERE name LIKE 'Final Fantasy%' GROUP BY platform_name")
    for row in c.fetchall():
        print(f"  - {row[0]}: {row[1]} entries")
    
    # 2. Check for GBA games under DS by name clues
    print("\n[Audit 2] Checking for suspicious 'Advance' names in 'Nintendo DS' platform:")
    c.execute("SELECT name, platform_name FROM games_v2 WHERE platform_name = 'Nintendo DS' AND name LIKE '%Advance%' LIMIT 10")
    for row in c.fetchall():
        print(f"  - [!] {row[0]} | Classified as: {row[1]}")

    conn.close()

def audit_src():
    print(f"\n--- Auditing Source LibRetroDB: {SRC_DB_PATH} ---")
    conn = sqlite3.connect(SRC_DB_PATH)
    c = conn.cursor()

    # Verify indices
    c.execute("SELECT * FROM games LIMIT 1")
    row = c.fetchone()
    if row:
        print("\n[Audit 3] Source Games row sample (indices):")
        for i, val in enumerate(row):
            print(f"  {i}: {val}")
    
    # Check "Final Fantasy" distribution in source
    print("\n[Audit 4] Source FF distribution:")
    query = """
    SELECT p.name, COUNT(*) 
    FROM games g 
    JOIN platforms p ON g.platform_id = p.id 
    WHERE g.full_name LIKE 'Final Fantasy%' 
    GROUP BY p.id
    """
    c.execute(query)
    for row in c.fetchall():
        print(f"  - {row[0]}: {row[1]} entries")

    conn.close()

if __name__ == "__main__":
    audit_v2()
    audit_src()
