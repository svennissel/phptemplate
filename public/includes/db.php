<?php
require_once __DIR__ . '/../config.php';

function readSchemaVersion(PDO $pdo): int {
    return (int)$pdo->query("SELECT value FROM meta_info WHERE `key` = 'schema_version'")->fetchColumn();
}

/**
 * Spielt fehlende Migrationen ein. Eine Sperre verhindert, dass gleichzeitige Requests dieselbe Migration ausführen.
 */
function migrateDatabase(PDO $pdo): void {
    $migrationFile = static fn(int $version): string => __DIR__ . '/../sql/migration_v' . $version . '.sql';

    $version = readSchemaVersion($pdo);
    if ($version === 0 || !file_exists($migrationFile($version + 1))) {
        return;
    }
    $lock = $pdo->query("SELECT GET_LOCK(CONCAT('einkauf_migration_', DATABASE()), 30)");
    if ((int)$lock->fetchColumn() !== 1) {
        throw new PDOException('Migration ist gesperrt.');
    }
    // Dateien mit mehreren Anweisungen gehen nur mit emulierten Prepared Statements.
    $pdo->setAttribute(PDO::ATTR_EMULATE_PREPARES, true);
    try {
        $version = readSchemaVersion($pdo);
        while (file_exists($migrationFile($version + 1))) {
            $version++;
            // Alle Ergebnisse abholen: Nur so fallen Fehler nach der ersten Anweisung auf.
            $result = $pdo->query((string)file_get_contents($migrationFile($version)));
            while ($result->nextRowset()) { /* nächste Anweisung */ }
            $result->closeCursor();
            $stmt = $pdo->prepare("UPDATE meta_info SET value = ? WHERE `key` = 'schema_version'");
            $stmt->execute([(string)$version]);
        }
    } finally {
        $pdo->setAttribute(PDO::ATTR_EMULATE_PREPARES, false);
        $pdo->query("SELECT RELEASE_LOCK(CONCAT('einkauf_migration_', DATABASE()))")->fetchColumn();
    }
}

/**
 * Globale PDO-Instanz für die MySQL-Datenbankverbindung.
 *
 * @var PDO $pdo
 */
try {
    $dsn = 'mysql:host=' . DATABASE_HOST . ';dbname=' . DATABASE . ';charset=utf8mb4';
    $pdo = new PDO($dsn, DATABASE_USER, DATABASE_PASSWORD, [
        PDO::ATTR_ERRMODE            => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
        PDO::ATTR_EMULATE_PREPARES   => false,
    ]);

    migrateDatabase($pdo);
} catch (PDOException $e) {
    error_log((string)$e);
    http_response_code(500);
    exit('Datenbankverbindung fehlgeschlagen.');
}
