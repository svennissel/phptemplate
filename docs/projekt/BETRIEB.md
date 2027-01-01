# Betrieb

Für die Web-App sind Docker und `mkcert` nötig (für Tests genügt Docker), für die Android-App zusätzlich Java 21 und das Android-SDK (kommt mit Android Studio). Alle Befehle laufen über `./dev`, jeder zeigt mit `--help` seine Optionen.

## Befehle

| Befehl | Zweck |
|---|---|
| `./dev setup` | Umgebung einrichten: Docker-Image, PHP- und Node-Pakete |
| `./dev start` | App lokal starten, zeigt Login-Links der Testnutzer |
| `./dev stop` | Alle Container anhalten, Daten bleiben |
| `./dev logs web -f` | Protokolle ansehen |
| `./dev db-reset` | Lokale Entwicklungsdatenbank neu anlegen |
| `./dev test` | Alle Tests, oder nur `php` bzw. `e2e` |
| `./dev coverage` | Alle Tests mit Messung der Abdeckung und Mindestwerten |
| `./dev lint` | Statische Prüfung |
| `./dev docs` | Dokumentation gegen das Projekt prüfen |
| `./dev check` | lint, docs, coverage und android-test; muss vor jedem Commit bestehen |
| `./dev icons` | Font-Awesome-Teilmenge neu erzeugen |
| `./dev deploy` | Web-App veröffentlichen |
| `./dev android-test` | Android-App prüfen (Tests, Lint, Vertrag mit dem Server) |
| `./dev android-start` | Emulator starten, App bauen, installieren und öffnen |
| `./dev android-key` | Signaturschlüssel einmalig anlegen |
| `./dev android-build` | Signierte App bauen, mit `--install` auf ein Handy am USB-Kabel spielen |
| `./dev android-release` | Neue Fassung der App veröffentlichen |
| `./dev push-key` | Dienstkonto für Push hinterlegen, lokal oder mit `--server` auf dem Server |
| `./dev katalog-fotos` | Produktfotos der Kataloge für die App laden, mit `--server` auch auf den Server übertragen |
| `./dev android-profile` | Startprofil neu aufzeichnen, nach größeren Änderungen an der Oberfläche; nur mit Emulator |

## Lokale Entwicklung

`./dev start` legt beim ersten Mal `public/config.php` und die Datenbank an. Änderungen in `public/` wirken sofort.
Adresse: `https://localhost:8473`, anderer Port: `EINKAUF_PORT=9473 ./dev start`. Versionen: PHP 8.5 und MariaDB 11.8, wie auf dem Server.

**HTTPS:** `./dev start` erzeugt mit `mkcert` ein Zertifikat für `localhost` in `.lokal/` und erneuert es von selbst. Einmalig je Rechner
`mkcert -install` ausführen, damit Browser ihm vertrauen. Die Debug-App vertraut der eigenen Stelle über `android/app/src/lokal/`; in die
veröffentlichte App kommt sie nie. `.lokal/` ist nicht versioniert. Cookies gelten für alle Ports von `localhost` gemeinsam.

## Veröffentlichen

```bash
./dev deploy --vorschau
./dev deploy
```

Beim ersten Aufruf werden Server, Benutzer, Zielverzeichnis und Adresse abgefragt und in `.deploy.conf` gespeichert. Die Datei ist nicht
versioniert. Die Anmeldung erfolgt per SSH-Schlüssel.

Ablauf: `./dev check` → Paket ohne Entwicklungspakete bauen → Vorschau → Rückfrage → Datenbank sichern → übertragen → Twig-Cache leeren →
App aufrufen (spielt Migrationen ein) und Antwort prüfen.

- `public/` muss vollständig committet sein.
- Nie angetastet werden auf dem Server: `config.php`, `uploads/`, `app/` (Android-App), `.well-known/`, `.htaccess`, `.user.ini`, `.php-ini`, `.php-version`.
- Alles andere im Zielverzeichnis, das nicht zum Projekt gehört, wird gelöscht. Die Vorschau zeigt es als `*deleting`.

### Zurück zur vorigen Fassung

1. Vorigen Stand auschecken und `./dev deploy` ausführen. Die Datenbank wird nur ergänzt, älterer Code läuft daher weiter.
2. Nur bei beschädigten Daten die Sicherung einspielen, auf dem Server: `gunzip -c ~/backups/einkauf/<datei>.sql.gz | mariadb -u <benutzer> -p <datenbank>`

Die letzten 10 Sicherungen bleiben erhalten.

## Produkte eines Katalogs ändern

1. `public/includes/catalogs/<katalog>.json` ergänzen, Aufbau in [Architektur, Abschnitt 2.6](ARCHITEKTUR.md).
   Ein neues Foto bekommt einen neuen Dateinamen, sonst zeigen die Handys weiter das alte.
2. `./dev katalog-fotos` lädt fehlende Fotos, `./dev test php --filter Katalog` prüft den Aufbau.
3. `./dev deploy`, danach `./dev katalog-fotos --server`. Die Apps übernehmen es beim nächsten Abgleich, ohne Update.
4. Die nächste Fassung der App enthält die neuen Fotos fest; `./dev android-release` lädt fehlende vor dem Bau.

Die Fotos gehören den Herstellern und kommen nicht ins Repository. Fehlt eines auf dem Server, zeigt die App den Anfangsbuchstaben.

