-- Push über Firebase (docs/entscheidungen/0005). Jede Anweisung ist wiederholbar.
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

UPDATE meta_info SET value = '6' WHERE `key` = 'schema_version';
