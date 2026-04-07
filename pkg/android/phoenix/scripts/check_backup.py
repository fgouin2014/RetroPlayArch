import sqlite3

def check():
    db_current = 'c:/androidProject/RetroPlayArch/pkg/android/phoenix/PhoenixLibrary.db'
    db_backup = 'c:/androidProject/RetroPlayArch/pkg/android/phoenix/PhoenixLibrary_AutoBackup.db'
    
    for db in [db_current, db_backup]:
        print(f"\nChecking: {db}")
        conn = sqlite3.connect(db)
        c = conn.cursor()
        c.execute("SELECT count(*) FROM games WHERE system LIKE '%Nintendo Entertainment System%'")
        total = c.fetchone()[0]
        c.execute("SELECT count(*) FROM games WHERE system LIKE '%Nintendo Entertainment System%' AND description IS NOT NULL AND description != ''")
        desc = c.fetchone()[0]
        print(f"Total: {total}, With Descriptions: {desc}")
        conn.close()

if __name__ == "__main__":
    check()
