import sqlite3

def check():
    db_source = 'C:/androidProject/RetroPlayArch/backups/PhoenixRestorer_Fixed.db'
    db_target = 'c:/androidProject/RetroPlayArch/pkg/android/phoenix/PhoenixLibrary_from_phone.db'
    
    for label, db in [("Source (Fixed)", db_source), ("Target (From Phone)", db_target)]:
        print(f"\nChecking {label}: {db}")
        try:
            conn = sqlite3.connect(db)
            c = conn.cursor()
            c.execute("SELECT count(*) FROM games WHERE system LIKE '%Nintendo Entertainment System%'")
            total = c.fetchone()[0]
            c.execute("SELECT count(*) FROM games WHERE system LIKE '%Nintendo Entertainment System%' AND description IS NOT NULL AND description != ''")
            desc = c.fetchone()[0]
            print(f"Total NES: {total}, With Descriptions: {desc}")
            conn.close()
        except Exception as e:
            print(f"Error checking {db}: {e}")

if __name__ == "__main__":
    check()
