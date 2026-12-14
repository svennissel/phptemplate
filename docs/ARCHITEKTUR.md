# Einkauf – Fachlichkeit, Technik und Architektur

Ergänzt [CLAUDE.md](../CLAUDE.md) (Befehle, Regeln, Fallstricke) um das Gesamtbild.

## 1. Fachlichkeit

Die App ist ein gemeinsam genutzter Einkaufzettel für einen kleinen, geschlossenen Personenkreis
(z. B. Familie/WG), optimiert für die Nutzung am Smartphone im Laden.

### Begriffe

| Begriff | Bedeutung | Tabelle |
|---|---|---|
| Benutzer | Person mit persönlichem Login-Link; optional Admin und Profilbild | `users` |
| Einkaufzettel (Liste) | Benannte Liste, z. B. „Supermarkt“, „Drogerie“. Alle Benutzer sehen alle Listen. | `shopping_lists` |
| Eintrag (Artikel) | Etwas, das gekauft werden soll, mit Menge ≥ 1 und dem Benutzer, der ihn angelegt hat | `shopping_list_items` |
| Vorschlag | Früher auf dieser Liste verwendeter Artikelname, nach Häufigkeit sortiert | `shopping_item_usage` |
| Login-Link | `login.php?hash=<hash>`; der Hash ist das einzige Zugangsmerkmal | `users.hash` |

### Anwendungsfälle

- **Anmelden:** Benutzer öffnet seinen Login-Link. Danach bleibt er über Cookie (1 Jahr), Session und
  `localStorage` angemeldet. Ein Admin verteilt die Links (Benutzerverwaltung / Profilseite mit Kopier-Button).
- **Einkaufzettel anlegen:** „+“ in der Kopfzeile von `start.php` → Modal → neue Liste. Jede Liste erscheint als
  Eintrag in der unteren Navigationsleiste.
- **Eintrag hinzufügen:** Text ins Eingabefeld, Enter oder „+“. Während der Eingabe erscheinen Vorschläge
  (Treffer per Teilstring, nur Artikel, die gerade nicht auf der Liste stehen, max. 10).
  Wird ein Vorschlag **ausgewählt**, wird er sofort hinzugefügt. Wird derselbe Text **getippt**, passiert erst bei Enter etwas.
- **Menge ändern:** „+“/„–“ am Eintrag, Untergrenze 1.
- **Eintrag abhaken/löschen:** Papierkorb → Eintrag wird markiert, 3 Sekunden lang per „Rückgängig“ zurückholbar,
  danach endgültig gelöscht. Die Nutzungsstatistik bleibt erhalten und speist künftige Vorschläge.
- **Wer kauft mit?** In der Kopfzeile erscheinen die Profilbilder aller Benutzer, die Einträge auf der aktuellen
  Liste haben. Klick öffnet das Bild groß.
- **Profil:** eigener Login-Link, Profilbild hochladen und zuschneiden (Croppie). Gespeichert werden 200×200 und 30×30 als WebP.
- **Benutzerverwaltung (Admin):** Benutzer anlegen (Hash wird erzeugt), umbenennen, Admin-Recht setzen, löschen
  (nicht sich selbst). Einträge gelöschter Benutzer bleiben bestehen (`user_id` → `NULL`).

Bewusst **nicht** vorhanden: Passwörter, Rechte pro Liste, Listen umbenennen/löschen in der UI, Kategorien/Sortierung.

## 2. Technik

| Bereich | Technik |
|---|---|
| Server | PHP ≥ 8.5 (Extensions: pdo, intl, gd, zlib), Apache, kein Framework |
| Templates | Twig 3 (Autoescape `html`, eigene Funktion `asset()`) |
| Datenbank | MySQL/MariaDB, InnoDB, utf8mb4 |
| Frontend | Vanilla JS inline in Templates, IndexedDB-Offline-Queue (`js/db.js`), Croppie für Bildzuschnitt |
| Styles | eigenes `style.css`, Font Awesome 7 als Glyph-Subset |
| PWA-Ansätze | `site.webmanifest`, Icons; kein Service Worker |
| Tests | PHPUnit 10 (`tests/`), Playwright (`tests/e2e/`, Chromium/Firefox/Mobile) |
| Abhängigkeiten | Composer in `public/` (→ `public/vendor`), npm im Root nur für Tests |

## 3. Architektur

### 3.1 Request-Ablauf (Seiten)

```
Browser ──GET/POST──▶ public/<seite>.php
                         ├─ config.php fehlt? → installer.php
                         ├─ require includes/auth.php   (Session-Start, Login-Funktionen, lädt db.php)
                         │     └─ includes/db.php        ($pdo, DB-Override, Auto-Migration)
                         ├─ require includes/twig.php   ($twig)
                         ├─ $currentUser = requireLogin()   (sonst Redirect login.php)
                         ├─ POST? → Aktion ausführen → Redirect (PRG)
                         └─ Daten laden → $twig->render('<seite>.html.twig', [...])
```

Templates erben von `base.html.twig` (Kopfzeile mit Blöcken `pageTitle`/`topbarActions`, Inhalt, Bottom-Nav mit
allen Listen + Benutzer + Profil, Sync-Indikator, Bild-Modal). `base` schreibt außerdem den Login-Hash in
`localStorage['einkauf_hash']`.

### 3.2 Authentifizierung

1. `login.php` nimmt den Hash aus `?hash=`, Cookie `einkauf_hash` oder Session.
2. `loginByHash()` prüft ihn gegen `users.hash`, legt ihn in die Session und setzt ein `httponly`-Cookie
   (1 Jahr, Domain = Hauptdomain ohne Subdomain, siehe `getMainDomain()`).
