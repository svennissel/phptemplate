<?php
/**
 * Weckt die Android-Apps über Firebase, sobald sich ein Einkaufzettel ändert. Die Nachricht enthält keine Inhalte,
 * die App holt sie danach selbst vom Server. Ohne Dienstkonto passiert nichts (docs/entscheidungen/0005).
 */
require_once __DIR__ . '/db.php';

/** Liegt absichtlich neben dem Web-Verzeichnis, damit niemand das Dienstkonto abrufen kann. */
const PUSH_CREDENTIALS_FILE = __DIR__ . '/../../einkauf-firebase/dienstkonto.json';

/** Kennung der App-Installation bei Firebase, von der die laufende Anfrage kommt. */
function getRequestDevice(): ?string {
    $id = $_SERVER['HTTP_X_EINKAUF_GERAET'] ?? '';
    return preg_match('/^[A-Za-z0-9_-]{10,64}$/', $id) === 1 ? $id : null;
}

/** Merkt sich, welche App-Installation wem gehört. Schreibt höchstens einmal am Tag, die App fragt alle 5 Sekunden. */
function rememberPushDevice(string $id, int $userId): void {
    global $pdo;
    $stmt = $pdo->prepare('SELECT 1 FROM push_devices WHERE id = ? AND user_id = ? AND seen_at > NOW() - INTERVAL 1 DAY');
    $stmt->execute([$id, $userId]);
    if ($stmt->fetchColumn() === false) {
        $stmt = $pdo->prepare('INSERT INTO push_devices (id, user_id) VALUES (?, ?) ON DUPLICATE KEY UPDATE user_id = VALUES(user_id), seen_at = NOW()');
        $stmt->execute([$id, $userId]);
    }
}

/** Vergisst Apps, die sich lange nicht gemeldet haben. Beim nächsten Abgleich sind sie wieder dabei. */
function forgetOldPushDevices(): void {
    global $pdo;
    $pdo->exec('DELETE FROM push_devices WHERE seen_at < NOW() - INTERVAL 90 DAY');
}

/** Weckt die anderen Geräte am Ende der Anfrage, höchstens einmal je Anfrage. */
function queuePush(): void {
    static $queued = false;
    if ($queued) {
        return;
    }
    $queued = true;
    register_shutdown_function(static function (): void {
        // Niemand wartet auf Google: Sitzung freigeben und, wo der Server es kann, die Antwort vorher abschließen.
        if (session_status() === PHP_SESSION_ACTIVE) {
            session_write_close();
        }
        if (function_exists('fastcgi_finish_request')) {
            fastcgi_finish_request();
        }
        try {
            sendPush(getRequestDevice());
        } catch (Throwable $e) {
            error_log('Push: ' . $e);
        }
    });
}

/** Weckt alle bekannten Geräte außer dem, von dem die Änderung stammt. */
function sendPush(?string $exceptDevice): void {
    global $pdo;
    $credentials = readPushCredentials();
    if ($credentials === null) {
        return;
    }
    $stmt = $pdo->prepare('SELECT id FROM push_devices WHERE id <> ?');
    $stmt->execute([$exceptDevice ?? '']);
    $devices = $stmt->fetchAll(PDO::FETCH_COLUMN);
    if ($devices === []) {
        return;
    }

    $server = defined('PUSH_SERVER') ? constant('PUSH_SERVER') : 'https://fcm.googleapis.com';
    $url = $server . '/v1/projects/' . rawurlencode($credentials['project_id']) . '/messages:send';
    $headers = ['Authorization: Bearer ' . getPushAccessToken($credentials), 'Content-Type: application/json'];
    $requests = [];
    foreach ($devices as $device) {
        $requests[$device] = createPushRequest($url, $headers, json_encode(['message' => [
            'fid' => $device,
            'data' => ['type' => 'sync'],
            // Bewusst ohne collapse_key: Firebase bremst zusammenfassbare Nachrichten auf eine alle 3 Minuten.
            'android' => ['priority' => 'NORMAL', 'ttl' => '3600s'],
        ]], JSON_THROW_ON_ERROR));
    }

    foreach (runPushRequests($requests) as $device => [$status, $body]) {
        if ($status === 404 && str_contains($body, 'UNREGISTERED')) {
            // App deinstalliert oder abgemeldet
            $pdo->prepare('DELETE FROM push_devices WHERE id = ?')->execute([$device]);
        } elseif ($status !== 200) {
            if ($status === 401) {
                $pdo->exec('DELETE FROM push_token');
            }
            error_log("Push: Firebase antwortet mit Status $status: " . substr($body, 0, 500));
        }
    }
}

