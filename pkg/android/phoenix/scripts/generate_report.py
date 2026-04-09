import sqlite3

db_path = r'pkg/android/phoenix/assets/database/libretrodb_v2.sqlite'
source_db = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'

conn_v2 = sqlite3.connect(db_path)
c_v2 = conn_v2.cursor()

conn_src = sqlite3.connect(source_db)
c_src = conn_src.cursor()

# Get platform names for reporting
c_src.execute("SELECT id, name FROM platforms")
plat_names = {row[0]: row[1] for row in c_src.fetchall()}

print("# Multi-Console Validation Report (v2.0)")
print("| Platform | Matched Games (v2.0) | Status |")
print("| :--- | :--- | :--- |")

for plat_id, plat_name in plat_names.items():
    c_v2.execute("SELECT COUNT(*) FROM games_v2 WHERE platform_id = ?", (plat_id,))
    matched = c_v2.fetchone()[0]
    
    if matched > 0:
        status = "✅ OK" if matched > 50 else "⚠️ Partial"
        print(f"| {plat_name} | {matched} | {status} |")

conn_v2.close()
conn_src.close()
