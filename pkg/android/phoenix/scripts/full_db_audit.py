import sqlite3
import os

db_path = r'pkg/android/phoenix/assets/database/libretrodb.sqlite'
if not os.path.exists(db_path):
    print("Database not found!")
    exit(1)

conn = sqlite3.connect(db_path)
c = conn.cursor()

c.execute("SELECT name FROM sqlite_master WHERE type='table'")
tables = [t[0] for t in c.fetchall()]

print("--- FULL DATABASE SCHEMA AUDIT ---")
for table in tables:
    c.execute(f"PRAGMA table_info({table})")
    cols = [col[1] for col in c.fetchall()]
    print(f"Table: {table}")
    print(f"Columns: {cols}")
    
    # Sample a few rows to see content
    c.execute(f"SELECT * FROM {table} LIMIT 2")
    sample = c.fetchall()
    print(f"Sample: {sample}")
    print("-" * 30)

conn.close()
