<?php
/**
 * Prüft, ob Dokumentation und Projekt zusammenpassen. Aufruf über ./dev docs.
 * Was hier geprüft wird, steht in docs/projekt/TESTS.md, Abschnitt „Dokumentation“.
 */
chdir(__DIR__ . '/../..');
$fehler = [];
$lies = static fn (string $pfad): string => (string) file_get_contents($pfad);

/** @return list<string> */
function dateien(string $verzeichnis, string $muster): array
{
    $treffer = [];
    if (!is_dir($verzeichnis)) {
        return [];
    }
    $filter = new RecursiveCallbackFilterIterator(
        new RecursiveDirectoryIterator($verzeichnis, FilesystemIterator::SKIP_DOTS),
        static fn (SplFileInfo $d): bool => !in_array($d->getFilename(), ['vendor', 'build', '.gradle', 'uploads'], true)
    );
    foreach (new RecursiveIteratorIterator($filter) as $datei) {
        if (preg_match($muster, $datei->getPathname())) {
            $treffer[] = $datei->getPathname();
        }
    }
    sort($treffer);
    return $treffer;
}

$doku = array_merge(glob('*.md') ?: [], dateien('docs', '/\.md$/'));

// 1. Relative Links zeigen auf vorhandene Dateien
foreach ($doku as $datei) {
    preg_match_all('/\]\((?!https?:|#|mailto:)([^)#\s]+)(#[^)]*)?\)/', $lies($datei), $links);
    foreach ($links[1] as $link) {
        if (!file_exists(dirname($datei) . '/' . rawurldecode($link))) {
            $fehler[] = "$datei: Link führt ins Leere: $link";
        }
    }
}

// 2. Jede Dokumentationsdatei ist in docs/README.md verlinkt
foreach (dateien('docs', '/\.md$/') as $datei) {
    $relativ = substr($datei, strlen('docs/'));
    if ($relativ !== 'README.md' && !str_contains($lies('docs/README.md'), "($relativ)")) {
        $fehler[] = "docs/README.md: $relativ ist nicht verlinkt";
    }
}

// 3. Jeder Befehl ist in BETRIEB.md beschrieben und umgekehrt; jedes Skript hat eine Kurzbeschreibung
$betrieb = $lies('docs/projekt/BETRIEB.md');
$befehle = array_map(static fn (string $s): string => basename($s, '.sh'), glob('scripts/*.sh') ?: []);
foreach ($befehle as $befehl) {
    if (!str_contains($betrieb, "`./dev $befehl")) {
        $fehler[] = "docs/projekt/BETRIEB.md: Befehl ./dev $befehl fehlt";
    }
    if (!preg_match('/^# Kurz: \S/m', $lies("scripts/$befehl.sh"))) {
        $fehler[] = "scripts/$befehl.sh: Zeile '# Kurz: …' fehlt";
    }
}
foreach ($doku as $datei) {
    preg_match_all('/`\.\/dev ([a-z][a-z-]*)/', $lies($datei), $genannt);
    foreach (array_diff(array_unique($genannt[1]), $befehle, ['hilfe']) as $unbekannt) {
        $fehler[] = "$datei: Befehl ./dev $unbekannt gibt es nicht";
    }
}

// 4. Jede Anforderung hat einen Test, jeder Test verweist auf eine vorhandene Anforderung
preg_match_all('/^\| ((?:FA|NFA)-\d+) \|/m', $lies('docs/projekt/ANFORDERUNGEN.md'), $anforderungen);
foreach (array_filter(array_count_values($anforderungen[1]), static fn (int $n): bool => $n > 1) as $id => $n) {
    $fehler[] = "docs/projekt/ANFORDERUNGEN.md: $id ist mehrfach vergeben";
}
$testtext = '';
foreach (array_merge(dateien('tests', '/\.(php|ts)$/'), dateien('android', '~/src/(test|androidTest)/.*\.kt$~')) as $datei) {
    $testtext .= $lies($datei);
}
// Bereichsangaben wie „FA-101 bis FA-106“ sind Überschriften und zählen nicht als Nachweis.
$testtext = (string) preg_replace('/N?FA-\d+ bis N?FA-\d+/', '', $testtext);
preg_match_all('/\bN?FA-\d+\b/', $testtext, $getestet);
$getestet = array_unique($getestet[0]);
preg_match_all('/^\| (N?FA-\d+) \|.*\| (?:Hand|Prüfung)[^|]*\|$/m', $lies('docs/projekt/ANFORDERUNGEN.md'), $vonHand);
foreach (array_diff($anforderungen[1], $getestet, $vonHand[1]) as $id) {
    $fehler[] = "$id: Anforderung ohne Test";
}
foreach (array_diff($getestet, $anforderungen[1]) as $id) {
    $fehler[] = "$id: Test verweist auf unbekannte Anforderung";
}

// 5. Schema-Version stimmt überall überein
preg_match("/'schema_version', '(\d+)'/", $lies('public/sql/schema.sql'), $schema);
$migrationen = array_map(static fn (string $m): int => (int) preg_replace('/\D/', '', basename($m)), glob('public/sql/migration_v*.sql') ?: []);
if ((int) $schema[1] !== max($migrationen)) {
    $fehler[] = "schema.sql hat Version {$schema[1]}, die neueste Migration ist v" . max($migrationen);
}
if (!str_contains($lies('docs/projekt/ARCHITEKTUR.md'), "Schema-Version {$schema[1]}")) {
    $fehler[] = "docs/projekt/ARCHITEKTUR.md nennt nicht die Schema-Version {$schema[1]}";
}

// 6. Seiten und Endpunkte sind in ARCHITEKTUR.md beschrieben
foreach (dateien('public', '~^public/(?:api/(?:v\d+/)?)?[a-z_-]+\.php$~') as $datei) {
    $name = substr($datei, strlen('public/'));
    if ($name !== 'config.php' && !str_contains($lies('docs/projekt/ARCHITEKTUR.md'), $name)) {
        $fehler[] = "docs/projekt/ARCHITEKTUR.md: $name ist nicht beschrieben";
    }
}

// 7. KI-Vorgaben bleiben kurz genug, um vollständig beachtet zu werden
if (count((array) file('AGENTS.md')) > 200) {
    $fehler[] = 'AGENTS.md ist länger als 200 Zeilen';
}

foreach ($fehler as $zeile) {
    fwrite(STDERR, "- $zeile\n");
}
echo $fehler === [] ? "Dokumentation: in Ordnung.\n" : count($fehler) . " Abweichungen zwischen Dokumentation und Projekt.\n";
exit($fehler === [] ? 0 : 1);
