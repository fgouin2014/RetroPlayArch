import sqlite3
import os

def repair_db(input_path, output_path):
    print(f"Repairing {input_path}...")
    with open(input_path, 'rb') as f:
        data = f.read()
    
    # Check for UTF-16 BOM (FF FE)
    if data.startswith(b'\xff\xfe'):
        print("Detected UTF-16 BOM. Stripping first 2 bytes.")
        data = data[2:]
    
    # If the doubling happened (every byte followed by \x00)
    # This is a common corruption if a binary file is saved as UTF-16
    if data[1:10:2] == b'\x00\x00\x00\x00\x00':
        print("Detected byte doubling (UTF-16 encoding of binary). Attempting recovery...")
        data = data[::2]
        
    with open(output_path, 'wb') as f:
        f.write(data)
    print(f"Saved candidate to {output_path}")

def inspect_db(path):
    try:
        conn = sqlite3.connect(path)
        cursor = conn.cursor()
        cursor.execute("SELECT name FROM sqlite_master WHERE type='table';")
        tables = cursor.fetchall()
        print(f"Tables in {path}: {tables}")
        for table in tables:
            t_name = table[0]
            cursor.execute(f"PRAGMA table_info({t_name});")
            print(f"  Columns in {t_name}: {[c[1] for c in cursor.fetchall()]}")
        conn.close()
    except Exception as e:
        print(f"Failed to inspect {path}: {e}")

if __name__ == "__main__":
    repair_db("PhoenixLibrary.db", "PhoenixLibrary_fixed.db")
    inspect_db("PhoenixLibrary_fixed.db")
