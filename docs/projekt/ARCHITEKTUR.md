# Architektur

Was die App leisten muss, steht in [ANFORDERUNGEN.md](ANFORDERUNGEN.md), wie man sie betreibt in [BETRIEB.md](BETRIEB.md).

## 1. Technik

| Bereich | Technik |
|---|---|
| Server | PHP ≥ 8.5 (Extensions: pdo, intl, gd, zlib; für Push curl, openssl), Apache, kein Framework |
| Templates | Twig 3 (Autoescape `html`, eigene Funktion `asset()`) |
| Datenbank | MySQL/MariaDB, InnoDB, utf8mb4 |
| Frontend | JavaScript ohne Framework und Build-Schritt, IndexedDB-Warteschlange (`js/db.js`), Croppie für Bildzuschnitt |
| Styles | eigenes `style.css`, Font Awesome 7 als Glyph-Subset |
| PWA-Ansätze | `site.webmanifest`, Icons; kein Service Worker |
| Tests | PHPUnit, Playwright, pcov (siehe [TESTS.md](TESTS.md)) |
| Abhängigkeiten | Composer in `public/` (→ `public/vendor`), npm im Root nur für Tests; Versionen in den Lock-Dateien |

## 2. Web-App

### 2.1 Request-Ablauf (Seiten)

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
allen Listen + Benutzer + Profil, Sync-Indikator, Bild-Modal). `js/app.js` merkt den Login-Hash zusätzlich in
`localStorage['einkauf_hash']`.

| Skript | Aufgabe |
|---|---|
| `index.php` | Einstieg, leitet zu Installer, Anmeldung oder `users.php` (Nicht-Admins landen von dort auf `start.php`) |
| `installer.php` | Erstinstallation |
| `login.php`, `logout.php` | An- und Abmeldung |
| `start.php` | Einkaufzettel und Formular-Ersatzweg |
| `profil.php` | Eigenes Profil, Profilbild |
| `users.php` | Benutzerverwaltung (Admins) |
| `api/sync.php`, `api/suggestions.php` | JSON-Schnittstellen der Web-App |
| `api/v1/sync.php`, `api/v1/profile.php`, `api/v1/users.php` | JSON-Schnittstellen der Android-App (Abschnitt 3) |
| `config-template.php` | Vorlage, aus der `config.php` entsteht |

Jede Seite hat ihr JavaScript in `public/js/` (`start.js`, `profil.js`, `benutzer.js`, `login.js`).

### 2.2 Authentifizierung

1. `login.php` nimmt den Hash aus `?hash=`, Cookie `einkauf_hash` oder Session.
2. `loginByHash()` prüft ihn gegen `users.hash`, legt ihn in die Session und setzt ein `httponly`-Cookie
   (1 Jahr, Domain = Hauptdomain ohne Subdomain, siehe `getMainDomain()`).
3. `requireLogin()` nutzt die Session, sonst das Cookie, sonst Redirect nach `login.php`.
4. Fehlen Session und Cookie (z. B. iOS-Homescreen-App), leitet `js/login.js` mit dem Hash aus
   `localStorage` erneut auf `login.php?hash=…`.
5. `logout.php` zerstört Session und Cookie und leert `localStorage`.

Neue Hashes: `createHash()` = 16 Zufallsbytes, URL-sicheres Base64 ohne Padding (22 Zeichen).

### 2.3 Einkaufzettel in der Web-App

```
Benutzeraktion (js/start.js)
  ├─ DOM sofort ändern (neue Einträge: selbst vergebene UUID, Klasse .is-temporary)
  └─ addToSyncQueue(action, data, delay)     js/db.js, IndexedDB 'einkauf_db' / 'sync_queue'
        └─ triggerSync(), auch alle 30 s, beim Laden und beim 'online'-Event
              └─ POST api/sync.php  [{op_id, action, data, …}] → {success, results: [{action, temp_id, server_id}]}
                    └─ window-Event 'sync-completed' → js/start.js setzt die Server-ID ein
```

Löschungen werden sofort gespeichert, aber erst nach der Rückgängig-Frist gesendet (`not_before`). So überstehen sie einen
Seitenwechsel. Ohne JavaScript funktionieren dieselben Aktionen als Formulare an `start.php`; Listen werden im Web nur so angelegt.