## Neuer Server

1. Webserver-Verzeichnis und leere MariaDB-Datenbank anlegen, PHP 8.5 mit `pdo_mysql`, `intl` und `gd` (WebP) aktivieren.
2. `./dev deploy` ausführen und die Seite öffnen. Der Installer fragt die Datenbank ab und legt den ersten Admin an.

**Achtung:** Bis der Installer abgeschlossen ist, kann ihn jeder aufrufen, der die Adresse kennt. Direkt nach dem Übertragen ausführen.

## Android-App

### Einmalig

1. `./dev android-key` legt den Signaturschlüssel in `~/.config/einkauf/` an. **Den Ordner an zwei getrennten Orten sichern.**
   Geht er verloren, müssen alle die App deinstallieren und neu installieren.
2. Paketname `it.nissel.einkauf` und Schlüssel bei Google im
   [Konto mit eingeschränkter Verteilung](https://developer.android.com/developer-verification/guides/limited-distribution)
   registrieren und die Handys der Familie dort freigeben. Sonst kann Google die Installation künftig blockieren.
3. Zuerst den Server aktualisieren (`./dev deploy`), dann die App veröffentlichen.

### Neue Fassung

```bash
./dev android-release --vorschau
./dev android-release 1.1 "Was sich geändert hat"
```

Auf dem Server entstehen `app/einkauf-<code>.apk`, `app/version.json` und `.well-known/assetlinks.json`. Erst auf dem eigenen Handy
ausprobieren: `./dev android-build --install`.
`./dev android-release` veröffentlicht ohne Rückfrage; was übertragen würde, zeigt `--vorschau`. Danach `android/version.properties`
committen.

### Neues Handy

1. Persönlichen Login-Link im Browser des Handys öffnen, dort **Profil → App laden** und installieren.
2. Zurück im Browser **In der App anmelden** antippen.
3. In der App unter Profil einmal **Jetzt installieren** wählen, sobald es ein Update gibt, und die Erlaubnis erteilen. Danach
   aktualisiert sich die App selbst: Sie lädt über WLAN und installiert, wenn sie nicht benutzt wird.

### Push einrichten

Ohne diese Schritte läuft alles, nur aktualisiert sich das Widget bei geschlossener App höchstens alle 15 Minuten. Kosten entstehen nicht.

1. In der [Firebase-Konsole](https://console.firebase.google.com/) ein Projekt anlegen, Google Analytics dabei abwählen.
2. Im Projekt zwei Android-Apps hinzufügen: `it.nissel.einkauf` und `it.nissel.einkauf.debug`. Die weiteren Schritte des Assistenten
   (Plug-in, SDK) überspringen.
3. Unter „Projekteinstellungen → Allgemein“ `google-services.json` laden und als `~/.config/einkauf/google-services.json` ablegen. Sie
   muss beide Apps enthalten, also erst nach Schritt 2 laden.
4. Unter „Projekteinstellungen → Dienstkonten“ einen neuen privaten Schlüssel erzeugen. **Diese Datei ist geheim.**
5. Lokal ausprobieren: `./dev push-key <datei>`, dann `./dev android-start`. Ändert man im Browser etwas, folgt das Widget nach Sekunden.
6. Auf dem Server, nach `./dev deploy`: `./dev push-key <datei> --server`. Danach die geladene Schlüsseldatei löschen.
7. Eine neue Fassung der App veröffentlichen. Erst sie kennt das Firebase-Projekt.

Kommt nichts an, steht der Grund im PHP-Protokoll (lokal `./dev logs web`), Zeilen mit `Push:`. Steht dort nichts, liegt es am Gerät: Ein Emulator, der
aus dem Ruhezustand fortgesetzt wurde, hat eine tote Verbindung zu Google. `./dev android-start` verbindet ihn neu.

### Rückfragen von Google Play Protect

Play Protect kennt eine selbst verteilte App nicht. Bei der Installation und bei jeder neuen Fassung kann ein Dialog „App-Scan empfohlen“
erscheinen, auch wenn Android das Update sonst still installiert. Wer **App scannen** wählt, schickt die App-Datei an Google; sie enthält
die Server-Adresse, aber keine Zugänge oder Einkaufslisten. Nach **Nicht installieren** versucht die App diese Fassung nicht mehr von
allein, der Knopf im Profil funktioniert weiter. Play Protect nicht abschalten, es schützt auch vor anderen Apps.

### Entwickeln mit Emulator oder Handy am USB-Kabel

`./dev android-start` startet Server und Emulator, baut die Debug-App und öffnet sie, beim ersten Mal angemeldet als „Test User“. Nach
Änderungen am Code erneut aufrufen. Ein Gerät legt man einmalig in Android Studio unter „Device Manager“ an.

Die veröffentlichte App wird verkleinert, dabei kann etwas wegfallen, das in der Debug-App funktioniert. Verkleinerte App für den lokalen
Server bauen: `android/gradlew -p android :app:assembleRelease -Peinkauf.server=https://localhost:8473`. Nur im Emulator installieren.

Für ein Handy am USB-Kabel von Hand:

`./dev start`, dann `adb reverse tcp:8473 tcp:8473`. Die Debug-Fassung spricht mit `https://localhost:8473` und erreicht so den lokalen
Server. In Android Studio den Ordner `android/` öffnen. Anmelden: Login-Link aus `./dev start` in der App einfügen.
