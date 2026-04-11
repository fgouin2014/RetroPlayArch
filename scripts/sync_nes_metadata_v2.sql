-- Synchronize metadata with COALESCE to handle NOT NULL constraints
UPDATE games 
SET 
    description = COALESCE((SELECT synopsis FROM rom_metadata WHERE rom_metadata.md5 = games.md5 AND rom_metadata.systemeId = 0), description),
    genre = COALESCE((SELECT genre FROM rom_metadata WHERE rom_metadata.md5 = games.md5 AND rom_metadata.systemeId = 0), genre),
    developer = COALESCE((SELECT developpeur FROM rom_metadata WHERE rom_metadata.md5 = games.md5 AND rom_metadata.systemeId = 0), developer),
    publisher = COALESCE((SELECT editeur FROM rom_metadata WHERE rom_metadata.md5 = games.md5 AND rom_metadata.systemeId = 0), publisher)
WHERE 
    system = 'Nintendo - Nintendo Entertainment System'
    AND md5 IN (SELECT md5 FROM rom_metadata WHERE systemeId = 0);

-- Second pass: Ensure NO columns are NULL if they are still NULL (extra safety)
UPDATE games 
SET 
    description = IFNULL(description, ''),
    genre = IFNULL(genre, ''),
    developer = IFNULL(developer, ''),
    publisher = IFNULL(publisher, '')
WHERE 
    system = 'Nintendo - Nintendo Entertainment System';

-- Clean HTML
UPDATE games SET description = REPLACE(description, '&quot;', '"') WHERE system = 'Nintendo - Nintendo Entertainment System';
UPDATE games SET description = REPLACE(description, '&apos;', "'") WHERE system = 'Nintendo - Nintendo Entertainment System';
UPDATE games SET description = REPLACE(description, '&amp;', "&") WHERE system = 'Nintendo - Nintendo Entertainment System';
