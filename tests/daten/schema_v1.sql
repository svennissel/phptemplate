-- Schema-Version 1: Ausgangspunkt für den Migrationstest. Nicht verändern.
CREATE TABLE meta_info (`key` VARCHAR(64) PRIMARY KEY, value VARCHAR(255) NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO meta_info (`key`, value) VALUES ('schema_version', '1');
CREATE TABLE users (
    id INT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(120) NOT NULL, hash VARCHAR(64) NOT NULL UNIQUE,
    is_admin TINYINT(1) NOT NULL DEFAULT 0, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE shopping_lists (
    id INT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(120) NOT NULL, created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE shopping_list_items (
    id INT AUTO_INCREMENT PRIMARY KEY, list_id INT NOT NULL, name VARCHAR(255) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_shopping_list_items_list FOREIGN KEY (list_id) REFERENCES shopping_lists(id) ON DELETE CASCADE,
    INDEX idx_shopping_list_items_list (list_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO users (name, hash, is_admin) VALUES ('Alt', 'alter-nutzer', 1);
INSERT INTO shopping_lists (name) VALUES ('Alte Liste');
INSERT INTO shopping_list_items (list_id, name) VALUES (1, 'Alter Eintrag');
