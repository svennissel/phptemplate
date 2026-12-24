<?php
/**
 * Benutzerverwaltung für die Android-App, nur für Admins.
 * GET listet auf. POST {action: save|delete, id?, name?, is_admin?} ändert und liefert die neue Liste.
 */
require_once __DIR__ . '/../../includes/api.php';
require_once __DIR__ . '/../../includes/url.php';

$currentUser = requireApiUser('GET', 'POST');
if (!$currentUser['is_admin']) {
    respond(['error' => 'Nur für Admins'], 403);
}

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $request = readJsonBody();
    $id = is_int($request['id'] ?? null) ? $request['id'] : null;
    try {
        match ($request['action'] ?? null) {
            'save' => saveUser($id, is_string($request['name'] ?? null) ? $request['name'] : '', ($request['is_admin'] ?? false) === true),
            'delete' => deleteUser($id ?? 0, (int)$currentUser['id']),
            default => throw new InvalidInput('Unbekannte Aktion.'),
        };
    } catch (InvalidInput $e) {
        respond(['error' => $e->getMessage()], 422);
    }
}

respond(['users' => array_map(static fn(array $user): array => [
    'id'        => (int)$user['id'],
    'name'      => $user['name'],
    'is_admin'  => (bool)$user['is_admin'],
    'image'     => $user['profile_image'],
    'login_url' => getLoginUrl($user['hash']),
], getUsers())]);
