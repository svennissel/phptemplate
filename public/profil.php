<?php
/**
 * Eigenes Profil mit Profilbild und persönlichem Login-Link.
 */
if (!file_exists(__DIR__ . '/config.php')) {
    header('Location: installer.php');
    exit;
}

require_once __DIR__ . '/includes/auth.php';
require_once __DIR__ . '/includes/twig.php';
require_once __DIR__ . '/includes/url.php';
require_once __DIR__ . '/includes/shopping.php';
require_once __DIR__ . '/includes/image_processing.php';
require_once __DIR__ . '/includes/app_release.php';

$currentUser = requireLogin();
$error = '';

// Profilbild-Upload verarbeiten
if ($_SERVER['REQUEST_METHOD'] === 'POST' && isset($_FILES['profile_image'])) {
    $crop  = explode(',', $_POST['crop_data'] ?? '');
    $image = processProfileImage($_FILES['profile_image'], count($crop) === 4 ? $crop : null);
    if ($image !== null) {
        setProfileImage((int)$currentUser['id'], $image);
        header('Location: profil.php');
        exit;
    }
    $error = 'Die Datei ist kein lesbares Bild oder zu groß.';
}

$loginUrl = getLoginUrl($currentUser['hash']);
echo $twig->render('profil.html.twig', [
    'currentUser' => $currentUser,
    'user'        => $currentUser,
    'loginUrl'    => $loginUrl,
    'appRelease'  => getAppRelease(),
    'appLoginUrl' => getAppLoginUrl($loginUrl),
    'activePage'  => 'profil',
    'lists'       => getShoppingLists(),
    'error'       => $error,
]);
