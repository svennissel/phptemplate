-- Einkaufzettel mit fester Produktauswahl (docs/entscheidungen/0006). Jede Anweisung ist wiederholbar.
ALTER TABLE shopping_lists ADD COLUMN IF NOT EXISTS catalog VARCHAR(32) DEFAULT NULL;

UPDATE meta_info SET value = '7' WHERE `key` = 'schema_version';
