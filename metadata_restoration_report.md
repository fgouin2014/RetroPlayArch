# Metadata Restoration Report - 2026-03-22

Performed a manual restoration of ScreenScraper metadata from the `backups/PhoenixLibrary_20260319.db` backup into the live `PhoenixLibrary` database on the connected Android device.

## Statistics
- **Target Context**: Live database from device (pulled via ADB).
- **Matching Key**: SHA-256/MD5 hash validation.
- **Results**: **4,903 games** successfully restored with full description, genre, developer, and release data.
- **Cache**: Synchronized the `rom_metadata` (MD5 Cache) table to prevent future redundant scrapes.

## Operation Details
1. Pulled live DB using `run-as com.retroplayarch`.
2. Executed SQL restoration using `UPDATE FROM` strategy on MD5 matches.
3. Verified restoration (0 -> 4,903 scraped games in live DB).
4. Pushed restored DB back to internal storage.
