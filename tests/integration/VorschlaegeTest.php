<?php

/** FA-401 bis FA-404: Vorschläge */
class VorschlaegeTest extends IntegrationsTest
{
    /** @return list<string> */
    private function vorschlaege(int $liste, string $text): array
    {
        return $this->angemeldet()->get("api/suggestions.php?list_id=$liste&q=" . urlencode($text))->daten();
    }

    private function frueherVerwendet(int $liste, string $name, int $anzahl, string $zuletzt = '2026-01-01'): void
    {
        $this->sql(
            'INSERT INTO shopping_item_usage (list_id, name, usage_count, last_added_at) VALUES (?, ?, ?, ?)',
            [$liste, $name, $anzahl, $zuletzt]
        );
    }

    /** FA-401 */
    public function testTeilstringSortiertNachHaeufigkeitDannDatum(): void
    {
        $liste = $this->neueListe();
        $this->frueherVerwendet($liste, 'Milch', 2);
        $this->frueherVerwendet($liste, 'Buttermilch', 5);
        $this->frueherVerwendet($liste, 'Hafermilch', 2, '2026-06-01');
        $this->frueherVerwendet($liste, 'Brot', 9);
        self::assertSame(['Buttermilch', 'Hafermilch', 'Milch'], $this->vorschlaege($liste, 'milch'));
    }

    /** FA-401 */
    public function testBereitsVorhandeneFehlenUndHoechstensZehn(): void
    {
        $liste = $this->neueListe();
        addShoppingListItem($liste, 'Artikel vorhanden');
        for ($i = 1; $i <= 12; $i++) {
            $this->frueherVerwendet($liste, "Artikel $i", $i);
        }
        $vorschlaege = $this->vorschlaege($liste, 'Artikel');
        self::assertCount(10, $vorschlaege);
        self::assertSame('Artikel 12', $vorschlaege[0]);
        self::assertNotContains('Artikel vorhanden', $vorschlaege);
    }

    /** FA-404 */
    public function testVorschlaegeGeltenNurFuerDieseListe(): void
    {
        $this->frueherVerwendet($this->neueListe(), 'Seife', 3);
        self::assertSame([], $this->vorschlaege($this->neueListe(), 'Seife'));
    }

    /** FA-106 */
    public function testOhneAnmeldung401(): void
    {
        $browser = (new Browser())->get('api/suggestions.php?list_id=1&q=Milch');
        self::assertSame(401, $browser->status);
        self::assertSame(['error' => 'Nicht eingeloggt'], $browser->daten());
        $browser->cookies = ['einkauf_hash' => self::NUTZER];
        self::assertSame(200, $browser->get('api/suggestions.php?list_id=1&q=Milch')->status);
    }

    public function testLeereAnfrageLiefertNichts(): void
    {
        self::assertSame([], $this->vorschlaege($this->neueListe(), ' '));
        self::assertSame([], $this->vorschlaege(0, 'Milch'));
    }

    /** FA-401: Löschen eines Eintrags erhält die Statistik. */
    public function testNutzungWirdGezaehltUndUeberlebtLoeschen(): void
    {
        $liste = $this->neueListe();
        for ($i = 0; $i < 2; $i++) {
            deleteShoppingListItem($this->eintrag($liste, 'Eier'));
        }
        $anzahl = $this->sql('SELECT usage_count FROM shopping_item_usage WHERE list_id = ? AND name = ?', [$liste, 'Eier']);
        self::assertSame(2, (int) $anzahl->fetchColumn());
        self::assertSame(['Eier'], $this->vorschlaege($liste, 'ei'));
    }
}
