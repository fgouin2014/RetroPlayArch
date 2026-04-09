import sqlite3

db_path = r'pkg/android/phoenix/assets/database/libretrodb_v2.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

print("Auditing Platform Mismatches in games_v2...")

# Search for GBA games misclassified as Nintendo DS
# We'll look for common GBA keywords in the name but with platform_id/name of DS
query = """
SELECT name, platform_name, md5 
FROM games_v2 
WHERE platform_name = 'Nintendo DS' 
AND (name LIKE '%Advance%' OR name LIKE '%(GBA)%')
LIMIT 20
"""

c.execute(query)
results = c.fetchall()

if not results:
    print("No obvious GBA-keyword games found under 'Nintendo DS'.")
else:
    print(f"Found {len(results)} potential mismatches:")
    for name, plat, md5 in results:
        print(f" - [!] {name} | Plat: {plat} | MD5: {md5}")

# Check "Final Fantasy" collisions
print("\nChecking 'Final Fantasy' entries across all platforms:")
c.execute("SELECT name, platform_name FROM games_v2 WHERE name LIKE 'Final Fantasy%' GROUP BY platform_name, name LIMIT 20")
for name, plat in c.fetchall():
    print(f" - {name} ({plat})")

conn.close()
