<?php
/** Prüft alle Twig-Templates auf Syntaxfehler. Aufruf über ./dev lint. */
require __DIR__ . '/../../public/includes/twig.php';

use Twig\Environment;
use Twig\Error\Error;

/** @var Environment $twig */
$verzeichnis = __DIR__ . '/../../public/templates/';
$fehler = 0;
foreach (new RecursiveIteratorIterator(new RecursiveDirectoryIterator($verzeichnis, FilesystemIterator::SKIP_DOTS)) as $datei) {
    $name = substr($datei->getPathname(), strlen($verzeichnis));
    try {
        $twig->parse($twig->tokenize($twig->getLoader()->getSourceContext($name)));
        if (preg_match('/<script(?![^>]*\ssrc=)/', (string) file_get_contents($datei->getPathname()))) {
            throw new RuntimeException("$name: JavaScript gehört nach public/js, nicht ins Template.");
        }
    } catch (Error | RuntimeException $e) {
        fwrite(STDERR, $e->getMessage() . "\n");
        $fehler = 1;
    }
}
exit($fehler);
