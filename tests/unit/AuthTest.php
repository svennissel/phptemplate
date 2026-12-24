<?php

use PHPUnit\Framework\Attributes\DataProvider;
use PHPUnit\Framework\TestCase;

/** NFA-02: Cookies und HTTPS-Erkennung */
class AuthTest extends TestCase
{
    /** @var array<string, mixed> */
    private array $server;

    protected function setUp(): void
    {
        $this->server = $_SERVER;
        $_SESSION = [];
    }

    protected function tearDown(): void
    {
        $_SERVER = $this->server;
        $_SESSION = [];
    }

    /** @param array<string, mixed> $werte */
    #[DataProvider('verbindungen')]
    public function testErkenntHttps(array $werte, bool $erwartet): void
    {
        unset($_SERVER['HTTPS'], $_SERVER['HTTP_X_FORWARDED_PROTO']);
        $_SERVER = $werte + $_SERVER;
        self::assertSame($erwartet, isSecureServer());
    }

    /** @return array<string, array{array<string, mixed>, bool}> */
    public static function verbindungen(): array
    {
        return [
            'ohne Angabe' => [[], false],
            'HTTPS off' => [['HTTPS' => 'off'], false],
            'HTTPS on' => [['HTTPS' => 'on'], true],
            'HTTPS 1' => [['HTTPS' => '1'], true],
            'hinter Proxy' => [['HTTP_X_FORWARDED_PROTO' => 'https'], true],
            'Proxy ohne HTTPS' => [['HTTP_X_FORWARDED_PROTO' => 'http'], false],
        ];
    }

    #[DataProvider('hostnamen')]
    public function testErmitteltHauptdomain(string $host, string $erwartet): void
    {
        $_SERVER['SERVER_NAME'] = $host;
        self::assertSame($erwartet, getMainDomain());
    }

    /** @return array<string, array{string, string}> */
    public static function hostnamen(): array
    {
        return [
            'Subdomain' => ['einkauf.example.org', 'example.org'],
            'mehrere Subdomains' => ['a.b.example.org', 'example.org'],
            'Hauptdomain' => ['example.org', 'example.org'],
            'localhost' => ['localhost', 'localhost'],
            'IP-Adresse' => ['192.168.1.20', '192.168.1.20'],
        ];
    }

    public function testOhneSitzungNichtAngemeldet(): void
    {
        self::assertFalse(isLoggedIn());
        self::assertNull(getLoginHash());
        self::assertNull(getCurrentUser());
        self::assertFalse(loginByHash(''));
    }

    public function testSitzungMitUnbekanntemHashIstKeinBenutzer(): void
    {
        $_SESSION[SESSION_HASH_KEY] = 'gibt-es-nicht';
        self::assertTrue(isLoggedIn());
        self::assertSame('gibt-es-nicht', getLoginHash());
        self::assertNull(getCurrentUser());
    }
}