Die Liste wird immer auf dem Server gerendert; offline gilt nur die Warteschlange. Der Store `items` in der IndexedDB ist ungenutzt.

### 2.4 Vorschläge

- Jeder `addShoppingListItem()`-Aufruf macht ein Upsert in `shopping_item_usage` (`usage_count + 1`, `last_added_at`).
- `GET api/suggestions.php?list_id=&q=` liefert ein JSON-Array von Namen: `name LIKE %q%`, nicht aktuell auf der Liste,
  sortiert nach `usage_count DESC, last_added_at DESC`, max. 10.
- Das Eingabefeld lädt Vorschläge 300 ms nach der letzten Eingabe in eine `<datalist>`.

### 2.5 Datenmodell (Schema-Version 7)

```
meta_info(key PK, value)                          – schema_version
users(id PK, name, hash UNIQUE, is_admin, profile_image, created_at)
shopping_lists(id PK, uuid UNIQUE NULL, name, catalog NULL, created_at)
shopping_list_items(id PK, uuid UNIQUE NULL, list_id FK→shopping_lists ON DELETE CASCADE,
                    user_id FK→users ON DELETE SET NULL, name, amount ≥1 (Default 1), created_at)
shopping_item_usage(PK(list_id, name), list_id FK→shopping_lists ON DELETE CASCADE,
                    usage_count, last_added_at)
applied_operations(op_id PK, user_id, status, item_uuid, target_uuid, applied_at)
push_devices(id PK, user_id FK→users ON DELETE CASCADE, seen_at)
push_token(id PK = 1, token, expires_at)
```

`uuid` darf leer sein, damit älterer Code weiter Zeilen anlegen kann; der Sync der App ergänzt fehlende Werte.
`applied_operations` merkt sich 180 Tage lang verarbeitete Änderungen.

`profile_image` enthält den Dateinamen `<zufall>.webp` in `public/uploads/logos/`; das Thumbnail heißt `<zufall>_30.webp`.

Migrationen: `includes/db.php` liest `schema_version` und führt `sql/migration_v<version+1>.sql` aus, solange solche
Dateien existieren. `GET_LOCK` verhindert gleichzeitige Ausführung. Scheitert eine Anweisung, bleibt die Version stehen und der
nächste Aufruf versucht es erneut; Anweisungen müssen deshalb wiederholbar sein (`IF NOT EXISTS`).

### 2.6 Kataloge

Ein Katalog ist eine feste Produktauswahl, z. B. `includes/catalogs/mcdonalds.json`; der Dateiname ist die Kennung in
`shopping_lists.catalog`. `includes/catalog.php` liefert alle Kataloge im Stand der Android-App mit. Die Web-App zeigt solche Listen wie
jede andere. Gründe: [Entscheidung 0006](../entscheidungen/0006-kataloge.md).

| Feld | Bedeutung |
|---|---|
| `name`, `photo`, `photo_source` | Produktname, Dateiname in `uploads/katalog/`, Herkunft des Fotos |
| `contents` | fester Inhalt, nur zur Anzeige |
| `suggestions` | weitere Produkte mit `name`, `photo`, `photo_source`, bei Bedarf `options`: keine Kachel, nur Vorschlag im Eingabefeld |
| `menu` | im Katalog: gemeinsame Menü-Optionen; beim Produkt `true`, wenn es das als Menü gibt. Der Server hängt sie an `options` an |
| `options[].label` | Option, so wie sie im Eintrag steht; ohne Klammern und Kommas |
| `options[].group` | aus einer Gruppe gilt höchstens eine Option |
| `options[].required` | aus dieser Gruppe gilt immer genau eine, anfangs die erste |
| `options[].needs` | erscheint nur, wenn die genannte Option gewählt ist |

Die Fotos kommen beim Bau aus `public/uploads/katalog/` fest in die App. Kennt sie eines noch nicht, lädt sie es von dort vom Server.

Ein Eintrag heißt „Produkt (Option, Option)“ in der Reihenfolge des Katalogs. Die App liest Foto und Optionen aus diesem Namen zurück.
Wird ein Produkt oder eine Option umbenannt, bleiben vorhandene Einträge als gewöhnliche Artikel ohne Foto stehen.

