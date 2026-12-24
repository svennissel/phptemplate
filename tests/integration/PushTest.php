<?php

/**
 * FA-1007: Push an die Android-Apps, gegen einen nachgebauten Firebase-Dienst. Die Browser-Tests ändern gleichzeitig
 * Listen und lösen dabei auch Nachrichten aus; geprüft wird deshalb nur, was davon unabhängig ist.
 */
class PushTest extends IntegrationsTest
{
    private const ZUGANG = '/srv/app/einkauf-firebase';
    private static string $ordner;
    /** @var resource */
    private static $dienst;

    public static function setUpBeforeClass(): void
    {
        self::$ordner = sys_get_temp_dir() . '/firebase-' . bin2hex(random_bytes(4));
        mkdir(self::$ordner);
        $schluessel = openssl_pkey_new(['private_key_bits' => 2048]);
        assert($schluessel !== false);
        openssl_pkey_export($schluessel, $privat);
        file_put_contents(self::$ordner . '/oeffentlich.pem', openssl_pkey_get_details($schluessel)['key'] ?? '');
        $dienst = proc_open(
            [PHP_BINARY, '-S', '127.0.0.1:8099', __DIR__ . '/../hilfsmittel/firebase.php'],
            [1 => ['file', '/dev/null', 'w'], 2 => ['file', '/dev/null', 'w']],
            $pipes,
            null,
            ['FIREBASE_ORDNER' => self::$ordner]
        );
        assert($dienst !== false);
        self::$dienst = $dienst;
        for ($versuch = 0; $versuch < 100 && !@fsockopen('127.0.0.1', 8099); $versuch++) {
            usleep(20_000);
        }
        @mkdir(self::ZUGANG);
        file_put_contents(self::ZUGANG . '/dienstkonto.json', json_encode([
            'project_id' => 'test', 'client_email' => 'push@test', 'private_key' => $privat, 'token_uri' => 'http://127.0.0.1:8099/token',
        ]));
    }

    public static function tearDownAfterClass(): void
    {
        global $pdo;
        array_map(unlink(...), [self::ZUGANG . '/dienstkonto.json', ...(array) glob(self::$ordner . '/*')]);
        rmdir(self::ZUGANG);
        rmdir(self::$ordner);
        proc_terminate(self::$dienst);
        $pdo->exec('DELETE FROM push_devices');
        $pdo->exec('DELETE FROM push_token');
    }

    private function kennung(string $zusatz = ''): string
    {
        return 'geraet' . $zusatz . bin2hex(random_bytes(6));
    }

    /** @param list<mixed> $aenderungen */
    private function sync(string $kennung, array $aenderungen = [], string $zugang = self::NUTZER): void
    {
        $browser = new Browser(zugang: $zugang, geraet: $kennung);
        $browser->json('api/v1/sync.php', (string) json_encode(['operations' => $aenderungen]));
        self::assertSame(200, $browser->status);
    }

    /** @return list<array{0: string, 1: array<string, mixed>}> */
    private function anfragen(?string $kennung = null): array
    {
        $alle = array_map(
            static fn (string $zeile): array => json_decode($zeile, true),
            @file(self::$ordner . '/anfragen.log', FILE_IGNORE_NEW_LINES) ?: []
        );
        return array_values(array_filter($alle, static fn (array $a): bool => $kennung === null || ($a[1]['fid'] ?? null) === $kennung));
    }

    private function besitzer(string $kennung): mixed
    {
        return $this->sql('SELECT user_id FROM push_devices WHERE id = ?', [$kennung])->fetchColumn();
    }

    public function testAbgleichMerktSichDasGeraet(): void
    {
        $kennung = $this->kennung();
        [$anna, $ben] = [$this->neuerNutzer(), $this->neuerNutzer()];
        $this->sync($kennung, zugang: $anna['hash']);
        self::assertSame($anna['id'], $this->besitzer($kennung));
        $this->sync($kennung, zugang: $ben['hash']);
        self::assertSame($ben['id'], $this->besitzer($kennung), 'Nach einem Wechsel gehört das Gerät der neuen Person');
        deleteUser($ben['id'], $anna['id']);
        self::assertFalse($this->besitzer($kennung), 'Mit der Person verschwinden ihre Geräte');

        $this->sync('ungueltig!');
        self::assertFalse($this->besitzer('ungueltig!'));
    }

