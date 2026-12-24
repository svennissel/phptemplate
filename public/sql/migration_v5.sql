-- Vom Gerät vergebene IDs und Wiedererkennung bereits verarbeiteter Änderungen (docs/entscheidungen/0003).
-- Jede Anweisung ist wiederholbar, falls die Migration unterbrochen wird.
-- uuid darf leer sein, damit älterer Code weiterhin Einträge anlegen kann.
ALTER TABLE shopping_lists ADD COLUMN IF NOT EXISTS uuid CHAR(36) DEFAULT NULL, ADD UNIQUE KEY IF NOT EXISTS uq_shopping_lists_uuid (uuid);
ALTER TABLE shopping_list_items ADD COLUMN IF NOT EXISTS uuid CHAR(36) DEFAULT NULL, ADD UNIQUE KEY IF NOT EXISTS uq_shopping_list_items_uuid (uuid);
UPDATE shopping_lists SET uuid = UUID() WHERE uuid IS NULL;
UPDATE shopping_list_items SET uuid = UUID() WHERE uuid IS NULL;
CREATE TABLE IF NOT EXISTS applied_operations (
    op_id       CHAR(36)     NOT NULL PRIMARY KEY,
    user_id     INT          DEFAULT NULL,
    status      VARCHAR(16)  NOT NULL,
    item_uuid   CHAR(36)     DEFAULT NULL,
    target_uuid CHAR(36)     DEFAULT NULL,
    applied_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_applied_operations_item (item_uuid),
    INDEX idx_applied_operations_applied_at (applied_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

UPDATE meta_info SET value = '5' WHERE `key` = 'schema_version';
