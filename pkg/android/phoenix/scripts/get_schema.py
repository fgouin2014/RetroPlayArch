import sqlite3
db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()
c.execute("PRAGMA table_info(roms)")
print("ROMS:", c.fetchall())
c.execute("PRAGMA table_info(games)")
print("GAMES:", c.fetchall())
conn.close()
