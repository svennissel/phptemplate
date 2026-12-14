# Einkauf – Leitfaden für KI-Agenten

Mobile-first Web-App für gemeinsam genutzte Einkaufzettel. PHP 8.5 + Twig + MySQL, ohne Framework.
Die Oberfläche ist deutsch. Login erfolgt ausschließlich über persönliche Hash-Links (keine Passwörter).

Ausführliche Beschreibung von Fachlichkeit, Architektur und Datenmodell: [docs/ARCHITEKTUR.md](docs/ARCHITEKTUR.md).
Diese Datei enthält das, was man bei **jeder** Änderung wissen muss.

## Befehle

```bash
# Abhängigkeiten (Composer liegt in public/, vendor nach public/vendor)
cd public && composer install
npm install && npx playwright install chromium firefox

# PHP-Syntaxcheck geänderter Dateien
php -l public/start.php

# Unit-Tests (PHPUnit 10, tests/*.php)
./run_unittest.sh

# E2E-Tests (Playwright) – IMMER über das Skript starten, nie direkt `npx playwright test`
./run_playwright.sh --project=chromium
./run_playwright.sh --project=chromium tests/e2e/suggestion_selection.spec.ts
```

`run_playwright.sh` legt die Datenbank `testdatabase` aus `tests/setup_test_db.sql` an (mit den Testnutzern
`test-user-hash-123456` und `admin-user-hash-123456`), schreibt den Datenbanknamen in `.test_database`
im Projekt-Root (wird von `includes/db.php` als DB-Override gelesen), führt die Tests aus und räumt danach auf.
Direkt gestartet laufen die Tests gegen die normale Entwicklungs-DB, in der es die Testnutzer nicht gibt –
alle Tests bleiben dann auf der Login-Seite hängen.

- Die Tests laufen gegen `http://einkauf.de/` (lokaler Apache-VHost auf `public/`, siehe `playwright.config.ts`).
- Das Projekt „Mobile Safari“ (WebKit) braucht Systembibliotheken, die lokal evtl. fehlen → `--project=chromium` bzw. `firefox` nutzen.
- Timeout pro Test: 10 s.

## Projektstruktur

```
public/                 Document-Root (alles hier wird deployt)
  index.php             Einstieg: Installer → Login → users.php
  installer.php         Erstinstallation, erzeugt config.php aus config-template.php
  login.php / logout.php
  start.php             Hauptseite: Einkaufzettel anzeigen (+ Formular-Fallback für Schreibaktionen)
  profil.php            Eigenes Profil, Login-Link, Profilbild-Upload
  users.php             Benutzerverwaltung (nur Admins)
  api/sync.php          JSON-Endpunkt: Änderungs-Queue aus der IndexedDB anwenden
  api/suggestions.php   JSON-Endpunkt: Vorschläge für das Eingabefeld
  includes/             Gemeinsame Logik (auth, db, twig, shopping, hash, url, image_processing)
  templates/            Twig-Templates (base.html.twig = Layout mit Bottom-Nav)
  js/db.js              Offline-Queue (IndexedDB) + Sync zum Server
  js/form.js            Copy-to-Clipboard-Helfer
  css/style.css         Einziges eigenes Stylesheet
  css/fontawesome.css   Font-Awesome-Subset (nur benötigte Glyphen)
  sql/schema.sql        Vollständiges Schema für Neuinstallationen
  sql/migration_vN.sql  Inkrementelle Migrationen
  config.php            (nicht versioniert) erzeugt durch den Installer
  uploads/logos/        (nicht versioniert) Profilbilder
tests/                  PHPUnit-Tests + setup_test_db.sql
tests/e2e/              Playwright-Tests
```

## Regeln für Änderungen

### Architektur
- Jede Seite ist ein eigenes PHP-Skript im Stil „Page Controller“: Login prüfen (`requireLogin()`), POST verarbeiten
  (danach immer Redirect → Post/Redirect/Get), Daten laden, `$twig->render(...)`.
- **Kein HTML in PHP.** Darstellung ausschließlich in Twig. Wiederverwendbare UI-Teile (Modals, Listen) als
  eigenes Template per `{% include %}` (Beispiel: `user_edit_modal.html.twig`).
- Gemeinsame Logik gehört nach `public/includes/` und wird per `require_once` eingebunden. Es gibt keine Klassen,
  nur Funktionen und die Globals `$pdo` und `$twig`.
- Jede Seite rendert `lists` (für die Bottom-Nav) und `currentUser` mit – sonst fehlt die Navigation.
- Assets in Templates immer über `{{ asset('pfad') }}` einbinden (hängt `?v=<filemtime>` für Cache-Busting an).

