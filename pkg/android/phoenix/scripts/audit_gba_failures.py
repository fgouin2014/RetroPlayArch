import sqlite3
import os

db_path = r"c:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb_v2.sqlite"

def audit_gba():
    if not os.path.exists(db_path):
        print(f"Error: DB not found at {db_path}")
        return

    conn = sqlite3.connect(db_path)
    cursor = conn.cursor()

    # GBA is platform 73
    platform_id = 73
    
    targets = [
        "%Castlevania%",
        "%Metroid Fusion%",
        "%Final Fantasy%",
        "%Game & Watch%"
    ]

    print(f"--- Auditing GBA (Platform {platform_id}) ---")
    
    for pattern in targets:
        print(f"\nSearching for: {pattern}")
        cursor.execute("""
            SELECT id, name, display_name, md5, release_year, manufacturer 
            FROM games_v2 
            WHERE platform_id = ? AND (name LIKE ? OR display_name LIKE ?)
        """, (platform_id, pattern, pattern))
        
        rows = cursor.fetchall()
        if not rows:
            print("  [!] NO RESULTS FOUND")
        else:
            print(f"  Found {len(rows)} results:")
            for row in rows[:10]: # Limit to 10 per category
                print(f"    - ID: {row[0]} | Name: {row[1]} | Display: {row[2]}")
                print(f"      MD5: {row[3]} | Year: {row[4]} | Mfr: {row[5]}")
            if len(rows) > 10:
                print(f"    ... and {len(rows)-10} more.")

    conn.close()

if __name__ == "__main__":
    audit_gba()
