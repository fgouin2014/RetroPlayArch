import sqlite3
db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

c.execute("SELECT name FROM sqlite_master WHERE type='table'")
tables = [t[0] for t in c.fetchall()]

for t in tables:
    c.execute(f"PRAGMA table_info({t})")
    cols = [col[1] for col in c.fetchall()]
    if 'md5' in [cl.lower() for cl in cols]:
        print(f"Table '{t}' HAS MD5 column.")
    if 'crc' in [cl.lower() for cl in cols]:
        print(f"Table '{t}' HAS CRC column.")

print("\n--- Games Table Detailed Check ---")
c.execute("PRAGMA table_info(games)")
for col in c.fetchall():
    print(f"Game Column: {col[1]} ({col[2]})")

conn.close()
