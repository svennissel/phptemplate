<?php

/**
 * FA-501, NFA-04: Vertrag von api/sync.php. Die Web-App in der Übergangszeit und alte, noch offene Tabs
 * verlassen sich auf genau dieses Format.
 */
class SyncApiTest extends IntegrationsTest
{
    /** @param list<array<string, mixed>> $aenderungen */
    private function sync(Browser $browser, array $aenderungen): Browser
    {
        return $browser->json('api/sync.php', (string) json_encode($aenderungen));
    }

    /** FA-106 */
    public function testOhneAnmeldung401(): void
    {
        $browser = $this->sync(new Browser(), []);
        self::assertSame(401, $browser->status);
        self::assertSame(['error' => 'Nicht eingeloggt'], $browser->daten());
    }

    /** FA-103 */
    public function testCookieGenuegt(): void
    {
        $browser = new Browser();
        $browser->cookies = ['einkauf_hash' => self::NUTZER];
        self::assertSame(['success' => true, 'results' => []], $this->sync($browser, [])->daten());
    }

    public function testUngueltigeDaten400(): void
    {
        $browser = $this->angemeldet()->json('api/sync.php', 'kein json');
        self::assertSame(400, $browser->status);
        self::assertSame(['error' => 'Ungültige Daten'], $browser->daten());
    }

    /** FA-501 */
    public function testWarteschlangeWirdInReihenfolgeAngewandt(): void
    {
        $liste = $this->neueListe();
        $brot = $this->eintrag($liste, 'Brot');
        $kaese = $this->eintrag($liste, 'Käse');

        $antwort = $this->sync($this->angemeldet(), [
            ['id' => 1, 'action' => 'add_item', 'data' => ['list_id' => $liste, 'name' => ' Milch ', 'temp_id' => 'temp-1'], 'timestamp' => 1],
            ['id' => 2, 'action' => 'update_item_amount', 'data' => ['item_id' => $brot, 'delta' => 2], 'timestamp' => 2],
            ['id' => 3, 'action' => 'update_item_amount', 'data' => ['item_id' => $brot, 'delta' => -1], 'timestamp' => 3],
            ['id' => 4, 'action' => 'delete_item', 'data' => ['item_id' => $kaese], 'timestamp' => 4],
        ]);

        self::assertSame(200, $antwort->status);
        self::assertTrue($antwort->daten()['success']);
        self::assertCount(1, $antwort->daten()['results']);
        self::assertSame('temp-1', $antwort->daten()['results'][0]['temp_id']);
        self::assertIsInt($antwort->daten()['results'][0]['server_id']);
        self::assertSame(
            [['name' => 'Brot', 'amount' => 2], ['name' => 'Milch', 'amount' => 1]],
            $this->eintraege($liste)
        );
    }

    /** FA-302 */
    public function testMengeFaelltNieUnterEins(): void
    {
        $liste = $this->neueListe();
        $id = $this->eintrag($liste, 'Brot');
        $this->sync($this->angemeldet(), [['action' => 'update_item_amount', 'data' => ['item_id' => $id, 'delta' => -5]]]);
        self::assertSame(1, $this->eintraege($liste)[0]['amount']);
    }

    public function testUnvollstaendigeAenderungenWerdenIgnoriert(): void
    {
        $liste = $this->neueListe();
        $id = $this->eintrag($liste, 'Brot');
        $antwort = $this->sync($this->angemeldet(), [
            ['action' => 'add_item', 'data' => ['list_id' => $liste, 'name' => ' ']],
            ['action' => 'add_item', 'data' => ['name' => 'Ohne Liste']],
            ['action' => 'delete_item', 'data' => []],
            ['action' => 'update_item_amount', 'data' => ['item_id' => $id, 'delta' => 0]],
            ['action' => 'gibt_es_nicht'],
            [],
        ]);
        self::assertSame(['success' => true, 'results' => []], $antwort->daten());
        self::assertSame([['name' => 'Brot', 'amount' => 1]], $this->eintraege($liste));
    }

    /** NFA-05: Eine ungültige Änderung blockiert die übrigen nicht. */
    public function testUngueltigeAenderungBlockiertNicht(): void
    {
        $liste = $this->neueListe();
        $antwort = $this->sync($this->angemeldet(), [
            ['action' => 'add_item', 'data' => ['list_id' => 999999999, 'name' => 'Liste fehlt', 'temp_id' => 'u']],
            ['action' => 'add_item', 'data' => ['list_id' => $liste, 'name' => str_repeat('x', 256), 'temp_id' => 'v']],
            ['action' => 'add_item', 'data' => ['list_id' => $liste, 'name' => 'Milch', 'temp_id' => 't']],
        ]);
        self::assertSame(200, $antwort->status);
        self::assertSame(['t'], array_column($antwort->daten()['results'], 'temp_id'));
        self::assertSame([['name' => 'Milch', 'amount' => 1]], $this->eintraege($liste));
    }

    /** NFA-04: Neues Format mit op_id und item_uuid. */
    public function testWiederholungWirktNurEinmal(): void
    {
        $liste = $this->neueListe();
        $uuid = createUuid();
        $paket = [
            ['op_id' => createUuid(), 'action' => 'add_item', 'data' => ['list_id' => $liste, 'name' => 'Milch', 'temp_id' => 't', 'item_uuid' => $uuid]],
            ['op_id' => createUuid(), 'action' => 'update_item_amount', 'data' => ['item_uuid' => $uuid, 'delta' => 2]],
        ];
        $browser = $this->angemeldet();
        $erste = $this->sync($browser, $paket)->daten();
        self::assertSame($erste, $this->sync($browser, $paket)->daten());
        self::assertSame([['name' => 'Milch', 'amount' => 3]], $this->eintraege($liste));
    }

    /** FA-501: Das alte Format erkennt Wiederholungen nicht, deshalb darf nach einem Fehler nichts übrig bleiben. */
    public function testServerfehlerNimmtAllesZurueck(): void
    {
        $liste = $this->neueListe();
        $brot = $this->eintrag($liste, 'Brot');
        $aenderungen = [
            ['action' => 'update_item_amount', 'data' => ['item_id' => $brot, 'delta' => 1]],
            ['action' => 'add_item', 'data' => ['list_id' => $liste, 'name' => 'Milch']],
        ];
        // Eine fremde Sperre auf der Liste lässt den zweiten Schritt scheitern.
        $wartezeit = $this->sql('SELECT @@GLOBAL.innodb_lock_wait_timeout')->fetchColumn();
        $this->sql('SET GLOBAL innodb_lock_wait_timeout = 1');
        $this->sql('START TRANSACTION');
        try {
            $this->sql('SELECT id FROM shopping_lists WHERE id = ? FOR UPDATE', [$liste]);
            self::assertSame(500, $this->sync($this->angemeldet(), $aenderungen)->status);
        } finally {
            $this->sql('ROLLBACK');
            $this->sql('SET GLOBAL innodb_lock_wait_timeout = ' . (int)$wartezeit);
        }
        self::assertSame(200, $this->sync($this->angemeldet(), $aenderungen)->status);
        self::assertSame([['name' => 'Brot', 'amount' => 2], ['name' => 'Milch', 'amount' => 1]], $this->eintraege($liste));
    }
}