    /** Alle drei Schreibwege wecken die Geräte der anderen. */
    public function testJedeAenderungWecktDieAnderen(): void
    {
        $kennung = $this->kennung();
        $this->sync($kennung);
        $uuid = createUuid();
        $liste = (int) createShoppingList('Push', $uuid);
        $wege = [
            'App' => fn () => $this->sync($this->kennung(), [['op_id' => createUuid(), 'action' => 'add_item', 'data' => ['list_uuid' => $uuid, 'name' => 'Milch']]]),
            'Web-App' => fn () => $this->angemeldet()->json('api/sync.php', (string) json_encode([['action' => 'add_item', 'data' => ['list_id' => $liste, 'name' => 'Brot']]])),
            'Formular' => fn () => $this->angemeldet()->post('start.php', ['action' => 'add_item', 'list_id' => $liste, 'name' => 'Käse']),
        ];
        foreach ($wege as $weg => $aendern) {
            $vorher = count($this->anfragen($kennung));
            $aendern();
            self::assertGreaterThan($vorher, count($this->anfragen($kennung)), $weg);
        }
        [$pfad, $nachricht] = $this->anfragen($kennung)[0];
        self::assertSame('/v1/projects/test/messages:send', $pfad);
        self::assertSame(['fid' => $kennung, 'data' => ['type' => 'sync'], 'android' => ['priority' => 'NORMAL', 'ttl' => '3600s']], $nachricht, 'Google erfährt keine Inhalte');
    }

    public function testDasEigeneGeraetWirdNichtGeweckt(): void
    {
        // Diese Kennung kennt nur der direkte Aufruf: Fremde Änderungen lösen mit ihr keine Nachricht aus.
        [$eigenes, $anderes] = [$this->kennung(), $this->kennung()];
        global $pdo;
        $pdo->beginTransaction();
        rememberPushDevice($eigenes, 1);
        rememberPushDevice($anderes, 1);
        sendPush($eigenes);
        $pdo->rollBack();
        self::assertCount(0, $this->anfragen($eigenes));
        self::assertCount(1, $this->anfragen($anderes));
    }

    public function testAbgemeldeteGeraeteWerdenVergessen(): void
    {
        $kennung = $this->kennung('weg');
        rememberPushDevice($kennung, 1);
        sendPush(null);
        self::assertFalse($this->besitzer($kennung));

        $alt = $this->kennung();
        rememberPushDevice($alt, 1);
        $this->sql('UPDATE push_devices SET seen_at = NOW() - INTERVAL 91 DAY WHERE id = ?', [$alt]);
        forgetOldPushDevices();
        self::assertFalse($this->besitzer($alt));
    }

    public function testZugangWirdGemerktUndNachAblehnungErneuert(): void
    {
        global $pdo;
        rememberPushDevice($this->kennung(), 1);
        sendPush(null);
        $anmeldungen = array_values(array_filter($this->anfragen(), static fn (array $a): bool => $a[0] === 'token'));
        self::assertNotEmpty($anmeldungen);
        self::assertSame('https://www.googleapis.com/auth/firebase.messaging', $anmeldungen[0][1]['scope']);

        $credentials = readPushCredentials();
        self::assertNotNull($credentials);
        // Ohne erreichbaren Dienst kommt der Zugang aus der Datenbank.
        self::assertSame('geheim', getPushAccessToken(['token_uri' => 'http://127.0.0.1:1/'] + $credentials));

        $pdo->exec("UPDATE push_token SET token = 'veraltet'");
        sendPush(null);
        sendPush(null);
        self::assertSame('geheim', $pdo->query('SELECT token FROM push_token')->fetchColumn());
    }

    /** Ein Ausfall von Google darf das Speichern nie stören. */
    public function testUnbrauchbaresDienstkontoStoertDasSpeichernNicht(): void
    {
        global $pdo;
        $datei = self::ZUGANG . '/dienstkonto.json';
        $inhalt = (string) file_get_contents($datei);
        rememberPushDevice($this->kennung(), 1);
        $liste = $this->neueListe();
        try {
            foreach (['{}', str_replace('PRIVATE KEY', 'KAPUTT', $inhalt), str_replace('/token', '/v1/x', $inhalt)] as $i => $kaputt) {
                file_put_contents($datei, $kaputt);
                $pdo->exec('DELETE FROM push_token');
                $browser = $this->angemeldet()->json('api/sync.php', (string) json_encode([['action' => 'add_item', 'data' => ['list_id' => $liste, 'name' => "Artikel $i"]]]));
                self::assertSame(['success' => true, 'results' => []], $browser->daten());
            }
        } finally {
            file_put_contents($datei, $inhalt);
        }
        self::assertCount(3, $this->eintraege($liste));
    }
}
