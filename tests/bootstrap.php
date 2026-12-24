<?php
/**
 * PHPUnit-Start: lädt die Projektlogik einmal im globalen Gültigkeitsbereich,
 * damit $pdo und $twig wie auf einer echten Seite als Globals verfügbar sind.
 */
// PHPUnit lädt diese Datei innerhalb einer Funktion, daher ausdrücklich global.
global $pdo, $twig;

$_SERVER['SERVER_NAME'] = 'einkauf.test';

require_once __DIR__ . '/../public/vendor/autoload.php';
require_once __DIR__ . '/../public/includes/auth.php';
require_once __DIR__ . '/../public/includes/twig.php';
require_once __DIR__ . '/../public/includes/hash.php';
require_once __DIR__ . '/../public/includes/url.php';
require_once __DIR__ . '/../public/includes/shopping.php';
require_once __DIR__ . '/../public/includes/operations.php';
require_once __DIR__ . '/../public/includes/image_processing.php';
require_once __DIR__ . '/hilfsmittel/Browser.php';
require_once __DIR__ . '/hilfsmittel/IntegrationsTest.php';
