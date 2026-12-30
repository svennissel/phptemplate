<?php
/**
 * Kataloge: feste Produktauswahl für einen Einkaufzettel, z. B. von McDonald’s. Eine Datei je Katalog in includes/catalogs/,
 * der Dateiname ist die Kennung. Aufbau: docs/projekt/ARCHITEKTUR.md, Abschnitt „Kataloge“.
 */
/** Dateiname statt Eingabe im Pfad: Nur vorhandene Kataloge sind gültig. */
function isCatalog(mixed $id): bool {
    return is_string($id) && in_array($id, catalogIds(), true);
}

/** @return list<string> */
function catalogIds(): array {
    return array_map(static fn(string $file): string => basename($file, '.json'), glob(__DIR__ . '/catalogs/*.json') ?: []);
}

/**
 * Alle Kataloge für die Android-App. photo ist der Dateiname; die App bringt die Fotos mit und lädt nur fehlende vom Server.
 *
 * @return list<array{id:string, name:string, products:list<array<string, mixed>>, suggestions:list<array<string, mixed>>}>
 */
function getCatalogs(): array {
    $catalogs = [];
    foreach (catalogIds() as $id) {
        $catalog = json_decode((string)file_get_contents(__DIR__ . "/catalogs/$id.json"), true, flags: JSON_THROW_ON_ERROR);
        // Was es als Menü gibt, bekommt die gemeinsamen Menü-Optionen. Die Herkunft der Fotos braucht nur ./dev katalog-fotos.
        $forApp = static function (array $product) use ($catalog): array {
            if ($product['menu'] ?? false) {
                $product['options'] = [...$product['options'] ?? [], ...$catalog['menu']];
            }
            return array_diff_key($product, ['photo_source' => true, 'menu' => true]);
        };
        $catalogs[] = [
            'id'          => $id,
            'name'        => $catalog['name'],
            'products'    => array_map($forApp, $catalog['products']),
            'suggestions' => array_map($forApp, $catalog['suggestions'] ?? []),
        ];
    }
    return $catalogs;
}
