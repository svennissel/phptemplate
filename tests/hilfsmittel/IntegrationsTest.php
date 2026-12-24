<?php

use PHPUnit\Framework\TestCase;

/**
 * Basis für Tests gegen echte Datenbank und echten Webserver. Jeder Test legt eigene Listen und Benutzer an,
 * weil die Browser-Tests gleichzeitig dieselbe Datenbank nutzen.
 */
abstract class IntegrationsTest extends TestCase
{
    protected const NUTZER = 'test-user-hash-123456';
    protected const ADMIN = 'admin-user-hash-123456';

    /** @param list<mixed> $werte */
    protected function sql(string $sql, array $werte = []): PDOStatement
    {
        global $pdo;
        $abfrage = $pdo->prepare($sql);
        $abfrage->execute($werte);
        return $abfrage;
    }

    protected function neueListe(string $name = 'Integrationsliste'): int
    {
        global $pdo;
        $this->sql('INSERT INTO shopping_lists (name) VALUES (?)', [$name]);
        return (int) $pdo->lastInsertId();
    }

    protected function eintrag(int $liste, string $name, int $menge = 1): int
    {
        $eintrag = addShoppingListItem($liste, $name, amount: $menge);
        self::assertNotNull($eintrag);
        return $eintrag['id'];
    }

    /** @return array{id: int, name: string, hash: string} */
    protected function neuerNutzer(bool $admin = false): array
    {
        global $pdo;
        $hash = createHash();
        $name = 'Nutzer ' . $hash;
        $this->sql('INSERT INTO users (name, hash, is_admin) VALUES (?, ?, ?)', [$name, $hash, (int) $admin]);
        return ['id' => (int) $pdo->lastInsertId(), 'name' => $name, 'hash' => $hash];
    }

    protected function angemeldet(string $hash = self::NUTZER): Browser
    {
        $browser = new Browser();
        $browser->get('login.php?hash=' . urlencode($hash));
        self::assertSame('start.php', $browser->ziel);
        return $browser;
    }

    /** @return list<array{name: string, amount: int}> */
    protected function eintraege(int $liste): array
    {
        return array_map(
            static fn (array $e): array => ['name' => $e['name'], 'amount' => (int) $e['amount']],
            getShoppingListItems($liste)
        );
    }
}
