# Einkauf: Vorgaben für KI-Agenten

Gemeinsame Einkaufzettel für eine Familie, Oberfläche deutsch, Anmeldung nur über persönliche Links. Web-App mit PHP 8.5, Twig und
MariaDB ohne Framework in `public/`, Android-App mit Kotlin und Compose in `android/`.

## Zuerst lesen

1. [docs/arbeit/STAND.md](docs/arbeit/STAND.md): woran gerade gearbeitet wird
2. [docs/README.md](docs/README.md): Wegweiser. Nur das lesen, was die Aufgabe betrifft.

## Befehle

Alles läuft über `./dev`; ohne Angabe zeigt es alle Befehle. Nötig ist Docker, für die App zusätzlich das Android-SDK.

```bash
./dev setup                 # einmalig einrichten
./dev start                 # App unter https://localhost:8473, zeigt Login-Links
./dev test php --filter X   # schnell, während der Arbeit
./dev test e2e tests/e2e/offline.spec.ts
./dev android-start         # Emulator mit der App starten
./dev android-test          # nur die Android-App
./dev check                 # alles; muss vor dem Abschluss bestehen
```

Tests nie direkt mit `phpunit` oder `npx playwright` starten.

## Arbeitsweise

1. Verhalten klären: Gibt es eine Anforderung in `docs/projekt/ANFORDERUNGEN.md`? Sonst zuerst ergänzen.
2. Test mit der Nummer der Anforderung schreiben, dann umsetzen.
3. Doku im selben Schritt anpassen (Tabelle unten).
4. `./dev check` ausführen. Fehlschläge beheben, nicht umgehen: keine Mindestwerte senken, keine Tests abschalten.
5. `docs/arbeit/STAND.md` aktualisieren. Fertige Arbeitspapiere löschen, nachdem ihr Ergebnis in `docs/projekt/` steht.

| Geändert | Mit anpassen |
|---|---|
| Verhalten für Benutzer | `ANFORDERUNGEN.md`, bei Bedienung auch `BENUTZERERLEBNIS.md` |
| Seite, Schnittstelle, Datenfluss, Tabelle | `ARCHITEKTUR.md` |
| Skript oder Ablauf der Veröffentlichung | `BETRIEB.md` |
| Farbe, Regel, Muster im Code | `STYLEGUIDE.md` |
| Grundsätzliche Weichenstellung | neue Datei in `docs/entscheidungen/` |
| Fehler gefunden, nicht behoben | `docs/arbeit/BEKANNTE_FEHLER.md` |

## Feste Regeln

- **Schreibaktionen haben mehrere Wege:** Formulare in `start.php`, `api/sync.php` für die Web-App, `api/v1/sync.php` für die Android-App.
  Gemeinsame Logik gehört nach `public/includes/`. Die App wendet dieselben Regeln lokal an (`ShoppingStore.apply`): immer beide ändern.
- **Schema ändern:** neue `public/sql/migration_v<N>.sql` **und** `schema.sql` anpassen. Nur ergänzen, nichts entfernen oder umbenennen:
  Alte Fassungen müssen weiterlaufen.
- **Schnittstellen bleiben verträglich:** Offene Browser-Tabs und ältere Apps senden noch das alte Format.
- Jede Seite übergibt `lists` und `currentUser` an das Template, sonst fehlt die Navigation.
- Eingaben nie als HTML ausgeben, SQL nur mit Prepared Statements.

## Nicht ohne ausdrücklichen Auftrag

- Veröffentlichen (`./dev deploy`, `./dev android-release`) oder irgendetwas auf dem Server verändern
- Committen, pushen, Abhängigkeiten auf neue Hauptversionen heben
- Die Mindestwerte in `tests/abdeckung.json` senken

## Nie ins Repository (es ist öffentlich)

Zugangsdaten, Login-Hashes echter Personen, Signaturschlüssel, Benutzername, Adresse oder Pfad des Servers. Solche Werte liegen in
nicht versionierten Dateien wie `.deploy.conf`, `public/config.php` und `~/.config/einkauf/`.
