<?php
/**
 * Hilfsfunktionen für Einkaufzettel (shopping lists).
 */
require_once __DIR__ . '/db.php';
require_once __DIR__ . '/push.php';

/**
 * Lädt alle Einkaufzettel (id, name) sortiert nach Erstellungsdatum.
 *
 * @return array<int, array{id:int, name:string}>
 */
function getShoppingLists(): array {
    global $pdo;
    $stmt = $pdo->query('SELECT id, name FROM shopping_lists ORDER BY created_at ASC, id ASC');
    return $stmt->fetchAll();
}

/**
 * Lädt einen Einkaufzettel anhand der ID.
 *
 * @return array{id:int, name:string}|null
 */
function getShoppingList(int $id): ?array {
    global $pdo;
    $stmt = $pdo->prepare('SELECT id, name FROM shopping_lists WHERE id = ?');
    $stmt->execute([$id]);
    $list = $stmt->fetch();
    return $list ?: null;
}

/**
 * Lädt alle Einträge eines Einkaufzettels.
 *
 * @return array<int, array{id:int, name:string, amount:int}>
 */
function getShoppingListItems(int $listId): array {
    global $pdo;
    $stmt = $pdo->prepare('SELECT id, name, amount FROM shopping_list_items WHERE list_id = ? ORDER BY created_at ASC, id ASC');
    $stmt->execute([$listId]);
    return $stmt->fetchAll();
}

/** Höchste Menge und Namenslängen passend zum Datenbankschema. */
const MAX_AMOUNT = 9999;
const MAX_ITEM_NAME = 255;
const MAX_LIST_NAME = 120;

/** Erzeugt eine zufällige UUID (Version 4). */
function createUuid(): string {
    $bytes = random_bytes(16);
    $bytes[6] = chr((ord($bytes[6]) & 0x0f) | 0x40);
    $bytes[8] = chr((ord($bytes[8]) & 0x3f) | 0x80);
    return vsprintf('%s%s-%s-%s-%s-%s%s%s', str_split(bin2hex($bytes), 4));
}

/** Entfernt Leerzeichen am Rand und fasst mehrfache zusammen. */
function normalizeItemName(string $name): string {
    return trim((string)preg_replace('/\s+/u', ' ', $name));
}

/**
 * Vergleichsschlüssel: Groß-/Kleinschreibung egal, Umlaute verschieden. Bewusst nicht in SQL, weil die
 * Datenbank-Sortierung „Öl“ und „Ol“ gleichsetzt. Muss zu itemKey() in js/start.js und in der Android-App passen.
 */
function itemKey(string $name): string {
    return mb_strtolower(normalizeItemName($name), 'UTF-8');
}

/**
 * Führt eine Funktion in einer Transaktion aus, oder in der bereits laufenden.
 *
 * @template T
 * @param callable(): T $callback
 * @return T
 */
function inTransaction(callable $callback): mixed {
    global $pdo;
    if ($pdo->inTransaction()) {
        return $callback();
    }
    // Jede Abfrage sieht den neuesten Stand, auch nachdem sie auf eine Sperre gewartet hat.
    $pdo->exec('SET TRANSACTION ISOLATION LEVEL READ COMMITTED');
    $pdo->beginTransaction();
    try {
        $result = $callback();
        $pdo->commit();
        return $result;
    } catch (Throwable $e) {
        $pdo->rollBack();
        throw $e;
    }
}

/**
 * Legt einen Einkaufzettel an. Existiert die UUID schon, wird nichts verändert.
 *
 * @param string|null $catalog Kennung aus includes/catalog.php für eine feste Produktauswahl
 * @return int|null ID oder null bei ungültigem Namen
 */
function createShoppingList(string $name, ?string $uuid = null, ?string $catalog = null): ?int {
    global $pdo;
    $name = trim($name);
    if ($name === '' || mb_strlen($name) > MAX_LIST_NAME) {
        return null;
    }
    $uuid ??= createUuid();
    $stmt = $pdo->prepare('INSERT INTO shopping_lists (name, uuid, catalog) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE id = LAST_INSERT_ID(id)');
    $stmt->execute([$name, $uuid, $catalog]);
    queuePush();
    return (int)$pdo->lastInsertId();
}

