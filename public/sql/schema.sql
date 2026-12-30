CREATE TABLE IF NOT EXISTS meta_info (
    `key`   VARCHAR(64) PRIMARY KEY,
    value VARCHAR(255) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO meta_info (`key`, value) VALUES ('schema_version', '7')
    ON DUPLICATE KEY UPDATE value = VALUES(value);

CREATE TABLE IF NOT EXISTS users (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    hash        VARCHAR(64)  NOT NULL UNIQUE,
    is_admin    TINYINT(1)   NOT NULL DEFAULT 0,
    profile_image VARCHAR(255) DEFAULT NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS shopping_lists (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    uuid        CHAR(36)     DEFAULT NULL,
    catalog     VARCHAR(32)  DEFAULT NULL,
    UNIQUE KEY uq_shopping_lists_uuid (uuid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS shopping_list_items (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    list_id     INT          NOT NULL,
    user_id     INT          DEFAULT NULL,
    name        VARCHAR(255) NOT NULL,
    amount      INT          NOT NULL DEFAULT 1,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    uuid        CHAR(36)     DEFAULT NULL,
    UNIQUE KEY uq_shopping_list_items_uuid (uuid),
    CONSTRAINT fk_shopping_list_items_list
        FOREIGN KEY (list_id) REFERENCES shopping_lists(id) ON DELETE CASCADE,
    CONSTRAINT fk_shopping_list_items_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL,
    INDEX idx_shopping_list_items_list (list_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS shopping_item_usage (
    list_id     INT          NOT NULL,
    name        VARCHAR(255) NOT NULL,
    usage_count INT          NOT NULL DEFAULT 1,
    last_added_at DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (list_id, name),
    CONSTRAINT fk_shopping_item_usage_list
        FOREIGN KEY (list_id) REFERENCES shopping_lists(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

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

CREATE TABLE IF NOT EXISTS push_devices (
    id          VARCHAR(64)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL PRIMARY KEY,
    user_id     INT          NOT NULL,
    seen_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_push_devices_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS push_token (
    id          TINYINT      NOT NULL PRIMARY KEY,
    token       TEXT         NOT NULL,
    expires_at  DATETIME     NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