/** @return array{project_id:string, client_email:string, private_key:string, token_uri:string}|null null, wenn Push nicht eingerichtet ist */
function readPushCredentials(): ?array {
    // Je nach open_basedir warnt PHP schon beim Nachsehen.
    $json = @is_file(PUSH_CREDENTIALS_FILE) ? file_get_contents(PUSH_CREDENTIALS_FILE) : false;
    if ($json === false) {
        return null;
    }
    $data = json_decode($json, true);
    $credentials = [];
    foreach (['project_id', 'client_email', 'private_key', 'token_uri'] as $key) {
        if (!is_string($data[$key] ?? null)) {
            throw new RuntimeException("Im Dienstkonto fehlt $key.");
        }
        $credentials[$key] = $data[$key];
    }
    return $credentials;
}

/**
 * Zugang zu Firebase, eine Stunde gültig und so lange in der Datenbank gemerkt.
 *
 * @param array{project_id:string, client_email:string, private_key:string, token_uri:string} $credentials
 */
function getPushAccessToken(array $credentials): string {
    global $pdo;
    $token = $pdo->query('SELECT token FROM push_token WHERE id = 1 AND expires_at > NOW()')->fetchColumn();
    if (is_string($token)) {
        return $token;
    }

    $encode = static fn(string $data): string => rtrim(strtr(base64_encode($data), '+/', '-_'), '=');
    $claims = [
        'iss'   => $credentials['client_email'],
        'scope' => 'https://www.googleapis.com/auth/firebase.messaging',
        'aud'   => $credentials['token_uri'],
        'iat'   => time(),
        'exp'   => time() + 3600,
    ];
    $unsigned = $encode('{"alg":"RS256","typ":"JWT"}') . '.' . $encode(json_encode($claims, JSON_THROW_ON_ERROR));
    $key = openssl_pkey_get_private($credentials['private_key']);
    if ($key === false || !openssl_sign($unsigned, $signature, $key, OPENSSL_ALGO_SHA256)) {
        throw new RuntimeException('Der Schlüssel im Dienstkonto ist unbrauchbar.');
    }
    $request = createPushRequest($credentials['token_uri'], [], http_build_query([
        'grant_type' => 'urn:ietf:params:oauth:grant-type:jwt-bearer',
        'assertion'  => $unsigned . '.' . $encode($signature),
    ]));
    [$status, $body] = runPushRequests([$request])[0];
    $answer = json_decode($body, true);
    if ($status !== 200 || !is_string($answer['access_token'] ?? null)) {
        throw new RuntimeException("Google lehnt das Dienstkonto ab, Status $status: " . substr($body, 0, 500));
    }
    $stmt = $pdo->prepare('REPLACE INTO push_token (id, token, expires_at) VALUES (1, ?, NOW() + INTERVAL ? SECOND)');
    $stmt->execute([$answer['access_token'], max(0, (int)($answer['expires_in'] ?? 0) - 300)]);
    return $answer['access_token'];
}

/** @param list<string> $headers */
function createPushRequest(string $url, array $headers, string $body): CurlHandle {
    $request = curl_init($url);
    curl_setopt_array($request, [
        CURLOPT_POSTFIELDS     => $body,
        CURLOPT_HTTPHEADER     => $headers,
        CURLOPT_RETURNTRANSFER => true,
        CURLOPT_CONNECTTIMEOUT => 3,
        CURLOPT_TIMEOUT        => 5,
    ]);
    return $request;
}

/**
 * Führt alle Anfragen gleichzeitig aus.
 *
 * @template TKey of array-key
 * @param array<TKey, CurlHandle> $requests
 * @return array<TKey, array{int, string}> Status (0 ohne Verbindung) und Antwort
 */
function runPushRequests(array $requests): array {
    $multi = curl_multi_init();
    foreach ($requests as $request) {
        curl_multi_add_handle($multi, $request);
    }
    do {
        curl_multi_exec($multi, $running);
        if ($running > 0) {
            curl_multi_select($multi, 1);
        }
    } while ($running > 0);
    return array_map(
        static fn(CurlHandle $request): array => [curl_getinfo($request, CURLINFO_RESPONSE_CODE), (string)curl_multi_getcontent($request)],
        $requests
    );
}
