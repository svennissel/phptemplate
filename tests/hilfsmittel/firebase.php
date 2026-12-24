<?php
/**
 * Nachgebauter Dienst für PushTest, gestartet mit php -S. Prüft die Anmeldung wie Google und schreibt jede Anfrage
 * als Zeile in das Protokoll. Kennungen mit „weg“ gelten als abgemeldet.
 */
$ordner = (string) getenv('FIREBASE_ORDNER');
$merken = static fn (string $art, mixed $inhalt) => file_put_contents(
    "$ordner/anfragen.log",
    json_encode([$art, $inhalt]) . "\n",
    FILE_APPEND | LOCK_EX
);
header('Content-Type: application/json');

if ($_SERVER['REQUEST_URI'] === '/token') {
    [$kopf, $angaben, $signatur] = explode('.', $_POST['assertion']);
    $dekodieren = static fn (string $wert): string => (string) base64_decode(strtr($wert, '-_', '+/'));
    $gueltig = openssl_verify("$kopf.$angaben", $dekodieren($signatur), (string) file_get_contents("$ordner/oeffentlich.pem"), OPENSSL_ALGO_SHA256);
    $merken('token', json_decode($dekodieren($angaben), true));
    http_response_code($gueltig === 1 ? 200 : 400);
    echo json_encode($gueltig === 1 ? ['access_token' => 'geheim', 'expires_in' => 3600] : ['error' => 'invalid_grant']);
    return;
}

$anfrage = json_decode((string) file_get_contents('php://input'), true);
$merken($_SERVER['REQUEST_URI'], $anfrage['message']);
$kennung = $anfrage['message']['fid'];
if ($_SERVER['HTTP_AUTHORIZATION'] !== 'Bearer geheim') {
    http_response_code(401);
    echo '{"error":{"status":"UNAUTHENTICATED"}}';
} elseif (str_contains($kennung, 'weg')) {
    http_response_code(404);
    echo '{"error":{"details":[{"errorCode":"UNREGISTERED"}]}}';
} else {
    echo '{"name":"projects/test/messages/1"}';
}
