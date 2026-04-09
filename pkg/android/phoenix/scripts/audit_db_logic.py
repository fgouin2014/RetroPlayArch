import sqlite3
import os

# Using absolute paths to be safe
BASE_DIR = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix'
DB_PATH = os.path.join(BASE_DIR, 'assets', 'database', 'libretrodb_v2.sqlite')
SRC_DB_PATH = os.path.join(BASE_DIR, 'assets', 'database', 'libretrodb.sqlite')

def audit_v2():
    print(f"--- Auditing V2 Database: {DB_PATH} ---")
    if not os.path.exists(DB_PATH):
        print(f"Error: {DB_PATH} not found.")
        return

    conn = sqlite3.connect(DB_PATH)
    c = conn.cursor()

    # 1. Check for GBA games under NDS
    print("\n[Audit 1] Looking for GBA games misclassified as 'Nintendo DS'...")
    # Common GBA markers in name/filename metadata
    c.execute("""
        SELECT name, platform_name, md5 
        FROM games_v2 
        WHERE platform_name = 'Nintendo DS' 
        AND (name LIKE '%Advance%' OR name LIKE '%(GBA)%')
        LIMIT 10
    """)
    rows = c.fetchall()
    if rows:
        for row in rows:
            print(f"  !! COLLISION: {row[0]} is labeled as {row[1]}")
    else:
        print("  No obvious 'Advance' vs 'DS' text collisions in first 1000 rows.")

    # 2. Check for "Final Fantasy" distribution
    print("\n[Audit 2] Distribution of 'Final Fantasy' by platform:")
    c.execute("""
        SELECT platform_name, COUNT(*) 
        FROM games_v2 
        WHERE name LIKE 'Final Fantasy%' 
        GROUP BY platform_name
    """)
    for row in c.fetchall():
        print(f"  - {row[0]}: {row[1]} entries")

    conn.close()

def audit_src():
    print(f"\n--- Auditing Source LibRetroDB: {SRC_DB_PATH} ---")
    if not os.path.exists(SRC_DB_PATH):
        print(f"Error: {SRC_DB_PATH} not found.")
        return

    conn = sqlite3.connect(SRC_DB_PATH)
    c = conn.cursor()

    # Check platforms table structure
    c.execute("PRAGMA table_info(platforms)")
    info = c.fetchall()
    print("\n[Audit 3] Platforms table columns:")
    for col in info:
        print(f"  - {col[1]} ({col[2]})")

    # Check games table platform/manufacturer link
    print("\n[Audit 4] Sample Game links (name, platform_id, manufacturer_id):")
    c.execute("SELECT name, platform_id, manufacturer_id FROM games LIMIT 5")
    for row in c.fetchall():
        print(f"  - {row[0]} | PlatID: {row[1]} | ManuID: {row[2]}")

    conn.close()

if __name__ == "__main__":
    audit_v2()
    audit_src()
