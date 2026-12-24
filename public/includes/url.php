<?php
/**
 * Hilfsfunktionen für URLs.
 */

/**
 * Erkennt, ob die Anfrage über HTTPS ausgeliefert wird.
 */
function isSecureServer(): bool {
    if ((isset($_SERVER['HTTPS']) && ($_SERVER['HTTPS'] === 'on' || $_SERVER['HTTPS'] == 1)) ||
        (isset($_SERVER['HTTP_X_FORWARDED_PROTO']) && $_SERVER['HTTP_X_FORWARDED_PROTO'] === 'https')) {
        return true;
    }
    return false;
}

/**
 * Erzeugt die vollständige Login-URL für einen gegebenen Hash.
 * Wenn kein Hash angegeben wird, wird die Basis-URL zurückgegeben.
 */
function getLoginUrl(string $hash = ''): string {
    $scheme   = isSecureServer() ? 'https' : 'http';
    $host     = $_SERVER['HTTP_HOST'] ?? 'localhost';
    $basePath = rtrim(str_replace('\\', '/', dirname($_SERVER['SCRIPT_NAME'] ?? '/')), '/');
    // Auch aus api/v1/ heraus zeigt der Link auf die Hauptebene.
    $basePath = preg_replace('~/api(/v\d+)?$~', '', $basePath);

    $url = $scheme . '://' . $host . $basePath . '/login.php?hash=';

    if ($hash !== '') {
        $url .= urlencode($hash);
    }

    return $url;
}