### 2.7 Installation und Konfiguration

- Ohne `public/config.php` leitet jede Seite auf `installer.php`. Der Installer prüft die DB-Verbindung, spielt
  `sql/schema.sql` ein (wenn `meta_info` fehlt), legt den ersten Admin an, prüft das Twig-Cache-Verzeichnis,
  erzeugt `config.php` aus `config-template.php` und loggt den Admin direkt ein.
- Konstanten in `config.php`: `DATABASE_HOST`, `DATABASE`, `DATABASE_USER`, `DATABASE_PASSWORD`, `COOKIE_LIFETIME`,
  `TWIG_CACHE_DIR` (relativ zu `public/`, leer = kein Cache), `LOGIN_COOKIE_NAME`, `SESSION_HASH_KEY`.

## 3. Synchronisation

Web-App und Android-App nutzen dieselbe Logik in `includes/operations.php`, nur die Verpackung unterscheidet sich.

### 3.1 Änderungen

| `action` | `data` |
|---|---|
| `add_item` | `list_uuid` oder `list_id`, `name`, `item_uuid`, `amount` |
| `update_item_amount` | `item_uuid` oder `item_id`, `delta` |
| `delete_item` | `item_uuid` oder `item_id` |
| `create_list` | `list_uuid`, `name`, `catalog` (optional, unbekannte werden ignoriert) |
| `delete_list` | `list_uuid`; nur von Admins, sonst `rejected` |

- **Genau einmal:** Jede Änderung trägt eine `op_id`. Kommt sie erneut, liefert der Server das ursprüngliche Ergebnis.
- **Einzeln:** Ungültige Änderungen werden abgelehnt und blockieren die übrigen nicht. In `api/v1/` ist jede eine eigene Transaktion;
  `api/sync.php` nimmt nach einem Serverfehler den ganzen Aufruf zurück, weil das alte Format Wiederholungen nicht erkennt.
- **Zusammenführen:** Steht der Artikel schon auf der Liste (Leerraum und Groß-/Kleinschreibung egal, Umlaute verschieden), bleibt der
  vorhandene Eintrag mit der größeren Menge; das Ergebnis ist `merged` mit dessen UUID. Spätere Mengenänderungen über die eigene UUID
  gelten für den vorhandenen Eintrag, ein Löschen dagegen nicht.
- **Schon gelöscht** ist kein Fehler, sondern `applied`. Neue Artikel für eine gelöschte Liste werden dagegen abgelehnt.
- Fehlen `op_id` und UUIDs (altes Format der Web-App), funktioniert alles bis auf den Schutz vor Wiederholung.

### 3.2 `api/v1/`

Zugang über den Header `X-Einkauf-Zugang: <login-hash>`, ohne Cookies und Sitzung. `Authorization` wird je nach Hosting von Apache verworfen.
Fehler: `401` nicht angemeldet, `403` kein Admin, `405`, `400` ungültige Daten, `422` mit Meldung für Benutzer.

```
POST sync.php     {known_state, known_catalogs, operations: [{op_id, action, data}]}   höchstens 500
                  → {results: [{op_id, status: applied|merged|rejected, item_uuid}], state, snapshot?}
                  snapshot = {me, lists, items, users, suggestions, catalogs, catalog_state}, fehlt, wenn known_state noch stimmt
                  catalogs fehlt, wenn known_catalogs = catalog_state
GET  profile.php  → {id, name, is_admin, image, created_at, login_url}
POST profile.php  multipart: profile_image, crop_data "x1,y1,x2,y2"
GET  users.php    → {users: [{id, name, is_admin, image, login_url}]}
POST users.php    {action: save|delete, id?, name?, is_admin?} → neue Liste
```

Der vollständige Stand statt einzelner Unterschiede ist Absicht, siehe [Entscheidung 0003](../entscheidungen/0003-synchronisation.md).

### 3.3 Push

`includes/push.php` weckt über Firebase alle anderen Apps, sobald sich etwas geändert hat. `queuePush()` steht in den fünf schreibenden
Funktionen von `includes/shopping.php` und gilt damit für alle Schreibwege. Gesendet wird einmal am Ende der Anfrage, unter PHP-FPM erst
nach der Antwort. Fehler landen im Protokoll und stören das Speichern nie.

