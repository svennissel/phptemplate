<?php
/**
 * Wird in der Testumgebung vor jedem PHP-Skript geladen (docker/test.ini) und schreibt die ausgeführten
 * Zeilen nach /srv/abdeckung. So zählen PHPUnit-Lauf und echte HTTP-Requests in dieselbe Messung.
 */
if (extension_loaded('pcov') && ini_get('pcov.enabled')) {
    \pcov\start();
    $schreiben = static function (): void {
        \pcov\stop();
        $dateien = array_filter(
            \pcov\waiting(),
            static fn (string $datei): bool => (bool) preg_match('~^/srv/(app|installer)/public/(?!vendor/)~', $datei)
        );
        if ($dateien === []) {
            return;
        }
        $daten = \pcov\collect(\pcov\inclusive, $dateien);
        file_put_contents('/srv/abdeckung/' . uniqid((string) getmypid(), true) . '.ser', serialize($daten));
    };
    // Verschachtelt, damit auch Code zählt, den die App selbst erst am Ende der Anfrage ausführt.
    register_shutdown_function(static fn () => register_shutdown_function($schreiben));
}
