<?php
/**
 * Eigenes Profil für die Android-App. GET liest, POST (multipart) lädt ein Profilbild hoch.
 */
require_once __DIR__ . '/../../includes/api.php';
require_once __DIR__ . '/../../includes/url.php';
require_once __DIR__ . '/../../includes/image_processing.php';

$currentUser = requireApiUser('GET', 'POST');
$image = $currentUser['profile_image'];

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $crop = explode(',', (string)($_POST['crop_data'] ?? ''));
    $image = processProfileImage($_FILES['profile_image'] ?? [], count($crop) === 4 ? $crop : null);
    if ($image === null) {
        respond(['error' => 'Die Datei ist kein lesbares Bild oder zu groß.'], 422);
    }
    setProfileImage((int)$currentUser['id'], $image);
}

respond([
    'id'         => (int)$currentUser['id'],
    'name'       => $currentUser['name'],
    'is_admin'   => (bool)$currentUser['is_admin'],
    'image'      => $image,
    'created_at' => $currentUser['created_at'],
    'login_url'  => getLoginUrl($currentUser['hash']),
]);