/** Löscht einen Einkaufzettel endgültig. Einträge und Vorschläge entfernt die Datenbank mit. */
function deleteShoppingList(int $id): void {
    global $pdo;
    $stmt = $pdo->prepare('DELETE FROM shopping_lists WHERE id = ?');
    $stmt->execute([$id]);
    queuePush();
}

/**
 * Fügt einen Eintrag hinzu und zählt ihn für die Vorschläge. Steht der Artikel schon auf der Liste, bleibt es bei
 * einem Eintrag mit der größeren der beiden Mengen.
 *
 * @return array{id:int, uuid:string, created:bool}|null null, wenn Name oder Liste ungültig sind
 */
function addShoppingListItem(int $listId, string $name, ?int $userId = null, ?string $uuid = null, int $amount = 1): ?array {
    $name = normalizeItemName($name);
    $amount = max(1, min(MAX_AMOUNT, $amount));
    if ($name === '' || mb_strlen($name) > MAX_ITEM_NAME) {
        return null;
    }
    return inTransaction(function () use ($listId, $name, $userId, $uuid, $amount): ?array {
        global $pdo;
        queuePush();
        // Sperrt die Liste, damit gleichzeitige Anfragen denselben Artikel nicht doppelt anlegen.
        $stmt = $pdo->prepare('SELECT id FROM shopping_lists WHERE id = ? FOR UPDATE');
        $stmt->execute([$listId]);
        if ($stmt->fetchColumn() === false) {
            return null;
        }

        $stmt = $pdo->prepare('SELECT id, uuid, name FROM shopping_list_items WHERE list_id = ? ORDER BY id');
        $stmt->execute([$listId]);
        foreach ($stmt->fetchAll() as $item) {
            if (itemKey($item['name']) === itemKey($name)) {
                $itemUuid = $item['uuid'] ?? createUuid();
                $stmt = $pdo->prepare('UPDATE shopping_list_items SET amount = GREATEST(amount, ?), uuid = ? WHERE id = ?');
                $stmt->execute([$amount, $itemUuid, $item['id']]);
                return ['id' => (int)$item['id'], 'uuid' => $itemUuid, 'created' => false];
            }
        }

        $uuid ??= createUuid();
        $stmt = $pdo->prepare('INSERT INTO shopping_list_items (list_id, name, user_id, uuid, amount) VALUES (?, ?, ?, ?, ?)');
        $stmt->execute([$listId, $name, $userId, $uuid, $amount]);
        $itemId = (int)$pdo->lastInsertId();

        $stmt = $pdo->prepare('
            INSERT INTO shopping_item_usage (list_id, name, usage_count, last_added_at)
            VALUES (?, ?, 1, CURRENT_TIMESTAMP)
            ON DUPLICATE KEY UPDATE
                usage_count = usage_count + 1,
                last_added_at = CURRENT_TIMESTAMP
        ');
        $stmt->execute([$listId, $name]);

        return ['id' => $itemId, 'uuid' => $uuid, 'created' => true];
    });
}

/** Ändert die Menge eines Eintrags, nie unter 1. */
function changeShoppingListItemAmount(int $itemId, int $delta): void {
    global $pdo;
    $delta = max(-MAX_AMOUNT, min(MAX_AMOUNT, $delta));
    $stmt = $pdo->prepare('UPDATE shopping_list_items SET amount = LEAST(?, GREATEST(1, amount + ?)) WHERE id = ?');
    $stmt->execute([MAX_AMOUNT, $delta, $itemId]);
    queuePush();
}

function deleteShoppingListItem(int $itemId): void {
    global $pdo;
    $stmt = $pdo->prepare('DELETE FROM shopping_list_items WHERE id = ?');
    $stmt->execute([$itemId]);
    queuePush();
}

/**
 * Lädt alle Benutzer, die Einträge auf einem bestimmten Einkaufzettel haben.
 *
 * @return array<int, array{id:int, name:string, profile_image:string|null}>
 */
function getShoppingListUsers(int $listId): array {
    global $pdo;
    $stmt = $pdo->prepare('
        SELECT DISTINCT u.id, u.name, u.profile_image 
        FROM users u
        JOIN shopping_list_items sli ON u.id = sli.user_id
        WHERE sli.list_id = ?
    ');
    $stmt->execute([$listId]);
    return $stmt->fetchAll();
}
