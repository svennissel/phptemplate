<?php

/** FA-701 bis FA-706: Benutzerverwaltung */
class BenutzerverwaltungTest extends IntegrationsTest
{
    /** @return array{name: string, is_admin: int, hash: string}|null */
    private function lade(int $id): ?array
    {
        $zeile = $this->sql('SELECT name, is_admin, hash FROM users WHERE id = ?', [$id])->fetch();
        return $zeile ?: null;
    }

    /** FA-701 */
    public function testNurAdminsHabenZugriff(): void
    {
        $opfer = $this->neuerNutzer();
        $browser = $this->angemeldet();
        self::assertSame('start.php', $browser->get('users.php')->ziel);
        $browser->post('users.php', ['id' => $opfer['id'], 'action' => 'delete', 'name' => 'x']);
        self::assertSame('start.php', $browser->ziel);
        self::assertNotNull($this->lade($opfer['id']), 'Ohne Admin-Recht darf nichts gelöscht werden');
        self::assertStringContainsString('Admin User', $this->angemeldet(self::ADMIN)->get('users.php')->inhalt);
    }

    /** FA-702, NFA-03 */
    public function testAnlegenErzeugtEigenenZugang(): void
    {
        $name = 'Neu ' . createHash();
        $browser = $this->angemeldet(self::ADMIN)->post('users.php', ['id' => '', 'name' => " $name ", 'is_admin' => 'on']);
        self::assertSame('users.php', $browser->ziel);
        $neu = $this->sql('SELECT hash, is_admin FROM users WHERE name = ?', [$name])->fetch();
        self::assertSame(1, (int) $neu['is_admin']);
        self::assertMatchesRegularExpression('/^[A-Za-z0-9_-]{22}$/', $neu['hash']);
        $this->angemeldet($neu['hash']);
    }

    /** FA-703 */
    public function testBearbeitenBehaeltLoginLink(): void
    {
        $nutzer = $this->neuerNutzer(true);
        $this->angemeldet(self::ADMIN)->post('users.php', ['id' => $nutzer['id'], 'name' => 'Umbenannt', 'action' => 'save']);
        self::assertSame(
            ['name' => 'Umbenannt', 'is_admin' => 0, 'hash' => $nutzer['hash']],
            $this->lade($nutzer['id'])
        );
    }

    /** FA-703 */
    public function testLeererNameWirdAbgelehnt(): void
    {
        $nutzer = $this->neuerNutzer();
        $browser = $this->angemeldet(self::ADMIN)->post('users.php', ['id' => $nutzer['id'], 'name' => ' ']);
        self::assertStringContainsString('Name darf nicht leer sein.', $browser->inhalt);
        self::assertSame($nutzer['name'], $this->lade($nutzer['id'])['name'] ?? null);
    }

    /** FA-703 */
    public function testZuLangerNameZeigtFehler(): void
    {
        $browser = $this->angemeldet(self::ADMIN)->post('users.php', ['id' => '', 'name' => str_repeat('x', 200)]);
        self::assertStringContainsString('Name ist zu lang.', $browser->inhalt);
    }

    /** FA-704, FA-706 */
    public function testLoeschenBehaeltEintraege(): void
    {
        $nutzer = $this->neuerNutzer();
        $liste = $this->neueListe();
        addShoppingListItem($liste, 'Bleibt', $nutzer['id']);
        $browser = $this->angemeldet(self::ADMIN)->post('users.php', ['id' => $nutzer['id'], 'name' => 'x', 'action' => 'delete']);
        self::assertSame('users.php', $browser->ziel);
        self::assertNull($this->lade($nutzer['id']));
        self::assertSame([['name' => 'Bleibt', 'amount' => 1]], $this->eintraege($liste));
        self::assertSame([], getShoppingListUsers($liste));
    }

    /** FA-704 */
    public function testSelbstLoeschenIstVerboten(): void
    {
        $admin = $this->neuerNutzer(true);
        $browser = $this->angemeldet($admin['hash'])->post('users.php', ['id' => $admin['id'], 'name' => 'x', 'action' => 'delete']);
        self::assertStringContainsString('Man kann sich nicht selbst löschen.', $browser->inhalt);
        self::assertNotNull($this->lade($admin['id']));
    }
}
