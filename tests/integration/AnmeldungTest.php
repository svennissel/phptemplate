<?php

use PHPUnit\Framework\Attributes\DataProvider;

/** FA-101 bis FA-106: Anmeldung */
class AnmeldungTest extends IntegrationsTest
{
    /** FA-101, NFA-02 */
    public function testLoginLinkMeldetAnUndSetztSicheresCookie(): void
    {
        $browser = $this->angemeldet();
        self::assertStringContainsString('Einkaufzettel', $browser->get('start.php')->inhalt);

        $browser = new Browser();
        $browser->get('login.php?hash=' . self::NUTZER);
        $cookie = implode("\n", preg_grep('/einkauf_hash/', $browser->setCookie) ?: []);
        self::assertStringContainsStringIgnoringCase('HttpOnly', $cookie);
        self::assertStringContainsStringIgnoringCase('SameSite=Strict', $cookie);
        self::assertStringContainsString('Max-Age=31536000', $cookie);
    }

    /** FA-102 */
    public function testUngueltigerLinkZeigtFehler(): void
    {
        $browser = (new Browser())->get('login.php?hash=falsch');
        self::assertSame(200, $browser->status);
        self::assertStringContainsString('Ungültiger Login-Link', $browser->inhalt);
        self::assertArrayNotHasKey('einkauf_hash', $browser->cookies);
    }

    /** FA-103 */
    #[DataProvider('seiten')]
    public function testCookieGenuegtOhneSitzung(string $seite, string $ziel): void
    {
        $browser = new Browser();
        $browser->cookies = ['einkauf_hash' => self::NUTZER];
        $browser->get($seite);
        self::assertSame($ziel, $browser->ziel);
    }

    /** @return array<string, array{string, string}> */
    public static function seiten(): array
    {
        return [
            'Start' => ['start.php', ''],
            'Index leitet weiter' => ['index.php', 'users.php'],
            'Login leitet weiter' => ['login.php', 'start.php'],
        ];
    }

    /** FA-105 */
    public function testAbmelden(): void
    {
        $browser = $this->angemeldet()->get('logout.php');
        self::assertStringContainsString("localStorage.removeItem('einkauf_hash')", $browser->inhalt);
        self::assertSame('login.php', $browser->get('start.php')->ziel);
    }

    /** FA-106 */
    #[DataProvider('geschuetzteSeiten')]
    public function testGeschuetzteSeitenVerlangenAnmeldung(string $seite): void
    {
        $browser = (new Browser())->get($seite);
        self::assertSame(302, $browser->status);
        self::assertSame('login.php', $browser->ziel);
        self::assertSame('', $browser->inhalt);
    }

    /** @return array<string, array{string}> */
    public static function geschuetzteSeiten(): array
    {
        return [
            'index' => ['index.php'],
            'start' => ['start.php'],
            'profil' => ['profil.php'],
            'users' => ['users.php'],
        ];
    }
}
