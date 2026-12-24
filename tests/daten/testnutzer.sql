-- Testnutzer für Testumgebung und lokale Entwicklung (nie auf dem Server einspielen).
INSERT INTO users (name, hash, is_admin) VALUES ('Test User', 'test-user-hash-123456', 0);
INSERT INTO users (name, hash, is_admin) VALUES ('Admin User', 'admin-user-hash-123456', 1);
