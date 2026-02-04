import sqlite3
import os

DB_PATH = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\game_database.db'

def examine_db():
    if not os.path.exists(DB_PATH):
        print(f"Database not found at {DB_PATH}")
        return

    conn = sqlite3.connect(DB_PATH)
    cursor = conn.cursor()

    try:
        # Check table names
        cursor.execute("SELECT name FROM sqlite_master WHERE type='table';")
        tables = cursor.fetchall()
        print(f"Tables: {tables}")

        # Check schema of games table
        print("\n--- Schema of 'games' table ---")
        cursor.execute("PRAGMA table_info(games);")
        columns = cursor.fetchall()
        for col in columns:
            print(f"  {col[1]} ({col[2]})")

        # Query based on available columns
        col_names = [col[1] for col in columns]
        
        has_buttons = 'arcadeButtons' in col_names
        has_players = 'players' in col_names
        
        if not has_players:
             print("\nCRITICAL: 'players' column missing!")
             return

        query_parts = ["players = ''", "players IS NULL"]
        if has_buttons:
             query_parts.insert(0, "arcadeButtons = 0")
        
        query = f"SELECT title, system, players, {('arcadeButtons' if has_buttons else '\"N/A\"')}, path FROM games WHERE {' OR '.join(query_parts)} LIMIT 50;"
        print(f"\nExecuting: {query}")
        
        cursor.execute(query)
        rows = cursor.fetchall()
        
        print(f"\nFound {len(rows)} problematic entries (showing first 50):")
        print(f"{'Title':<30} | {'ROM':<12} | {'Players':<8} | {'Buttons':<8}")
        print("-" * 75)
        for row in rows:
            title, system, players, buttons, path = row
            rom_name = os.path.basename(path).split('.')[0] if path else "N/A"
            players_str = str(players) if players else "EMPTY"
            print(f"{str(title)[:30]:<30} | {rom_name:<12} | {players_str:<8} | {buttons:<8}")

        # Count per system
        print("\n--- Games per System ---")
        cursor.execute("SELECT system, COUNT(*) FROM games GROUP BY system ORDER BY COUNT(*) DESC")
        systems = cursor.fetchall()
        for sys_name, count in systems:
            # Check problematic ones for this system
            cursor.execute(f"SELECT COUNT(*) FROM games WHERE system = ? AND (players = '' OR players IS NULL)", (sys_name,))
            missing = cursor.fetchone()[0]
            print(f"  {sys_name:<30}: {count:>5} games ({missing:>5} with missing players)")

    except Exception as e:
        print(f"Error querying database: {e}")
    finally:
        conn.close()

if __name__ == "__main__":
    examine_db()
