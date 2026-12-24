<?php
/**
 * Führt die Messwerte aller PHP-Prozesse zusammen, schreibt den HTML-Bericht und prüft die Mindestwerte
 * aus tests/abdeckung.json. Aufruf über ./dev coverage.
 */
use SebastianBergmann\CodeCoverage\CodeCoverage;
use SebastianBergmann\CodeCoverage\Data\RawCodeCoverageData;
use SebastianBergmann\CodeCoverage\Driver\Selector;
use SebastianBergmann\CodeCoverage\Filter;
use SebastianBergmann\CodeCoverage\Report\Html\Facade as HtmlBericht;

const APP = '/srv/app/public/';
require APP . 'vendor/autoload.php';

// Messwerte vereinen; die Installer-Kopie zählt für dieselben Quelldateien.
$zeilen = [];
foreach (glob('/srv/abdeckung/*.ser') ?: [] as $messung) {
    foreach (unserialize((string) file_get_contents($messung), ['allowed_classes' => false]) as $datei => $treffer) {
        $datei = str_replace('/srv/installer/public/', APP, $datei);
        foreach ($treffer as $zeile => $wert) {
            $zeilen[$datei][$zeile] = max($zeilen[$datei][$zeile] ?? -1, $wert > 0 ? 1 : -1);
        }
    }
}
if ($zeilen === []) {
    fwrite(STDERR, "Keine Messwerte gefunden.\n");
    exit(1);
}

$quellen = [];
foreach (new RecursiveIteratorIterator(new RecursiveDirectoryIterator(APP, FilesystemIterator::SKIP_DOTS)) as $datei) {
    $pfad = $datei->getPathname();
    // Vorlage und erzeugte Konfiguration enthalten nur Konstanten.
    if ($datei->getExtension() === 'php' && !preg_match('~/public/(vendor/|uploads/|config)~', $pfad)) {
        $quellen[] = $pfad;
    }
}
$filter = new Filter();
$filter->includeFiles($quellen);
$abdeckung = new CodeCoverage((new Selector())->forLineCoverage($filter), $filter);
$abdeckung->append(RawCodeCoverageData::fromXdebugWithoutPathCoverage($zeilen), 'Alle Tests');
(new HtmlBericht())->process($abdeckung, '/build/abdeckung/php');

$werte = [];
$gruppen = ['php_logik' => [0, 0], 'php_gesamt' => [0, 0]];
foreach ($abdeckung->getReport() as $knoten) {
    if (!$knoten instanceof SebastianBergmann\CodeCoverage\Node\File) {
        continue;
    }
    $name = str_replace(APP, '', $knoten->pathAsString());
    [$getroffen, $gesamt] = [$knoten->numberOfExecutedLines(), $knoten->numberOfExecutableLines()];
    $werte[$name] = [$getroffen, $gesamt];
    foreach (['php_gesamt' => true, 'php_logik' => (bool) preg_match('~^(includes|api)/~', $name)] as $gruppe => $zaehlt) {
        if ($zaehlt) {
            $gruppen[$gruppe][0] += $getroffen;
            $gruppen[$gruppe][1] += $gesamt;
        }
    }
}
ksort($werte);
foreach ($werte as $name => [$getroffen, $gesamt]) {
    printf("  %-34s %3d/%-3d  %5.1f %%\n", $name, $getroffen, $gesamt, $gesamt ? 100 * $getroffen / $gesamt : 100);
}

$ergebnis = array_map(static fn (array $g): float => $g[1] ? round(100 * $g[0] / $g[1], 1) : 0.0, $gruppen);
$js = '/build/abdeckung/js/coverage-summary.json';
$ergebnis['javascript'] = is_file($js)
    ? (float) json_decode((string) file_get_contents($js), true)['total']['lines']['pct']
    : 0.0;

$mindestwerte = json_decode((string) file_get_contents(__DIR__ . '/../abdeckung.json'), true);
file_put_contents('/build/abdeckung/ergebnis.json', json_encode($ergebnis, JSON_PRETTY_PRINT) . "\n");
$fehler = false;
echo "\n";
foreach ($mindestwerte as $gruppe => $minimum) {
    $ok = $ergebnis[$gruppe] >= $minimum;
    $fehler = $fehler || !$ok;
    printf("  %-12s %5.1f %%  (Minimum %d %%)  %s\n", $gruppe, $ergebnis[$gruppe], $minimum, $ok ? 'ok' : 'ZU NIEDRIG');
}
exit($fehler ? 1 : 0);