3. `requireLogin()` nutzt die Session, sonst das Cookie, sonst Redirect nach `login.php`.
4. Fehlen Session und Cookie (z. B. iOS-Homescreen-App), leitet `login.html.twig` per JS mit dem Hash aus
   `localStorage` erneut auf `login.php?hash=…`.
5. `logout.php` zerstört Session und Cookie und leert `localStorage`.

Neue Hashes: `createHash()` = 16 Zufallsbytes, URL-sicheres Base64 ohne Padding (22 Zeichen).

### 3.3 Einkaufzettel: optimistische UI und Offline-Sync

```
Benutzeraktion (start.html.twig)
  ├─ DOM sofort ändern (neue Einträge mit ID "temp-<timestamp>", Klasse .is-temporary)
  └─ addToSyncQueue(action, data)            js/db.js
        ├─ IndexedDB 'einkauf_db' / Store 'sync_queue' (autoIncrement)
        └─ triggerSync()  – auch alle 30 s, beim Laden und beim 'online'-Event
              └─ POST api/sync.php  Body: [{id, action, data, timestamp}, ...]
                    ├─ eine DB-Transaktion für den ganzen Batch
                    ├─ add_item          {list_id, name, temp_id} → addShoppingListItem()
                    ├─ delete_item       {item_id}
                    └─ update_item_amount {item_id, delta}   (amount = GREATEST(1, amount + delta))
                 Antwort: {success, results: [{action:'add_item', temp_id, server_id}]}
              ├─ gesendete Queue-Einträge löschen
              └─ window-Event 'sync-completed' → start.html.twig ersetzt temp-IDs durch server_id
```

Ohne JS funktionieren dieselben Aktionen als POST-Formulare an `start.php` (`action` = `add_item`, `delete_item`,
`update_item_amount`, `create_list`). Listen werden nur über dieses Formular angelegt (nicht über die Queue).

Der Store `items` in der IndexedDB ist angelegt (`saveItemLocally`/`deleteItemLocally`), wird aber derzeit nicht genutzt:
Die Liste wird immer serverseitig gerendert, offline gilt nur die Schreib-Queue.

### 3.4 Vorschläge

- Jeder `addShoppingListItem()`-Aufruf macht ein Upsert in `shopping_item_usage` (`usage_count + 1`, `last_added_at`).
- `GET api/suggestions.php?list_id=&q=` liefert ein JSON-Array von Namen: `name LIKE %q%`, nicht aktuell auf der Liste,
  sortiert nach `usage_count DESC, last_added_at DESC`, max. 10.
- Das Eingabefeld lädt Vorschläge 300 ms nach der letzten Eingabe in eine `<datalist>`.

### 3.5 Datenmodell (Schema-Version 4)

```
meta_info(key PK, value)                          – schema_version
users(id PK, name, hash UNIQUE, is_admin, profile_image, created_at)
shopping_lists(id PK, name, created_at)
shopping_list_items(id PK, list_id FK→shopping_lists ON DELETE CASCADE,
                    user_id FK→users ON DELETE SET NULL, name, amount ≥1 (Default 1), created_at)
shopping_item_usage(PK(list_id, name), list_id FK→shopping_lists ON DELETE CASCADE,
                    usage_count, last_added_at)
```

`profile_image` enthält den Dateinamen `<uniqid>.webp` in `public/uploads/logos/`; das Thumbnail heißt `<uniqid>_30.webp`.

Migrationen: `includes/db.php` liest `schema_version` und führt `sql/migration_v<version+1>.sql` aus, solange solche
Dateien existieren. Setzt eine Migration die Version nicht selbst, erhöht `db.php` sie.

### 3.6 Installation und Konfiguration

- Ohne `public/config.php` leitet jede Seite auf `installer.php`. Der Installer prüft die DB-Verbindung, spielt
  `sql/schema.sql` ein (wenn `meta_info` fehlt), legt den ersten Admin an, prüft das Twig-Cache-Verzeichnis,
  erzeugt `config.php` aus `config-template.php` und loggt den Admin direkt ein.
- Konstanten in `config.php`: `DATABASE_HOST`, `DATABASE`, `DATABASE_USER`, `DATABASE_PASSWORD`, `COOKIE_LIFETIME`,
  `TWIG_CACHE_DIR` (relativ zu `public/`, leer = kein Cache), `LOGIN_COOKIE_NAME`, `SESSION_HASH_KEY`.
- Test-/DB-Override: Existiert `<projekt-root>/.test_database`, verbindet sich `db.php` mit der dort genannten Datenbank.

### 3.7 Tests

| Datei | Prüft |
|---|---|
| `tests/AuthTest.php`, `HashTest.php`, `TwigTest.php` | Hilfsfunktionen und Twig-Bootstrap |
| `e2e/app.spec.ts` | Logout, Installer-Weiterleitung |
| `e2e/users.spec.ts`, `user_add.spec.ts`, `user_delete.spec.ts` | Login per Hash, Profil, Admin-Benutzerverwaltung, Modal + Zurück-Button |
| `e2e/localstorage_login.spec.ts` | Wiederanmeldung über `localStorage` |
| `e2e/shopping_amount.spec.ts` | Eintrag hinzufügen, Menge ändern |
| `e2e/suggestions.spec.ts`, `suggestion_selection.spec.ts` | Vorschläge, Nutzungszählung, Auswahl vs. Tippen |
| `e2e/word_wrap.spec.ts` | Umbruch langer Wörter |
