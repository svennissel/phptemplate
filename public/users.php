<?php
/**
 * Übersichtsseite – mobiloptimierte Liste aller Benutzer.
 */
if (!file_exists(__DIR__ . '/config.php')) {
    header('Location: installer.php');
    exit;
}

require_once __DIR__ . '/includes/auth.php';
require_once __DIR__ . '/includes/twig.php';
require_once __DIR__ . '/includes/url.php';
require_once __DIR__ . '/includes/shopping.php';

$currentUser = requireLogin();

if (empty($currentUser['is_admin'])) {
    header('Location: start.php');
    exit;
}

// Benutzer bearbeiten (nur Admins)
$error = '';
if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $editId = ($_POST['id'] ?? '') !== '' ? (int)$_POST['id'] : null;
    try {
        if (($_POST['action'] ?? 'save') === 'delete' && $editId !== null) {
            deleteUser($editId, (int)$currentUser['id']);
        } else {
            saveUser($editId, $_POST['name'] ?? '', isset($_POST['is_admin']));
        }
        header('Location: users.php');
        exit;
    } catch (InvalidInput $e) {
        $error = $e->getMessage();
    }
}

$loginBaseUrl = getLoginUrl();

echo $twig->render('users.html.twig', [
    'currentUser' => $currentUser,
    'users'       => getUsers(),
    'activePage'  => 'users',
    'error'       => $error,
    'loginBaseUrl' => $loginBaseUrl,
    'lists'        => getShoppingLists(),
]);
