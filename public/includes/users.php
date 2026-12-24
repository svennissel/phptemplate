<?php
/**
 * Hilfsfunktionen für Benutzer, gemeinsam genutzt von Web-App und API.
 */
require_once __DIR__ . '/db.php';
require_once __DIR__ . '/hash.php';

const MAX_USER_NAME = 120;

/** Verständliche Meldung für Eingaben, die nicht übernommen werden können. */
class InvalidInput extends RuntimeException {}

/**
 * @return array{id:int, name:string, hash:string, is_admin:int, profile_image:string|null, created_at:string}|null
 */
function findUserByHash(string $hash): ?array {
    global $pdo;
    if ($hash === '') return null;
    $stmt = $pdo->prepare('SELECT id, name, hash, is_admin, profile_image, created_at FROM users WHERE hash = ?');
    $stmt->execute([$hash]);
    $user = $stmt->fetch();
    // Die Datenbank ignoriert Groß-/Kleinschreibung, ein Zugang muss aber exakt stimmen.
    return $user && hash_equals($user['hash'], $hash) ? $user : null;
}

/** @return list<array{id:int, name:string, hash:string, is_admin:int, profile_image:string|null, created_at:string}> */
function getUsers(): array {
    global $pdo;
    return $pdo->query('SELECT id, name, hash, is_admin, profile_image, created_at FROM users ORDER BY name')->fetchAll();
}

/**
 * Legt einen Benutzer an (ohne ID, mit neuem Zugang) oder ändert ihn.
 *
 * @throws InvalidInput
 */
function saveUser(?int $id, string $name, bool $isAdmin): void {
    global $pdo;
    $name = trim($name);
    if ($name === '') {
        throw new InvalidInput('Name darf nicht leer sein.');
    }
    if (mb_strlen($name) > MAX_USER_NAME) {
        throw new InvalidInput('Name ist zu lang.');
    }
    if ($id !== null) {
        $stmt = $pdo->prepare('UPDATE users SET name = ?, is_admin = ? WHERE id = ?');
        $stmt->execute([$name, (int)$isAdmin, $id]);
    } else {
        $stmt = $pdo->prepare('INSERT INTO users (name, hash, is_admin) VALUES (?, ?, ?)');
        $stmt->execute([$name, createHash(), (int)$isAdmin]);
    }
}

/**
 * Löscht einen Benutzer. Seine Einträge bleiben erhalten.
 *
 * @throws InvalidInput
 */
function deleteUser(int $id, int $currentUserId): void {
    global $pdo;
    if ($id === $currentUserId) {
        throw new InvalidInput('Man kann sich nicht selbst löschen.');
    }
    $stmt = $pdo->prepare('DELETE FROM users WHERE id = ?');
    $stmt->execute([$id]);
}

function setProfileImage(int $userId, string $image): void {
    global $pdo;
    $stmt = $pdo->prepare('UPDATE users SET profile_image = ? WHERE id = ?');
    $stmt->execute([$image, $userId]);
}
