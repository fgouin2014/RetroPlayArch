import sqlite3

db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

print("Checking sample JOIN by Name to verify structure...")
c.execute("""
    SELECT r.name, g.full_name, r.id, g.id, r.serial_id, g.serial_id 
    FROM roms r 
    JOIN games g ON r.serial_id = g.serial_id 
    WHERE r.serial_id IS NOT NULL AND r.serial_id != '' 
    LIMIT 5
""")
print("JOIN by Serial:", c.fetchall())

c.execute("""
    SELECT r.name, g.full_name, r.id, g.id 
    FROM roms r 
    JOIN games g ON r.id = g.id 
    LIMIT 5
""")
print("JOIN by ID:", c.fetchall())

conn.close()
