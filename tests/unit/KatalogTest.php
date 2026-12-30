<?php

use PHPUnit\Framework\TestCase;

require_once __DIR__ . '/../../public/includes/catalog.php';

/** FA-1201, FA-1203, FA-1205: Aufbau der Kataloge in includes/catalogs/ */
class KatalogTest extends TestCase
{
    /** Die App liest Produkt und Optionen aus dem Namen des Eintrags zurück, z. B. „Big Mac (ohne Käse)“. */
    public function testKatalogeSindEindeutigLesbar(): void
    {
        self::assertContains('mcdonalds', catalogIds());
        foreach (getCatalogs() as $katalog) {
            $alle = [...$katalog['products'], ...$katalog['suggestions']];
            $namen = array_map(mb_strtolower(...), array_column($alle, 'name'));
            self::assertSame(array_unique($namen), $namen, "{$katalog['id']}: Produktnamen sind eindeutig");
            foreach ($alle as $produkt) {
                self::assertMatchesRegularExpression('/^[a-z0-9-]+\.webp$/', $produkt['photo']);
                self::assertDoesNotMatchRegularExpression('/[()]|^\s|\s$|\s\s/u', $produkt['name']);
                self::assertLessThanOrEqual(255, mb_strlen($produkt['name']));
            }
            $fotos = array_column($alle, 'photo');
            self::assertSame(array_unique($fotos), $fotos);
            foreach ($alle as $produkt) {
                $optionen = array_column($produkt['options'] ?? [], 'label');
                self::assertSame(array_unique($optionen), $optionen, $produkt['name']);
                foreach ($optionen as $text) {
                    self::assertDoesNotMatchRegularExpression('/[(),]|^\s|\s$|\s\s/u', $text);
                }
                foreach ($produkt['options'] ?? [] as $option) {
                    self::assertContains($option['needs'] ?? $option['label'], $optionen);
                    self::assertTrue(!isset($option['required']) || isset($option['group']), 'Nur eine Gruppe kann Pflicht sein');
                }
                self::assertLessThanOrEqual(255, mb_strlen($produkt['name'] . ' (' . implode(', ', $optionen) . ')'));
            }
        }
    }

    /** FA-1203: Menü-Optionen folgen auf die eigenen und stehen nur bei dem, was es als Menü gibt. */
    public function testMenueOptionen(): void
    {
        $katalog = array_column(getCatalogs(), null, 'id')['mcdonalds'];
        $produkte = array_column([...$katalog['products'], ...$katalog['suggestions']], null, 'name');
        $menue = ['Menü small mit Pommes', 'Mayo', 'Ketchup', 'Wasser'];
        self::assertSame(['ohne Käse', ...$menue], array_column($produkte['Big Mac']['options'], 'label'));
        self::assertSame($menue, array_column($produkte['McChicken']['options'], 'label'));
        self::assertArrayNotHasKey('options', $produkte['Fanta']);
    }
}
