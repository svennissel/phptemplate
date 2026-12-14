# Einkauf

Gemeinsam genutzte Einkaufzettel als mobile Web-App (PHP 8.5, Twig, MySQL).
Anmeldung über persönliche Login-Links, Änderungen werden offline vorgemerkt und synchronisiert.

## Installation

1. `cd public && composer install`
2. Webserver-Document-Root auf `public/` zeigen lassen.
3. Leere MySQL-Datenbank anlegen und die Seite aufrufen – der Installer erzeugt `public/config.php`,
   das Schema und den ersten Admin.

## Entwicklung

- Leitfaden mit Befehlen, Regeln und Fallstricken: [CLAUDE.md](CLAUDE.md)
- Fachlichkeit, Architektur und Datenmodell: [docs/ARCHITEKTUR.md](docs/ARCHITEKTUR.md)

Tests: `./run_unittest.sh` und `./run_playwright.sh --project=chromium`.
