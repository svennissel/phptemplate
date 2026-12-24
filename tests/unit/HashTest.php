<?php

use PHPUnit\Framework\TestCase;

/** NFA-02: Zugänge sind nicht erratbar und in Links verwendbar */
class HashTest extends TestCase
{
    public function testHashIstLangEindeutigUndUrlSicher(): void
    {
        $hashes = [];
        for ($i = 0; $i < 200; $i++) {
            $hashes[] = $hash = createHash();
            self::assertMatchesRegularExpression('/^[A-Za-z0-9_-]{22}$/', $hash, '16 Zufallsbytes als URL-sicheres Base64');
        }
        self::assertCount(200, array_unique($hashes));
    }
}
