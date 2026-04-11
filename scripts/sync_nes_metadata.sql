-- Synchronize metadata from rom_metadata to games table for NES
UPDATE games 
SET 
    description = (SELECT synopsis FROM rom_metadata WHERE rom_metadata.md5 = games.md5 AND rom_metadata.systemeId = 0),
    genre = (SELECT genre FROM rom_metadata WHERE rom_metadata.md5 = games.md5 AND rom_metadata.systemeId = 0),
    developer = (SELECT developpeur FROM rom_metadata WHERE rom_metadata.md5 = games.md5 AND rom_metadata.systemeId = 0),
    publisher = (SELECT editeur FROM rom_metadata WHERE rom_metadata.md5 = games.md5 AND rom_metadata.systemeId = 0)
WHERE 
    system = 'Nintendo - Nintendo Entertainment System';

-- Clean HTML entities if present (optional but recommended for Phoenix)
UPDATE games 
SET description = REPLACE(description, '&quot;', '"') 
WHERE system = 'Nintendo - Nintendo Entertainment System' AND description LIKE '%&quot;%';

UPDATE games 
SET description = REPLACE(description, '&apos;', "'") 
WHERE system = 'Nintendo - Nintendo Entertainment System' AND description LIKE '%&apos;%';
