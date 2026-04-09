import sqlite3
db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()
c.execute("SELECT name FROM platforms ORDER BY name")
for row in c.fetchall():
    print(row[0])
conn.close()
