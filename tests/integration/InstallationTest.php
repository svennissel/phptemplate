<?php

/**
 * FA-801 bis FA-803: Installer und Migration. Läuft gegen die getrennte Kopie http://installer.test/
 * mit eigener Datenbank, damit die übrigen Tests ungestört bleiben.
 */
class InstallationTest extends IntegrationsTest
{
    private const VERZEICHNIS = '/srv/installer/public/';
    private const FORMULAR = [
        'database_host' => 'test-db', 'database' => 'einkauf_installer', 'database_user' => 'root',
        'database_password' => 'test', 'admin_name' => 'Chefin', 'twig_cache_dir' => '../cache/twig',
    ];

    private Browser $browser;

    protected function setUp(): void
    {
        @unlink(self::VERZEICHNIS . 'config.php');
        $this->db()->exec('DROP DATABASE einkauf_installer; CREATE DATABASE einkauf_installer CHARACTER SET utf8mb4');
        $this->browser = new Browser('http://installer.test/');
    }

    private function db(string $datenbank = ''): PDO
    {
        return new PDO("mysql:host=test-db;dbname=$datenbank;charset=utf8mb4", 'root', 'test', [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        ]);
    }

    /** FA-801 */
    public function testOhneKonfigurationFuehrtJedeSeiteZumInstaller(): void
    {
        foreach (['index.php', 'login.php', 'start.php', 'profil.php', 'users.php'] as $seite) {
            self::assertSame('installer.php', $this->browser->get($seite)->ziel, $seite);
        }
        self::assertStringContainsString('Verbindungsdaten', $this->browser->get('installer.php')->inhalt);
    }

    /** FA-801, FA-803 */
    public function testInstallationLegtSchemaKonfigurationUndAdminAn(): void
    {
        $this->browser->post('installer.php', self::FORMULAR);
        self::assertStringStartsWith('login.php?hash=', $this->browser->ziel, $this->browser->inhalt);
        self::assertFileExists(self::VERZEICHNIS . 'config.php');
        self::assertSame('start.php', $this->browser->get($this->browser->ziel)->ziel);
        self::assertStringContainsString('Noch kein Einkaufzettel vorhanden', $this->browser->get('start.php')->inhalt);
        self::assertSame('index.php', $this->browser->get('installer.php')->ziel, 'Danach ist der Installer gesperrt');

        // Erneute Installation auf vorhandener Datenbank übernimmt den bestehenden Admin.
        unlink(self::VERZEICHNIS . 'config.php');
        $this->browser->post('installer.php', ['admin_name' => 'Andere', 'twig_cache_dir' => ''] + self::FORMULAR);
        $namen = $this->db('einkauf_installer')->query('SELECT name FROM users')->fetchAll(PDO::FETCH_COLUMN);
        self::assertSame(['Chefin'], $namen);
    }

    /** FA-801 */
    public function testFehlerhafteEingabenWerdenGemeldet(): void
    {
        $inhalt = $this->browser->post('installer.php', ['admin_name' => ''] + self::FORMULAR)->inhalt;
        self::assertStringContainsString('sind Pflichtfelder', $inhalt);
        $inhalt = $this->browser->post('installer.php', ['database_password' => 'falsch'] + self::FORMULAR)->inhalt;
        self::assertStringContainsString('Datenbankverbindung fehlgeschlagen', $inhalt);
        $inhalt = $this->browser->post('installer.php', ['twig_cache_dir' => '../../../proc/nein'] + self::FORMULAR)->inhalt;
        self::assertStringContainsString('Twig-Cache-Verzeichnis', $inhalt);
        self::assertFileDoesNotExist(self::VERZEICHNIS . 'config.php');
    }

    /** FA-802: Eine alte Datenbank wird beim ersten Aufruf auf den Stand von schema.sql gebracht. */
    public function testMigrationVonVersion1(): void
    {
        $this->browser->post('installer.php', self::FORMULAR);
        $neu = $this->struktur();

        $this->db()->exec('DROP DATABASE einkauf_installer; CREATE DATABASE einkauf_installer CHARACTER SET utf8mb4');
        $this->db('einkauf_installer')->exec((string) file_get_contents(__DIR__ . '/../daten/schema_v1.sql'));
        self::assertSame('start.php', $this->browser->get('login.php?hash=alter-nutzer')->ziel, $this->browser->inhalt);

        self::assertSame($neu, $this->struktur(), 'Migrationen und schema.sql müssen dasselbe Ergebnis liefern');
        self::assertStringContainsString('Alter Eintrag', $this->browser->get('start.php')->inhalt);
    }

    /** FA-802: Scheitert eine spätere Anweisung, gilt die Migration nicht als erledigt. */
    public function testFehlerhafteMigrationWirdNichtUebersprungen(): void
    {
        $this->browser->post('installer.php', self::FORMULAR);
        $datei = self::VERZEICHNIS . 'sql/migration_v6.sql';
        file_put_contents($datei, "UPDATE meta_info SET value = value;\nALTER TABLE gibt_es_nicht ADD COLUMN x INT;");
        try {
            self::assertSame(500, $this->browser->get('login.php')->status);
            $version = $this->db('einkauf_installer')->query("SELECT value FROM meta_info WHERE `key` = 'schema_version'")->fetchColumn();
            self::assertSame('5', $version);
        } finally {
            unlink($datei);
        }
        self::assertSame(200, $this->browser->get('login.php')->status);
    }

    /** NFA-03 */
    public function testDatenbankfehlerVerraetNichts(): void
    {
        $this->browser->post('installer.php', self::FORMULAR);
        $this->db()->exec('DROP DATABASE einkauf_installer; CREATE DATABASE einkauf_installer');
        $this->browser->get('login.php');
        self::assertSame(500, $this->browser->status);
        self::assertSame('Datenbankverbindung fehlgeschlagen.', $this->browser->inhalt);
    }

    /** @return array<string, list<mixed>> Spalten je Tabelle (ohne Reihenfolge) und Schema-Version */
    private function struktur(): array
    {
        $db = $this->db('einkauf_installer');
        $spalten = $db->query("SELECT CONCAT_WS('|', table_name, column_name, column_type, is_nullable, column_default)
            FROM information_schema.columns WHERE table_schema = 'einkauf_installer' ORDER BY 1");
        $schluessel = $db->query("SELECT CONCAT_WS('|', constraint_name, table_name, referenced_table_name, delete_rule)
            FROM information_schema.referential_constraints WHERE constraint_schema = 'einkauf_installer' ORDER BY 1");
        return [
            'spalten' => $spalten->fetchAll(PDO::FETCH_COLUMN),
            'schluessel' => $schluessel->fetchAll(PDO::FETCH_COLUMN),
            'version' => $db->query('SELECT value FROM meta_info')->fetchAll(PDO::FETCH_COLUMN),
        ];
    }
}