- Die App schickt ihre Firebase-Kennung beim Abgleich im Header `X-Einkauf-Geraet` mit. Der Server merkt sie sich in `push_devices`.
- Meldet Firebase ein Gerät als abgemeldet, wird es gelöscht, ebenso nach 90 Tagen ohne Abgleich.
- Die Nachricht enthält nur `type: sync`, nie Artikel oder Namen. Die App gleicht danach wie gewohnt ab.
- Das Dienstkonto liegt in `einkauf-firebase/dienstkonto.json` neben dem Web-Verzeichnis. Fehlt es, ist Push aus und alles andere läuft weiter.

## 4. Android-App

Kotlin, Jetpack Compose mit Material 3, Room, WorkManager, OkHttp, Coil, Glance. Ordner `android/`, ab Android 12.

```
Compose-Oberfläche ──beobachtet──▶ ShoppingStore (Room)      ◀── Widget, Teilen
        └── Aktion ──▶ ShoppingStore: Daten ändern + Warteschlange, eine Transaktion
                              ▼
                       SyncEngine (App sichtbar) / SyncWorker (Hintergrund) ──▶ api/v1/sync.php
```

| Paket (`it.nissel.einkauf`) | Aufgabe |
|---|---|
| `data` | `ShoppingStore` ist die einzige Quelle der Oberfläche und kennt alle Offline-Regeln; `Database` die Tabellen |
| `sync` | `Api` (HTTP), `SyncEngine` (Ablauf), `SyncWorker` (Hintergrund), `Push` (Firebase), `LoginLink` |
| `update` | `Updater` (suchen, laden, prüfen, installieren), `UpdateWorker`, `InstallReceiver` |
| `ui` | Bildschirme. Sie warten nie auf das Netz, außer Profil und Benutzerverwaltung |
| `widget` | Widget und Auswahl der Liste |

`EinkaufApp` erzeugt alle Objekte; ein Framework für Abhängigkeiten gibt es bewusst nicht.

### 4.1 Offline und Abgleich

1. Jede Aktion ändert sofort die lokale Datenbank und legt in derselben Transaktion einen Auftrag in `outbox` an.
2. Der Serverstand ersetzt die lokalen Tabellen, danach werden noch offene Aufträge erneut angewandt. Deshalb springt nichts zurück.
3. Nach eigenen Änderungen fordert die App immer den vollen Stand an (`known_state` leer), weil er die vorläufige Anwendung ersetzt.
4. Abgeglichen wird bei App-Start, nach jeder Änderung, bei Rückkehr des Netzes und alle 5 Sekunden, bei Fehlern seltener.
   Beim Verlassen der App übernimmt WorkManager offene Aufträge, mit Widget zusätzlich alle 15 Minuten. Eine Push-Nachricht löst sofort einen Abgleich aus.
5. Löschen steht sofort in `outbox`, wird aber erst nach 3 Sekunden (`notBefore`) wirksam und gesendet.

`401` gilt nur mit der JSON-Meldung unseres Servers als Abmeldung, damit WLAN-Anmeldeseiten niemanden abmelden. Offene Aufträge bleiben
bis zur Neuanmeldung derselben Person erhalten.

### 4.2 Selbst-Update

`app/version.json` nennt `versionCode`, Datei und SHA-256. Die App sucht beim Öffnen und etwa täglich, lädt über WLAN und installiert mit
`PackageInstaller` ohne Rückfrage, wenn sie seit einer Minute nicht sichtbar ist. Jede Fassung wird nur einmal von allein versucht, danach hilft der Knopf im Profil. Verlangt Android trotzdem eine Bestätigung, erscheint sie
direkt oder als Benachrichtigung. Android nimmt nur Dateien mit derselben Signatur an.

### 4.3 Sicherheit

- Der Zugang liegt im privaten App-Speicher und ist von Cloud-Sicherung und Gerätewechsel ausgeschlossen.
- Login-Links gelten nur für den fest eingebauten Server. Ein Link für eine andere Person fragt vor dem Wechsel nach.
- Server-Adresse, Signaturschlüssel und Firebase-Angaben kommen beim Bauen aus `.deploy.conf` und `~/.config/einkauf/`.
