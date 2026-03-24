import sqlite3

DB_PATH = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\game_database.db'

def debug():
    conn = sqlite3.connect(DB_PATH)
    cursor = conn.cursor()
    
    # Check if arcadeButtons column exists
    cursor.execute("PRAGMA table_info(games)")
    columns = [row[1] for row in cursor.fetchall()]
    has_buttons = 'arcadeButtons' in columns
    
    query = f"SELECT title, dbName, players, {('arcadeButtons' if has_buttons else '\"N/A\"')}, path FROM games WHERE title LIKE '%Metamoqester%' OR title LIKE '%Sailor Moon%'"
    cursor.execute(query)
    rows = cursor.fetchall()
    
    for row in rows:
        print(f"Title: {row[0]}")
        print(f"  dbName: {row[1]}")
        print(f"  players: '{row[2]}'")
        print(f"  buttons: {row[3]}")
        print(f"  path: {row[4]}")
        print("-" * 20)
    
    conn.close()

if __name__ == "__main__":
    debug()
