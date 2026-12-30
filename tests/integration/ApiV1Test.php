<?php

/** Vertrag der Schnittstellen der Android-App unter api/v1/ */
class ApiV1Test extends IntegrationsTest
{
    /** @param list<mixed> $aenderungen */
    private function sync(array $aenderungen, ?string $stand = null, string $zugang = self::NUTZER): Browser
    {
        $browser = new Browser(zugang: $zugang);
        return $browser->json('api/v1/sync.php', (string) json_encode(['known_state' => $stand, 'operations' => $aenderungen]));
    }

    /** @return array{0: int, 1: string} ID und UUID */
    private function liste(string $name = 'API-Liste'): array
    {
        $uuid = createUuid();
        return [(int) createShoppingList($name, $uuid), $uuid];
    }

    /**
     * @param array<string, mixed> $daten
     * @return array<string, mixed>
     */
    private function aenderung(string $aktion, array $daten): array
    {
        return ['op_id' => createUuid(), 'action' => $aktion, 'data' => $daten];
    }

    /** FA-106 */
    public function testZugangUndMethodeWerdenGeprueft(): void
    {
        foreach (['sync', 'profile', 'users'] as $endpunkt) {
            $browser = new Browser(zugang: 'falsch');
            $browser->json("api/v1/$endpunkt.php", '{}');
            self::assertSame(401, $browser->status);
            self::assertSame(['error' => 'Nicht angemeldet'], $browser->daten());
            self::assertSame([], $browser->setCookie, 'Die API arbeitet ohne Sitzung');
        }
        self::assertSame(401, $this->sync([], null, strtoupper(self::NUTZER))->status, 'Groß-/Kleinschreibung zählt');
        self::assertSame(405, (new Browser(zugang: self::NUTZER))->get('api/v1/sync.php')->status);
        self::assertSame(400, (new Browser(zugang: self::NUTZER))->json('api/v1/sync.php', 'x')->status);
        self::assertSame(400, $this->sync(array_fill(0, 501, []))->status);
    }

    /** NFA-06 */
    public function testStandEnthaeltAllesAusserZugaengen(): void
    {
        [$liste, $listeUuid] = $this->liste();
        $this->eintrag($liste, 'Milch', 3);
        $antwort = $this->sync([]);
        $stand = $antwort->daten()['snapshot'];

        self::assertContains(['uuid' => $listeUuid, 'name' => 'API-Liste', 'catalog' => null], $stand['lists']);
        $eintrag = array_values(array_filter($stand['items'], static fn (array $e): bool => $e['list_uuid'] === $listeUuid))[0];
        self::assertSame(['Milch', 3, null], [$eintrag['name'], $eintrag['amount'], $eintrag['user_id']]);
        $vorschlag = array_values(array_filter($stand['suggestions'], static fn (array $v): bool => $v['list_uuid'] === $listeUuid))[0];
        self::assertSame(['Milch', 1], [$vorschlag['name'], $vorschlag['count']]);
        self::assertIsInt($vorschlag['last_added']);
        self::assertSame('Test User', $stand['me']['name']);
        self::assertFalse($stand['me']['is_admin']);
        self::assertStringNotContainsString(self::ADMIN, $antwort->inhalt);
        self::assertStringNotContainsString(self::NUTZER, $antwort->inhalt);
    }

    /** NFA-06: Ohne Änderung wird der Stand nicht erneut übertragen. */
    public function testUnveraenderterStandWirdNichtGesendet(): void
    {
        // Andere Tests ändern gleichzeitig Daten, deshalb mehrere Versuche.
        for ($versuch = 0; $versuch < 20; $versuch++) {
            $stand = $this->sync([])->daten()['state'];
            $zweite = $this->sync([], $stand)->daten();
            if ($zweite['state'] === $stand) {
                self::assertArrayNotHasKey('snapshot', $zweite);
                self::assertSame([], $zweite['results']);
                return;
            }
        }
        self::fail('Der Stand war nie unverändert.');
    }

