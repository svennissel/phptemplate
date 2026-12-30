<?php
/**
 * Synchronisation der Android-App: nimmt Änderungen entgegen und liefert den vollständigen Stand,
 * falls er sich gegenüber known_state geändert hat.
 */
require_once __DIR__ . '/../../includes/api.php';
require_once __DIR__ . '/../../includes/operations.php';

const MAX_OPERATIONS = 500;

$currentUser = requireApiUser('POST');
$request = readJsonBody();
$operations = $request['operations'] ?? [];
if (!is_array($operations) || count($operations) > MAX_OPERATIONS) {
    respond(['error' => 'Ungültige Daten'], 400);
}

$device = getRequestDevice();
if ($device !== null) {
    rememberPushDevice($device, (int)$currentUser['id']);
}

$results = [];
foreach ($operations as $operation) {
    $results[] = ['op_id' => is_array($operation) ? ($operation['op_id'] ?? null) : null]
        + applyOperation($operation, (int)$currentUser['id'], (bool)$currentUser['is_admin']);
}
if ($operations !== [] && random_int(1, 100) === 1) {
    forgetOldOperations();
    forgetOldPushDevices();
}

$snapshot = getSnapshot();
$snapshot['me'] = [
    'id'       => (int)$currentUser['id'],
    'name'     => $currentUser['name'],
    'is_admin' => (bool)$currentUser['is_admin'],
    'image'    => $currentUser['profile_image'],
];
$state = hash('sha256', json_encode($snapshot, JSON_THROW_ON_ERROR));
$response = ['results' => $results, 'state' => $state];
if (($request['known_state'] ?? null) !== $state) {
    $response['snapshot'] = $snapshot;
}
respond($response);
