import sqlite3
import os
import shutil

# Chemins absolus
DB_TARGET = 'c:/androidProject/RetroPlayArch/pkg/android/phoenix/PhoenixLibrary_from_phone.db'
DB_SOURCE = 'C:/androidProject/RetroPlayArch/backups/PhoenixRestorer_Fixed.db'

def restore():
    print(f"Target: {DB_TARGET}")
    print(f"Source: {DB_SOURCE}")
    
    if not os.path.exists(DB_SOURCE):
        print(f"ERROR: Source database not found at {DB_SOURCE}")
        return

    # 1. Backup de pré-précaution
    try:
        shutil.copy2(DB_TARGET, DB_TARGET + ".bak")
        print(f"Safety backup created: {DB_TARGET}.bak")
    except Exception as e:
        print(f"Warning: Could not create safety backup (maybe already exists or locked?): {e}")

    conn = sqlite3.connect(DB_TARGET)
    cursor = conn.cursor()

    try:
        # 2. Attacher la base de données de secours
        cursor.execute(f"ATTACH DATABASE '{DB_SOURCE}' AS backup")
        
        # 3. Mise à jour ciblée
        # On ne met à jour que les colonnes liées à ScreenScraper pour la NES
        # On fait la jointure sur le 'path' qui est l'identifiant unique du fichier
        query = """
        UPDATE games
        SET 
            description = (SELECT b.description FROM backup.games b WHERE b.path = games.path),
            genre = (SELECT b.genre FROM backup.games b WHERE b.path = games.path),
            rating = (SELECT b.rating FROM backup.games b WHERE b.path = games.path),
            remoteStatus = (SELECT b.remoteStatus FROM backup.games b WHERE b.path = games.path),
            enrichedAt = (SELECT b.enrichedAt FROM backup.games b WHERE b.path = games.path)
        WHERE system LIKE '%Nintendo Entertainment System%'
        AND EXISTS (SELECT 1 FROM backup.games b WHERE b.path = games.path AND b.description IS NOT NULL AND b.description != '')
        """
        
        print("Restoring ScreenScraper descriptions for NES games...")
        cursor.execute(query)
        affected = cursor.rowcount
        conn.commit()
        print(f"Successfully restored metadata for {affected} NES games.")

    except Exception as e:
        print(f"Error during restoration: {e}")
        conn.rollback()
    finally:
        conn.close()

if __name__ == "__main__":
    restore()