    /** NFA-04, FA-501 */
    public function testKompletterAblaufOffline(): void
    {
        $listeUuid = createUuid();
        [$milch, $brot] = [createUuid(), createUuid()];
        $paket = [
            $this->aenderung('create_list', ['list_uuid' => $listeUuid, 'name' => 'Unterwegs']),
            $this->aenderung('add_item', ['list_uuid' => $listeUuid, 'item_uuid' => $milch, 'name' => 'Milch', 'amount' => 2]),
            $this->aenderung('add_item', ['list_uuid' => $listeUuid, 'item_uuid' => $brot, 'name' => 'Brot']),
            $this->aenderung('update_item_amount', ['item_uuid' => $milch, 'delta' => 1]),
            $this->aenderung('delete_item', ['item_uuid' => $brot]),
        ];
        $antwort = $this->sync($paket)->daten();
        self::assertSame(array_fill(0, 5, 'applied'), array_column($antwort['results'], 'status'));
        self::assertSame(array_column($paket, 'op_id'), array_column($antwort['results'], 'op_id'));

        // Antwort ging verloren, dasselbe Paket kommt noch einmal.
        self::assertSame($antwort['results'], $this->sync($paket)->daten()['results']);
        $liste = (int) findIdByUuid('shopping_lists', $listeUuid);
        self::assertSame([['name' => 'Milch', 'amount' => 3]], $this->eintraege($liste));
    }

    /** FA-307, NFA-05 */
    public function testZweiGeraeteFuegenDasselbeHinzu(): void
    {
        [$liste, $listeUuid] = $this->liste();
        [$erste, $zweite] = [createUuid(), createUuid()];
        $this->sync([$this->aenderung('add_item', ['list_uuid' => $listeUuid, 'item_uuid' => $erste, 'name' => 'Milch', 'amount' => 2])]);
        $antwort = $this->sync(
            [$this->aenderung('add_item', ['list_uuid' => $listeUuid, 'item_uuid' => $zweite, 'name' => 'milch', 'amount' => 5])],
            null,
            self::ADMIN
        )->daten();
        self::assertSame('merged', $antwort['results'][0]['status']);
        self::assertSame($erste, $antwort['results'][0]['item_uuid']);
        self::assertSame([['name' => 'Milch', 'amount' => 5]], $this->eintraege($liste), 'Die größere Menge gilt');

        // Das zweite Gerät kennt die Zusammenführung noch nicht.
        $this->sync([$this->aenderung('update_item_amount', ['item_uuid' => $zweite, 'delta' => 1])], null, self::ADMIN);
        self::assertSame(6, $this->eintraege($liste)[0]['amount']);
        $this->sync([$this->aenderung('delete_item', ['item_uuid' => $zweite])], null, self::ADMIN);
        self::assertCount(1, $this->eintraege($liste), 'Der Eintrag der anderen Person bleibt');
        $this->sync([$this->aenderung('delete_item', ['item_uuid' => $erste])]);
        self::assertSame([], $this->eintraege($liste));
    }

    /** NFA-05 */
    public function testUngueltigeAenderungenWerdenEinzelnAbgelehnt(): void
    {
        [$liste, $listeUuid] = $this->liste();
        $antwort = $this->sync([
            $this->aenderung('add_item', ['list_uuid' => createUuid(), 'item_uuid' => createUuid(), 'name' => 'Liste fehlt']),
            $this->aenderung('add_item', ['list_uuid' => $listeUuid, 'item_uuid' => createUuid(), 'name' => ['kein', 'Text']]),
            $this->aenderung('create_list', ['list_uuid' => 'keine-uuid', 'name' => 'X']),
            $this->aenderung('create_list', ['list_uuid' => createUuid(), 'name' => ' ']),
            $this->aenderung('delete_item', []),
            $this->aenderung('unbekannt', []),
            'kein Objekt',
            $this->aenderung('delete_item', ['item_uuid' => createUuid()]),
            $this->aenderung('add_item', ['list_uuid' => $listeUuid, 'item_uuid' => createUuid(), 'name' => 'Gut', 'amount' => 99999]),
        ])->daten();
        self::assertSame(
            [...array_fill(0, 7, 'rejected'), 'applied', 'applied'],
            array_column($antwort['results'], 'status')
        );
        self::assertSame([['name' => 'Gut', 'amount' => MAX_AMOUNT]], $this->eintraege($liste));
    }

