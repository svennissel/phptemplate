<?php

use PHPUnit\Framework\Attributes\DataProvider;

/** FA-601, FA-602: Profil und Profilbild */
class ProfilTest extends IntegrationsTest
{
    private const BILDER = 'http://einkauf.test/uploads/logos/';

    /** Erzeugt ein Bild: linke Hälfte rot, rechte Hälfte blau. */
    private function bild(string $format, int $breite = 400, int $hoehe = 200): CURLFile
    {
        $bild = imagecreatetruecolor($breite, $hoehe);
        imagefilledrectangle($bild, 0, 0, intdiv($breite, 2) - 1, $hoehe, (int) imagecolorallocate($bild, 255, 0, 0));
        imagefilledrectangle($bild, intdiv($breite, 2), 0, $breite, $hoehe, (int) imagecolorallocate($bild, 0, 0, 255));
        $pfad = (string) tempnam('/tmp', 'bild');
        ('image' . $format)($bild, $pfad);
        return new CURLFile($pfad, 'image/' . $format, 'bild.' . $format);
    }

    private function profilbild(int $nutzer): ?string
    {
        return $this->sql('SELECT profile_image FROM users WHERE id = ?', [$nutzer])->fetchColumn() ?: null;
    }

    /** FA-601 */
    public function testZeigtEigeneDatenUndLoginLink(): void
    {
        $nutzer = $this->neuerNutzer();
        $inhalt = $this->angemeldet($nutzer['hash'])->get('profil.php')->inhalt;
        self::assertStringContainsString($nutzer['name'], $inhalt);
        self::assertStringContainsString('http://einkauf.test/login.php?hash=' . $nutzer['hash'], $inhalt);
    }

    /** FA-602 */
    #[DataProvider('formate')]
    public function testHochladenErzeugtZweiQuadratischeBilder(string $format): void
    {
        $nutzer = $this->neuerNutzer();
        $browser = $this->angemeldet($nutzer['hash'])->post('profil.php', ['profile_image' => $this->bild($format)]);
        self::assertSame('profil.php', $browser->ziel, $browser->inhalt);

        $name = (string) $this->profilbild($nutzer['id']);
        self::assertMatchesRegularExpression('/^[0-9a-f]+\.webp$/', $name);
        foreach ([200 => $name, 30 => str_replace('.webp', '_30.webp', $name)] as $groesse => $datei) {
            [$breite, $hoehe, $typ] = (array) getimagesize(self::BILDER . $datei);
            self::assertSame([$groesse, $groesse, IMAGETYPE_WEBP], [$breite, $hoehe, $typ]);
        }
    }

    /** @return array<string, array{string}> */
    public static function formate(): array
    {
        return ['JPEG' => ['jpeg'], 'PNG' => ['png'], 'GIF' => ['gif'], 'WebP' => ['webp'], 'AVIF' => ['avif']];
    }

    /** FA-602 */
    public function testZuschnittWirdUebernommen(): void
    {
        $nutzer = $this->neuerNutzer();
        $this->angemeldet($nutzer['hash'])->post('profil.php', [
            'profile_image' => $this->bild('png'),
            'crop_data' => '200,0,400,200',
        ]);
        $bild = imagecreatefromwebp(self::BILDER . $this->profilbild($nutzer['id']));
        self::assertNotFalse($bild);
        $farbe = imagecolorsforindex($bild, (int) imagecolorat($bild, 20, 100));
        self::assertGreaterThan(200, $farbe['blue'], 'Ausgewählt war nur die blaue rechte Hälfte');
        self::assertLessThan(60, $farbe['red']);
    }

    /** FA-602 */
    public function testKeinBildWirdAbgelehnt(): void
    {
        $nutzer = $this->neuerNutzer();
        foreach (['kein bild', "GIF89a\x10\x00\x10\x00kaputt", '<svg xmlns="http://www.w3.org/2000/svg"/>'] as $inhalt) {
            $browser = $this->angemeldet($nutzer['hash'])
                ->post('profil.php', ['profile_image' => new CURLStringFile($inhalt, 'bild.png', 'image/png')]);
            self::assertStringContainsString('kein lesbares Bild', $browser->inhalt);
            self::assertNull($this->profilbild($nutzer['id']));
        }
    }

    /** FA-602 */
    public function testOhneDateiBleibtProfilUnveraendert(): void
    {
        $nutzer = $this->neuerNutzer();
        $browser = $this->angemeldet($nutzer['hash'])->post('profil.php', ['profile_image' => new CURLStringFile('', '')]);
        self::assertSame(200, $browser->status);
        self::assertNull($this->profilbild($nutzer['id']));
    }

    /** FA-1102 */
    public function testAndroidAppWirdAngebotenSobaldEsSieGibt(): void
    {
        $browser = $this->angemeldet();
        $ordner = '/srv/app/public/app';
        self::assertStringNotContainsString('Android-App', $browser->get('profil.php')->inhalt);
        mkdir($ordner);
        try {
            file_put_contents("$ordner/version.json", '{"versionCode":2,"versionName":"1.1","file":"app/einkauf-2.apk","sha256":"x"}');
            $inhalt = $browser->get('profil.php')->inhalt;
            self::assertStringContainsString('href="app/einkauf-2.apk"', $inhalt);
            self::assertStringContainsString(
                'intent://einkauf.test/login.php?hash=' . self::NUTZER . '#Intent;scheme=http;package=it.nissel.einkauf;end',
                $inhalt
            );
            file_put_contents("$ordner/version.json", 'kaputt');
            self::assertStringNotContainsString('Android-App', $browser->get('profil.php')->inhalt);
        } finally {
            unlink("$ordner/version.json");
            rmdir($ordner);
        }
    }
}
