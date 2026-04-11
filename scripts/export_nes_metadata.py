import sqlite3
import os

def export_nes_metadata(db_path, output_sql_path):
    print(f"Connecting to {db_path}...")
    try:
        conn = sqlite3.connect(db_path)
        cursor = conn.cursor()
        
        # We target systemeId 0 (NES)
        # We extract all columns to match the new RomMetadataEntity
        # titre, developpeur, editeur, dateSortie, genre, synopsis, systemeId, lastUpdated
        query = """
        SELECT md5, titre, developpeur, editeur, dateSortie, genre, synopsis, systemeId, lastUpdated 
        FROM rom_metadata 
        WHERE systemeId = 0
        """
        
        cursor.execute(query)
        rows = cursor.fetchall()
        
        print(f"Found {len(rows)} NES metadata entries.")
        
        with open(output_sql_path, 'w', encoding='utf-8') as f:
            f.write("-- Migration script for NES Metadata\n")
            f.write("-- Matches via MD5\n\n")
            
            for row in rows:
                # Escape single quotes for SQL
                safe_row = [str(val).replace("'", "''") if val is not None else 'NULL' for val in row]
                
                # Format: INSERT OR REPLACE INTO rom_metadata (md5, titre, developpeur, editeur, dateSortie, genre, synopsis, systemeId, lastUpdated)
                # VALUES ('md5', 'titre', ...)
                sql = (
                    f"INSERT OR REPLACE INTO rom_metadata "
                    f"(md5, titre, developpeur, editeur, dateSortie, genre, synopsis, systemeId, lastUpdated) "
                    f"VALUES ("
                    f"'{safe_row[0]}', " # md5
                    f"'{safe_row[1]}', " # titre
                    f"'{safe_row[2]}', " # developpeur
                    f"'{safe_row[3]}', " # editeur
                    f"'{safe_row[4]}', " # dateSortie
                    f"'{safe_row[5]}', " # genre
                    f"'{safe_row[6]}', " # synopsis
                    f"{safe_row[7]}, "   # systemeId (integer)
                    f"{safe_row[8]}"     # lastUpdated (integer)
                    f");\n"
                )
                # Cleanup 'NULL' strings (remove quotes)
                sql = sql.replace("'NULL'", "NULL")
                f.write(sql)
                
        print(f"Successfully generated {output_sql_path}")
        conn.close()
        
    except Exception as e:
        print(f"Error during export: {e}")

if __name__ == "__main__":
    export_nes_metadata("tmp/PhoenixLibrary3.db", "migrate_nes_metadata.sql")
