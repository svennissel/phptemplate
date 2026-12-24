<?php
/**
 * Startseite: Einkaufzettel.
 *
 * - Zeigt einen Einkaufzettel mit Suchfeld zum Hinzufügen von Einträgen.
 * - Klick auf den Papierkorb löscht einen Eintrag (3 Sekunden lang rückgängig zu machen, js/start.js).
 * - Mehrere Einkaufzettel werden in der Bottom-Nav angezeigt.
 * - Über das "+" in der Kopfzeile können neue Einkaufzettel erstellt werden.
 */
if (!file_exists(__DIR__ . '/config.php')) {
    header('Location: installer.php');
    exit;
}

require_once __DIR__ . '/includes/auth.php';
require_once __DIR__ . '/includes/twig.php';
require_once __DIR__ . '/includes/shopping.php';

$currentUser = requireLogin();

$error = '';

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $action = $_POST['action'] ?? '';

    if ($action === 'create_list') {
        $name = trim($_POST['name'] ?? '');
        $newId = createShoppingList($name);
        if ($newId !== null) {
            header('Location: start.php?id=' . $newId);
            exit;
        }
        $error = $name === '' ? 'Name darf nicht leer sein.' : 'Name ist zu lang.';
    } elseif ($action === 'add_item') {
        $listId = (int)($_POST['list_id'] ?? 0);
        $item   = addShoppingListItem($listId, $_POST['name'] ?? '', (int)$currentUser['id']);
        // Steht der Artikel schon auf der Liste, wird er dort nur hervorgehoben.
        $hint   = $item !== null && !$item['created'] ? '&vorhanden=' . $item['id'] : '';
        header('Location: start.php?id=' . $listId . $hint);
        exit;
    } elseif ($action === 'delete_item') {
        $itemId = (int)($_POST['item_id'] ?? 0);
        $listId = (int)($_POST['list_id'] ?? 0);
        deleteShoppingListItem($itemId);
        header('Location: start.php?id=' . $listId);
        exit;
    } elseif ($action === 'update_item_amount') {
        $itemId = (int)($_POST['item_id'] ?? 0);
        $listId = (int)($_POST['list_id'] ?? 0);
        $delta  = (int)($_POST['delta'] ?? 0);
        changeShoppingListItemAmount($itemId, $delta);
        header('Location: start.php?id=' . $listId);
        exit;
    }
}

$lists = getShoppingLists();

$selectedListId = isset($_GET['id']) ? (int)$_GET['id'] : 0;
$currentList    = null;
if ($selectedListId > 0) {
    $currentList = getShoppingList($selectedListId);
}
if ($currentList === null && !empty($lists)) {
    $currentList    = $lists[0];
    $selectedListId = (int)$currentList['id'];
}

$items = $currentList ? getShoppingListItems((int)$currentList['id']) : [];
$listUsers = $currentList ? getShoppingListUsers((int)$currentList['id']) : [];

echo $twig->render('start.html.twig', [
    'currentUser'    => $currentUser,
    'activePage'     => 'start',
    'activeListId'   => $selectedListId,
    'lists'          => $lists,
    'currentList'    => $currentList,
    'items'          => $items,
    'listUsers'      => $listUsers,
    'highlightId'    => (int)($_GET['vorhanden'] ?? 0),
    'error'          => $error,
]);
