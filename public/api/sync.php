<?php
/**
 * Synchronisation der Web-App: wendet Änderungen aus der IndexedDB an.
 *
 * Versteht auch das ältere Format ohne op_id und item_uuid, das offene Tabs und wartende Änderungen noch senden.
 */
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../includes/operations.php';

header('Content-Type: application/json; charset=utf-8');

$currentUser = getCurrentUser();
if (!$currentUser && loginByHash($_COOKIE[LOGIN_COOKIE_NAME] ?? '')) {
    $currentUser = getCurrentUser();
}
if (!$currentUser) {
    http_response_code(401);
    echo json_encode(['error' => 'Nicht eingeloggt']);
    exit;
}

$changes = json_decode((string)file_get_contents('php://input'), true);
if (!is_array($changes)) {
    http_response_code(400);
    echo json_encode(['error' => 'Ungültige Daten']);
    exit;
}

try {
    // Alles oder nichts: Nach einem Fehler sendet der Browser alles erneut, das alte Format ohne Schutz vor Wiederholung.
    $results = inTransaction(static function () use ($changes, $currentUser): array {
        $results = [];
        foreach ($changes as $change) {
            $result = applyOperation($change, (int)$currentUser['id'], (bool)$currentUser['is_admin']);
            $tempId = is_array($change) ? ($change['data']['temp_id'] ?? null) : null;
            if ($tempId && $result['item_uuid'] !== null) {
                $results[] = [
                    'action'    => 'add_item',
                    'temp_id'   => $tempId,
                    'server_id' => findIdByUuid('shopping_list_items', $result['item_uuid']),
                ];
            }
        }
        return $results;
    });
    echo json_encode(['success' => true, 'results' => $results]);
} catch (Throwable $e) {
    error_log((string)$e);
    http_response_code(500);
    echo json_encode(['error' => 'Interner Fehler']);
}