### Schreibaktionen auf dem Einkaufzettel
Einträge hinzufügen/löschen/Menge ändern laufen **zweigleisig**:
1. **Primär (JS):** optimistisches DOM-Update → `addToSyncQueue(action, data)` (`js/db.js`) → `POST api/sync.php`.
2. **Fallback (ohne JS):** klassische POST-Formulare an `start.php` mit gleichem `action`-Namen.

Wer eine Aktion ändert oder hinzufügt, muss **beide** Pfade (`start.php` und `api/sync.php`) konsistent halten
und gemeinsame Logik in `includes/shopping.php` ablegen (z. B. `addShoppingListItem()`, das auch die
Vorschlagsstatistik pflegt).

### Datenbank
- Ausschließlich PDO mit Prepared Statements. Kein `SELECT *`, Spalten immer explizit nennen.
- Schemaänderung = drei Stellen anpassen:
  1. neue Datei `public/sql/migration_v<N>.sql` (letzte Zeile: `UPDATE meta_info SET value = '<N>' WHERE \`key\` = 'schema_version';`)
  2. `public/sql/schema.sql` (Endstand + `schema_version` auf N)
  3. `tests/setup_test_db.sql` (identisch zu schema.sql + Testnutzer)
- Migrationen laufen automatisch bei jedem Request in `includes/db.php` (solange `migration_v<version+1>.sql` existiert).
  Aktuelle Schema-Version: **4**.

### Sicherheit
- Geschützte Seiten rufen `requireLogin()` auf; Admin-Seiten prüfen zusätzlich `$currentUser['is_admin']`.
- Twig-Autoescaping (`html`) nicht umgehen. Vorsicht bei Werten in Inline-JS/`onclick`-Attributen.
- JSON-Endpunkte sollen bei fehlendem Login `401` liefern (wie `api/sync.php`), nicht umleiten.

### UI/UX
- Mobile-first, Layout ist auf max. 480 px Breite ausgelegt. Neue Styles nur in `public/css/style.css`.
- Wichtige Aktionen über Modals statt Seitenwechsel. Vollflächige Modals mit `history.pushState` öffnen und auf
  `popstate` schließen, damit der Zurück-Button des Browsers das Modal schließt (Muster: `openCreateListDialog()` in `start.html.twig`).
- Icons: Font Awesome als Subset. Neues Icon → Unicode in `public/css/fontawesome.css` **und** in `UNICODES`
  in `update_fontawesome.sh` eintragen, dann `./update_fontawesome.sh` ausführen (braucht `pyftsubset`).
- UI-Texte auf Deutsch. Code-Kommentare sind überwiegend deutsch gehalten.

### Qualitätssicherung
- Neue Features bekommen Tests: Seiten/Abläufe als Playwright-Test in `tests/e2e/`, reine PHP-Logik als PHPUnit-Test in `tests/`.
- Nach jeder Änderung: `php -l` auf geänderte PHP-Dateien und `./run_unittest.sh`.
  Nach größeren Änderungen zusätzlich `./run_playwright.sh --project=chromium`.
- E2E-Tests legen ihre Daten selbst an (eigene Liste pro Test), da alle Tests eine frische `testdatabase` teilen.

## Fallstricke

- `index.php` leitet eingeloggte Nutzer auf `users.php`, das Nicht-Admins weiter auf `start.php` schickt.
- Twig-Cache: in Produktion aktiv (`TWIG_CACHE_DIR`). Nach Template-Änderungen muss er auf dem Server geleert werden.
- Temporäre IDs: neue Einträge heißen clientseitig `temp-<timestamp>`, bis `sync-completed` die Server-ID liefert.
  Mengenänderungen an `temp-`-Einträgen werden nicht synchronisiert; das Löschen eines noch nicht synchronisierten
  Eintrags entfernt ihn nur aus dem DOM (der `add_item`-Auftrag bleibt in der Queue → Eintrag kommt nach Reload wieder).
- Vorschlagsauswahl im Eingabefeld: Eine Auswahl aus der `<datalist>` (Input-Event ohne `inputType` bzw.
  `insertReplacementText`) fügt sofort hinzu; manuelles Tippen (`insertText`) nie – auch wenn der Text exakt passt.
- `api/suggestions.php` nutzt `requireLogin()` und leitet daher bei fehlender Session um statt `401` zu liefern.
- Es gibt keinen CSRF-Schutz und keine Rechte pro Liste: jeder eingeloggte Nutzer sieht und bearbeitet alle Listen.
- `.gitignore` enthält `.tc_database`, das Testskript schreibt aber `.test_database` (wird nach dem Lauf gelöscht).
- Deployment erfolgt manuell per rsync von `public/` (lokales, nicht versioniertes `sync.sh`); `config.php`
  und `uploads/` werden dabei nicht überschrieben, der Twig-Cache auf dem Server wird vorher geleert.
