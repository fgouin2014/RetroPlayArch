import sqlite3
import os

db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'

if not os.path.exists(db_path):
    print(f"Error: {db_path} not found")
    exit(1)

conn = sqlite3.connect(db_path)
cursor = conn.cursor()

# Get all tables
cursor.execute("SELECT name FROM sqlite_master WHERE type='table';")
tables = cursor.fetchall()

print("Tables in libretrodb.sqlite:")
for table in tables:
    print(f"- {table[0]}")
    # Get columns for each table
    cursor.execute(f"PRAGMA table_info({table[0]})")
    cols = cursor.fetchall()
    for col in cols:
        print(f"  - {col[1]} ({col[2]})")

conn.close()
