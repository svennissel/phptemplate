<?php
/**
 * Grundlage der JSON-Schnittstellen unter api/v1/. Arbeitet ohne Session und Cookies.
 *
 * Der Zugang kommt im Header X-Einkauf-Zugang. Authorization wäre üblicher, wird aber von Apache mit PHP-FPM
 * je nach Hosting verworfen.
 */
require_once __DIR__ . '/../config.php';
require_once __DIR__ . '/db.php';
require_once __DIR__ . '/users.php';

/** @param array<string, mixed> $data */
function respond(array $data, int $status = 200): never {
    http_response_code($status);
    header('Content-Type: application/json; charset=utf-8');
    header('Cache-Control: no-store');
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_THROW_ON_ERROR);
    exit;
}

// Unerwartete Fehler nie mit Einzelheiten nach außen geben.
set_exception_handler(static function (Throwable $e): void {
    error_log((string)$e);
    respond(['error' => 'Interner Fehler'], 500);
});

/** @return array{id:int, name:string, hash:string, is_admin:int, profile_image:string|null, created_at:string} */
function requireApiUser(string ...$methods): array {
    if (!in_array($_SERVER['REQUEST_METHOD'], $methods, true)) {
        header('Allow: ' . implode(', ', $methods));
        respond(['error' => 'Methode nicht erlaubt'], 405);
    }
    $user = findUserByHash($_SERVER['HTTP_X_EINKAUF_ZUGANG'] ?? '');
    if ($user === null) {
        respond(['error' => 'Nicht angemeldet'], 401);
    }
    return $user;
}

/** @return array<string, mixed> */
function readJsonBody(): array {
    $data = json_decode((string)file_get_contents('php://input'), true);
    if (!is_array($data)) {
        respond(['error' => 'Ungültige Daten'], 400);
    }
    return $data;
}