    /** FA-1201 */
    public function testListeMitKatalog(): void
    {
        [$mit, $unbekannt] = [createUuid(), createUuid()];
        $stand = $this->sync([
            $this->aenderung('create_list', ['list_uuid' => $mit, 'name' => 'McDonalds', 'catalog' => 'mcdonalds']),
            $this->aenderung('create_list', ['list_uuid' => $unbekannt, 'name' => 'Unbekannt', 'catalog' => '../catalogs/mcdonalds']),
        ])->daten()['snapshot'];
        $kataloge = array_column($stand['lists'], 'catalog', 'uuid');
        self::assertSame(['mcdonalds', null], [$kataloge[$mit], $kataloge[$unbekannt]]);

        $katalog = array_column($stand['catalogs'], null, 'id')['mcdonalds'];
        self::assertSame('McDonalds', $katalog['name']);
        $produkt = array_column($katalog['products'], null, 'name')['Big Mac'];
        self::assertContains(['label' => 'ohne Käse'], $produkt['options']);
        self::assertContains(['label' => 'Ketchup', 'group' => 'Soße', 'needs' => 'Menü small mit Pommes'], $produkt['options']);
        self::assertSame('big-mac.webp', $produkt['photo']);
        self::assertContains(['name' => 'Fanta', 'photo' => 'fanta.webp'], $katalog['suggestions']);

        // NFA-06: Einen bekannten Katalog schickt der Server nicht noch einmal.
        $browser = new Browser(zugang: self::NUTZER);
        $browser->json('api/v1/sync.php', (string) json_encode(['known_catalogs' => $stand['catalog_state']]));
        self::assertArrayNotHasKey('catalogs', $browser->daten()['snapshot']);
        self::assertSame($stand['catalog_state'], $browser->daten()['snapshot']['catalog_state']);
    }

    /** FA-204 */
    public function testNurAdminsLoeschenListen(): void
    {
        [$liste, $listeUuid] = $this->liste();
        [$andere] = $this->liste('Bleibt');
        $this->eintrag($liste, 'Milch');
        $this->eintrag($andere, 'Brot');
        $loeschen = fn (): array => $this->aenderung('delete_list', ['list_uuid' => $listeUuid]);

        self::assertSame('rejected', $this->sync([$loeschen()])->daten()['results'][0]['status']);
        self::assertCount(1, $this->eintraege($liste), 'Ohne Admin-Recht bleibt alles erhalten');

        $antwort = $this->sync([$loeschen(), $loeschen(), $this->aenderung('delete_list', ['list_uuid' => 'x'])], null, self::ADMIN)->daten();
        self::assertSame(['applied', 'applied', 'rejected'], array_column($antwort['results'], 'status'), 'Schon gelöscht ist kein Fehler');
        self::assertNotContains($listeUuid, array_column($antwort['snapshot']['lists'], 'uuid'));
        self::assertNull(getShoppingList($liste));
        self::assertSame([], $this->eintraege($liste));
        self::assertSame(0, (int) $this->sql('SELECT COUNT(*) FROM shopping_item_usage WHERE list_id = ?', [$liste])->fetchColumn());
        self::assertCount(1, $this->eintraege($andere));

        // Ein anderes Gerät war offline und kennt die Löschung noch nicht.
        $spaet = $this->aenderung('add_item', ['list_uuid' => $listeUuid, 'item_uuid' => createUuid(), 'name' => 'Zu spät']);
        self::assertSame('rejected', $this->sync([$spaet])->daten()['results'][0]['status']);
    }

    /** NFA-05, FA-307: Echte Gleichzeitigkeit, je 12 Anfragen auf einmal. */
    public function testGleichzeitigeAnfragen(): void
    {
        [$liste, $listeUuid] = $this->liste();
        $gleich = $this->aenderung('add_item', ['list_uuid' => $listeUuid, 'item_uuid' => createUuid(), 'name' => 'Selbe Änderung']);
        $anfragen = array_fill(0, 12, [$gleich]);
        for ($i = 0; $i < 12; $i++) {
            $anfragen[] = [$this->aenderung('add_item', ['list_uuid' => $listeUuid, 'item_uuid' => createUuid(), 'name' => 'Selber Artikel'])];
        }
        $multi = curl_multi_init();
        $alle = [];
        foreach ($anfragen as $aenderungen) {
            $curl = curl_init('http://einkauf.test/api/v1/sync.php');
            curl_setopt_array($curl, [
                CURLOPT_RETURNTRANSFER => true,
                CURLOPT_POSTFIELDS => json_encode(['operations' => $aenderungen]),
                CURLOPT_HTTPHEADER => ['X-Einkauf-Zugang: ' . self::NUTZER],
            ]);
            curl_multi_add_handle($multi, $curl);
            $alle[] = $curl;
        }
        do {
            curl_multi_exec($multi, $laufend);
            curl_multi_select($multi);
        } while ($laufend > 0);

        foreach ($alle as $curl) {
            self::assertSame(200, curl_getinfo($curl, CURLINFO_RESPONSE_CODE), (string) curl_multi_getcontent($curl));
        }
        $namen = array_column($this->eintraege($liste), 'name');
        sort($namen);
        self::assertSame(['Selbe Änderung', 'Selber Artikel'], $namen);
    }

