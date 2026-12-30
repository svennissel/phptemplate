<?php
/**
 * Wendet Änderungen aus den Warteschlangen der Geräte an. Gemeinsame Grundlage von api/sync.php (Web-App) und
 * api/v1/sync.php (Android-App). Regeln: docs/projekt/ARCHITEKTUR.md, Abschnitt „Synchronisation“.
 */
require_once __DIR__ . '/shopping.php';
require_once __DIR__ . '/catalog.php';

const OPERATION_APPLIED = 'applied';
const OPERATION_MERGED = 'merged';
const OPERATION_REJECTED = 'rejected';

function isUuid(mixed $value): bool {
    return is_string($value) && preg_match('/^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/', $value) === 1;
}

/**
 * Wendet eine Änderung genau einmal an. Eine wiederholte op_id liefert das ursprüngliche Ergebnis.
 *
 * @return array{status:string, item_uuid:string|null}
 */
function applyOperation(mixed $operation, int $userId, bool $isAdmin): array {
    $rejected = ['status' => OPERATION_REJECTED, 'item_uuid' => null];
    if (!is_array($operation) || !is_string($operation['action'] ?? null)) {
        return $rejected;
    }
    $data = is_array($operation['data'] ?? null) ? $operation['data'] : [];
    $opId = isUuid($operation['op_id'] ?? null) ? $operation['op_id'] : null;

    return inTransaction(function () use ($operation, $data, $opId, $userId, $isAdmin): array {
        global $pdo;
        if ($opId !== null) {
            // Der Primärschlüssel lässt eine gleichzeitige Wiederholung warten, bis die erste fertig ist.
            $stmt = $pdo->prepare('INSERT IGNORE INTO applied_operations (op_id, user_id, status) VALUES (?, ?, ?)');
            $stmt->execute([$opId, $userId, OPERATION_REJECTED]);
            if ($stmt->rowCount() === 0) {
                $stmt = $pdo->prepare('SELECT status, target_uuid AS item_uuid FROM applied_operations WHERE op_id = ? AND user_id = ?');
                $stmt->execute([$opId, $userId]);
                return $stmt->fetch() ?: ['status' => OPERATION_REJECTED, 'item_uuid' => null];
            }
        }

        $result = match ($operation['action']) {
            'add_item' => applyAddItem($data, $userId),
            'delete_item' => applyToItem($data, true, static fn(int $id) => deleteShoppingListItem($id)),
            'update_item_amount' => applyToItem($data, false, static fn(int $id) => changeShoppingListItemAmount($id, toInt($data['delta'] ?? 0))),
            'create_list' => applyCreateList($data),
            'delete_list' => applyDeleteList($data, $isAdmin),
            default => ['status' => OPERATION_REJECTED, 'item_uuid' => null],
        };

        if ($opId !== null) {
            $stmt = $pdo->prepare('UPDATE applied_operations SET status = ?, item_uuid = ?, target_uuid = ? WHERE op_id = ?');
            $itemUuid = isUuid($data['item_uuid'] ?? null) ? $data['item_uuid'] : null;
            $stmt->execute([$result['status'], $itemUuid, $result['item_uuid'], $opId]);
        }
        return $result;
    });
}

function toInt(mixed $value): int {
    return is_numeric($value) ? (int)$value : 0;
}

/**
 * @param array<string, mixed> $data
 * @return array{status:string, item_uuid:string|null}
 */
function applyAddItem(array $data, int $userId): array {
    $uuid = isUuid($data['item_uuid'] ?? null) ? $data['item_uuid'] : null;
    $listId = isUuid($data['list_uuid'] ?? null)
        ? findIdByUuid('shopping_lists', $data['list_uuid'])
        : toInt($data['list_id'] ?? 0);
    $name = is_string($data['name'] ?? null) ? $data['name'] : '';
    if ($uuid !== null && findIdByUuid('shopping_list_items', $uuid) !== null) {
        return ['status' => OPERATION_APPLIED, 'item_uuid' => $uuid];
    }
    $item = $listId === null ? null : addShoppingListItem($listId, $name, $userId, $uuid, toInt($data['amount'] ?? 1));
    if ($item === null) {
        return ['status' => OPERATION_REJECTED, 'item_uuid' => null];
    }
    return ['status' => $item['created'] ? OPERATION_APPLIED : OPERATION_MERGED, 'item_uuid' => $item['uuid']];
}

/**
 * Wendet eine Funktion auf den gemeinten Eintrag an. Gibt es ihn nicht mehr, ist das kein Fehler:
 * Jemand anderes hat ihn inzwischen gelöscht.
 *
 * @param array<string, mixed> $data
 * @param callable(int): void $callback
 * @return array{status:string, item_uuid:string|null}
 */
