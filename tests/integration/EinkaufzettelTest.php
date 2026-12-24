<?php

/** FA-201 bis FA-304: Einkaufzettel über Formulare, also auch ohne JavaScript */
class EinkaufzettelTest extends IntegrationsTest
{
    /** FA-201 */
    public function testListeAnlegen(): void
    {
        $browser = $this->angemeldet()->post('start.php', ['action' => 'create_list', 'name' => '  Drogerie  ']);
        self::assertMatchesRegularExpression('/^start\.php\?id=\d+$/', $browser->ziel);
        $id = (int) substr($browser->ziel, strlen('start.php?id='));
        self::assertSame('Drogerie', getShoppingList($id)['name'] ?? null);
    }

    /** FA-201 */
    public function testListeOhneNamenWirdAbgelehnt(): void
    {
        $browser = $this->angemeldet()->post('start.php', ['action' => 'create_list', 'name' => '   ']);
        self::assertSame(200, $browser->status);
        self::assertStringContainsString('Name darf nicht leer sein.', $browser->inhalt);
    }

    /** FA-201 */
    public function testZuLangerListenname(): void
    {
        $browser = $this->angemeldet()->post('start.php', ['action' => 'create_list', 'name' => str_repeat('x', 121)]);
        self::assertStringContainsString('Name ist zu lang.', $browser->inhalt);
    }

    /** FA-202 */
    public function testListenSindFuerAlleSichtbar(): void
    {
        $id = $this->neueListe('Gemeinsam');
        foreach ([self::NUTZER, self::ADMIN] as $hash) {
            self::assertStringContainsString("start.php?id=$id", $this->angemeldet($hash)->get('start.php')->inhalt);
        }
        self::assertContains($id, array_map('intval', array_column(getShoppingLists(), 'id')));
    }

    /** FA-203 */
    public function testUnbekannteListeZeigtErsteListe(): void
    {
        $this->neueListe();
        $erste = getShoppingLists()[0];
        $inhalt = $this->angemeldet()->get('start.php?id=999999999')->inhalt;
        self::assertStringContainsString('name="list_id" value="' . $erste['id'] . '"', $inhalt);
        self::assertNull(getShoppingList(999999999));
    }

    /** FA-301, FA-302, FA-303, FA-304 */
    public function testEintragUeberFormulareVerwalten(): void
    {
        $liste = $this->neueListe();
        $browser = $this->angemeldet();

        $browser->post('start.php', ['action' => 'add_item', 'list_id' => $liste, 'name' => ' Brot ']);
        self::assertSame("start.php?id=$liste", $browser->ziel);
        self::assertSame([['name' => 'Brot', 'amount' => 1]], $this->eintraege($liste));

        $id = getShoppingListItems($liste)[0]['id'];
        $menge = ['action' => 'update_item_amount', 'list_id' => $liste, 'item_id' => $id];
        $browser->post('start.php', $menge + ['delta' => 2]);
        self::assertSame(3, $this->eintraege($liste)[0]['amount']);
        $browser->post('start.php', $menge + ['delta' => -10]);
        self::assertSame(1, $this->eintraege($liste)[0]['amount'], 'Die Menge fällt nie unter 1');

        $browser->post('start.php', ['action' => 'delete_item', 'list_id' => $liste, 'item_id' => $id]);
        self::assertSame("start.php?id=$liste", $browser->ziel);
        self::assertSame([], $this->eintraege($liste));
    }

    /** FA-301 */
    public function testLeererEintragUndUnbekannteListeWerdenIgnoriert(): void
    {
        $liste = $this->neueListe();
        $browser = $this->angemeldet();
        $browser->post('start.php', ['action' => 'add_item', 'list_id' => $liste, 'name' => '   ']);
        $browser->post('start.php', ['action' => 'add_item', 'list_id' => 999999999, 'name' => 'Brot']);
        self::assertSame(302, $browser->status);
        self::assertSame([], $this->eintraege($liste));
    }

    /** FA-307, FA-304 */
    public function testVorhandenerArtikelWirdNurHervorgehoben(): void
    {
        $liste = $this->neueListe();
        $id = $this->eintrag($liste, 'Bio Milch');
        $browser = $this->angemeldet()->post('start.php', ['action' => 'add_item', 'list_id' => $liste, 'name' => ' bio  MILCH ']);
        self::assertSame("start.php?id=$liste&vorhanden=$id", $browser->ziel);
        self::assertSame([['name' => 'Bio Milch', 'amount' => 1]], $this->eintraege($liste));
        self::assertMatchesRegularExpression('/highlight" data-item-id="' . $id . '"/', $browser->get($browser->ziel)->inhalt);
    }

    /** FA-307: Umlaute unterscheiden Artikel, anders als in der Datenbank-Sortierung. */
    public function testUmlauteSindVerschiedeneArtikel(): void
    {
        $liste = $this->neueListe();
        $this->eintrag($liste, 'Öl');
        $this->eintrag($liste, 'Ol');
        self::assertCount(2, $this->eintraege($liste));
    }

    /** FA-306 */
    public function testBeteiligteDerListe(): void
    {
        $liste = $this->neueListe();
        $nutzer = $this->neuerNutzer();
        addShoppingListItem($liste, 'Milch', $nutzer['id']);
        addShoppingListItem($liste, 'Brot', $nutzer['id']);
        addShoppingListItem($liste, 'Ohne Benutzer');

        self::assertSame([$nutzer['name']], array_column(getShoppingListUsers($liste), 'name'));
        self::assertStringContainsString(
            'title="' . $nutzer['name'] . '"',
            $this->angemeldet()->get("start.php?id=$liste")->inhalt
        );
    }

    /** NFA-01 */
    public function testNamenWerdenAlsTextAusgegeben(): void
    {
        $liste = $this->neueListe('<b>Liste</b>');
        addShoppingListItem($liste, '<script>alert(1)</script>');
        $inhalt = $this->angemeldet()->get("start.php?id=$liste")->inhalt;
        self::assertStringNotContainsString('<script>alert(1)</script>', $inhalt);
        self::assertStringNotContainsString('<b>Liste</b>', $inhalt);
        self::assertStringContainsString('&lt;script&gt;alert(1)&lt;/script&gt;', $inhalt);
    }
}