    /** NFA-04: Zeilen aus älterem Code haben keine UUID und werden ergänzt. */
    public function testEintraegeOhneUuidWerdenErgaenzt(): void
    {
        $liste = $this->neueListe('Aus altem Code');
        $this->sql('INSERT INTO shopping_list_items (list_id, name) VALUES (?, ?)', [$liste, 'Alt']);
        $stand = $this->sync([])->daten()['snapshot'];
        foreach ([...$stand['lists'], ...$stand['items']] as $zeile) {
            self::assertTrue(isUuid($zeile['uuid']));
        }
    }

    public function testAlteAenderungenWerdenVergessen(): void
    {
        [$alt, $neu] = [createUuid(), createUuid()];
        $this->sql('INSERT INTO applied_operations (op_id, status, applied_at) VALUES (?, "applied", NOW() - INTERVAL 200 DAY), (?, "applied", NOW())', [$alt, $neu]);
        forgetOldOperations();
        $uebrig = $this->sql('SELECT op_id FROM applied_operations WHERE op_id IN (?, ?)', [$alt, $neu])->fetchAll(PDO::FETCH_COLUMN);
        self::assertSame([$neu], $uebrig);
    }

    /** FA-601, FA-602 */
    public function testProfil(): void
    {
        $nutzer = $this->neuerNutzer();
        $browser = new Browser(zugang: $nutzer['hash']);
        $profil = $browser->get('api/v1/profile.php')->daten();
        self::assertSame($nutzer['name'], $profil['name']);
        self::assertSame('http://einkauf.test/login.php?hash=' . $nutzer['hash'], $profil['login_url']);

        $bild = new CURLFile(__DIR__ . '/../../public/web-app-manifest-192x192.png', 'image/png');
        $antwort = $browser->post('api/v1/profile.php', ['profile_image' => $bild, 'crop_data' => '0,0,96,96']);
        self::assertSame(200, $antwort->status);
        self::assertNotFalse(getimagesize('http://einkauf.test/uploads/logos/' . $antwort->daten()['image']));

        self::assertSame(422, $browser->post('api/v1/profile.php', ['crop_data' => '1'])->status);
    }

    /** FA-701, FA-702, FA-703, FA-704, FA-705 */
    public function testBenutzerverwaltung(): void
    {
        self::assertSame(403, (new Browser(zugang: self::NUTZER))->get('api/v1/users.php')->status);

        $admin = $this->neuerNutzer(true);
        $browser = new Browser(zugang: $admin['hash']);
        $senden = fn (array $daten): Browser => $browser->json('api/v1/users.php', (string) json_encode($daten));
        $name = 'App ' . createHash();
        $suche = static fn (Browser $b): ?array => array_values(array_filter(
            $b->daten()['users'],
            static fn (array $u): bool => str_starts_with($u['name'], $name)
        ))[0] ?? null;

        $neu = $suche($senden(['action' => 'save', 'name' => $name, 'is_admin' => true]));
        self::assertTrue($neu['is_admin']);
        self::assertStringStartsWith('http://einkauf.test/login.php?hash=', $neu['login_url']);
        $geaendert = $suche($senden(['action' => 'save', 'id' => $neu['id'], 'name' => "$name B", 'is_admin' => false]));
        self::assertSame(["$name B", false, $neu['login_url']], [$geaendert['name'], $geaendert['is_admin'], $geaendert['login_url']]);
        self::assertNull($suche($senden(['action' => 'delete', 'id' => $neu['id']])));

        self::assertSame('Man kann sich nicht selbst löschen.', $senden(['action' => 'delete', 'id' => $admin['id']])->daten()['error']);
        self::assertSame(422, $senden(['action' => 'save', 'name' => ' '])->status);
        self::assertSame(422, $senden(['action' => 'quatsch'])->status);
    }
}
