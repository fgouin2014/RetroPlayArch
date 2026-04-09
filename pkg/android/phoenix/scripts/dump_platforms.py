import sqlite3

db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

print("Platform List:")
c.execute("SELECT id, name FROM platforms ORDER BY name")
for row in c.fetchall():
    print(f"- [{row[0]}] {row[1]}")

conn.close()