function applyToItem(array $data, bool $isDelete, callable $callback): array {
    global $pdo;
    $uuid = $data['item_uuid'] ?? null;
    $id = null;
    if (isUuid($uuid)) {
        $id = findIdByUuid('shopping_list_items', $uuid);
        // Der Artikel wurde mit dem Eintrag einer anderen Person zusammengeführt, das Gerät weiß es noch nicht.
        // Mengen gelten für den gemeinsamen Eintrag, gelöscht wird er so aber nicht.
        if ($id === null && !$isDelete) {
            $stmt = $pdo->prepare('SELECT target_uuid FROM applied_operations WHERE item_uuid = ? AND status = ? LIMIT 1');
            $stmt->execute([$uuid, OPERATION_MERGED]);
            $target = $stmt->fetchColumn();
            $id = is_string($target) ? findIdByUuid('shopping_list_items', $target) : null;
        }
    } elseif (toInt($data['item_id'] ?? 0) > 0) {
        $id = toInt($data['item_id']);
    } else {
        return ['status' => OPERATION_REJECTED, 'item_uuid' => null];
    }
    if ($id !== null) {
        $callback($id);
    }
    return ['status' => OPERATION_APPLIED, 'item_uuid' => null];
}

/**
 * @param array<string, mixed> $data
 * @return array{status:string, item_uuid:string|null}
 */
function applyCreateList(array $data): array {
    // Kennt der Server den Katalog nicht, entsteht eine gewöhnliche Liste.
    $catalog = isCatalog($data['catalog'] ?? null) ? $data['catalog'] : null;
    $created = isUuid($data['list_uuid'] ?? null) && is_string($data['name'] ?? null)
        && createShoppingList($data['name'], $data['list_uuid'], $catalog) !== null;
    return ['status' => $created ? OPERATION_APPLIED : OPERATION_REJECTED, 'item_uuid' => null];
}

/**
 * Nur für Admins. Gibt es die Liste nicht mehr, ist das kein Fehler.
 *
 * @param array<string, mixed> $data
 * @return array{status:string, item_uuid:string|null}
 */
function applyDeleteList(array $data, bool $isAdmin): array {
    $uuid = $data['list_uuid'] ?? null;
    if (!$isAdmin || !isUuid($uuid)) {
        return ['status' => OPERATION_REJECTED, 'item_uuid' => null];
    }
    $id = findIdByUuid('shopping_lists', $uuid);
    if ($id !== null) {
        deleteShoppingList($id);
    }
    return ['status' => OPERATION_APPLIED, 'item_uuid' => null];
}

/** @param 'shopping_lists'|'shopping_list_items' $table */
function findIdByUuid(string $table, string $uuid): ?int {
    global $pdo;
    $stmt = $pdo->prepare("SELECT id FROM $table WHERE uuid = ?");
    $stmt->execute([$uuid]);
    $id = $stmt->fetchColumn();
    return $id === false ? null : (int)$id;
}

/** Vergisst sehr alte Änderungen. So lange darf ein Gerät höchstens offline sein, ohne dass Wiederholungen auffallen. */
function forgetOldOperations(): void {
    global $pdo;
    $pdo->exec('DELETE FROM applied_operations WHERE applied_at < NOW() - INTERVAL 180 DAY');
}

/**
 * Vollständiger Stand für die Android-App. Enthält niemals Login-Hashes.
 *
 * @return array<string, list<array<string, mixed>>>
 */
function getSnapshot(): array {
    global $pdo;
    // Älterer Code legt Zeilen ohne UUID an; hier werden sie nachgetragen.
    foreach (['shopping_lists', 'shopping_list_items'] as $table) {
        $pdo->exec("UPDATE $table SET uuid = UUID() WHERE uuid IS NULL");
    }
    return [
        'lists' => $pdo->query('SELECT uuid, name, catalog FROM shopping_lists ORDER BY created_at, id')->fetchAll(),
        'items' => $pdo->query('
            SELECT i.uuid, l.uuid AS list_uuid, i.name, i.amount, i.user_id
            FROM shopping_list_items i JOIN shopping_lists l ON l.id = i.list_id
            ORDER BY i.created_at, i.id
        ')->fetchAll(),
        'users' => $pdo->query('SELECT id, name, profile_image AS image FROM users ORDER BY id')->fetchAll(),
        'suggestions' => $pdo->query('
            SELECT l.uuid AS list_uuid, u.name, u.usage_count AS count, UNIX_TIMESTAMP(u.last_added_at) AS last_added
            FROM shopping_item_usage u JOIN shopping_lists l ON l.id = u.list_id
            ORDER BY l.id, u.usage_count DESC, u.last_added_at DESC, u.name
        ')->fetchAll(),
        'catalogs' => getCatalogs(),
    ];
}
