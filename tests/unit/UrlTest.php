<?php

use PHPUnit\Framework\TestCase;

/** FA-705: vollständiger Login-Link */
class UrlTest extends TestCase
{
    /** @var array<string, mixed> */
    private array $server;

    protected function setUp(): void
    {
        $this->server = $_SERVER;
        $_SERVER['HTTP_HOST'] = 'einkauf.example.org';
        $_SERVER['SCRIPT_NAME'] = '/profil.php';
        unset($_SERVER['HTTPS'], $_SERVER['HTTP_X_FORWARDED_PROTO']);
    }

    protected function tearDown(): void
    {
        $_SERVER = $this->server;
    }

    public function testLinkMitHash(): void
    {
        self::assertSame('http://einkauf.example.org/login.php?hash=a%2Bb', getLoginUrl('a+b'));
    }

    public function testLinkMitHttpsUndUnterverzeichnis(): void
    {
        $_SERVER['HTTPS'] = 'on';
        $_SERVER['SCRIPT_NAME'] = '/familie/profil.php';
        self::assertSame('https://einkauf.example.org/familie/login.php?hash=x', getLoginUrl('x'));
    }

    public function testLinkAusDerApi(): void
    {
        foreach (['/api/v1/users.php', '/api/sync.php'] as $skript) {
            $_SERVER['SCRIPT_NAME'] = $skript;
            self::assertSame('http://einkauf.example.org/login.php?hash=x', getLoginUrl('x'));
        }
    }

    public function testOhneHashNurBasis(): void
    {
        self::assertSame('http://einkauf.example.org/login.php?hash=', getLoginUrl());
    }
}
