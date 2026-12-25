# Styleguide

Was ein Werkzeug prüfen kann, prüft `./dev lint` (PHP-Syntax, PHPStan Stufe 6, Twig, ShellCheck, JavaScript, TypeScript). Hier steht der Rest.

## Allgemein

- Oberfläche, Kommentare, Doku und Testnamen sind deutsch. Bestehende Bezeichner im Code bleiben, wie sie sind.
- Kommentare erklären das **Warum**. Was der Code tut, soll er selbst zeigen.
- Kleine, zusammenhängende Änderungen. Keine Umbauten nebenbei.

## PHP

- Eine Seite ist ein Skript: Anmeldung prüfen, POST verarbeiten und weiterleiten, Daten laden, Template rendern.
- Kein HTML in PHP, keine Fachlogik in Seiten. Gemeinsames gehört als Funktion nach `public/includes/`, mit Typangaben.
- Datenbank nur über PDO mit Prepared Statements. Spalten ausdrücklich nennen, kein `SELECT *`.
- JSON-Endpunkte antworten mit passendem Status und `{"error": "…"}` ohne interne Einzelheiten.

## Twig, JavaScript, CSS

- Autoescaping nicht umgehen. Mehrfach genutzte Teile als eigenes Template einbinden.
- JavaScript liegt in `public/js/`, eine Datei pro Seite, ohne Build-Schritt. Kein `<script>` mit Inhalt im Template.
  Werte aus PHP kommen über `data-`Attribute.
- Text immer mit `textContent` einsetzen, nie Benutzereingaben mit `innerHTML`.
- Eigene Styles nur in `public/css/style.css`. Dateien immer mit `{{ asset('…') }}` einbinden, sonst greift der Browser-Cache.

## Kotlin

- Oberfläche in Compose ohne Logik: Bildschirme bekommen Zustand und Aktionen übergeben, damit sie sich ohne Server testen lassen.
- Lesen immer aus Room, schreiben nur über `ShoppingStore`. Keine Datenbank- oder Netzarbeit im UI-Thread.
- Änderungen laufen im `scope` der App, damit sie einen Bildschirmwechsel überstehen.
- `CancellationException` nie verschlucken. Meldungen für Benutzer kommen aus `userMessage()`.
- Vergleich von Artikelnamen nur mit `itemKey()`, gleichbedeutend mit PHP und JavaScript.
- Klassen, die eine Bibliothek über ihren Namen erzeugt (z. B. `ActionCallback` im Widget), brauchen eine Regel in `proguard-rules.pro`.
  Die Debug-App und die Tests zeigen das nicht: Neues in Widget und Diensten auch in der verkleinerten App ausprobieren, siehe `BETRIEB.md`.
- Android Lint läuft mit Warnungen als Fehlern.

## Gestaltung

| Element | Wert |
|---|---|
| Hauptfarbe | `#b197fc`, gedrückt `#42296a` |
| Text / gedämpft | `#222` / `#777` |
| Fläche / Hintergrund | `#fff` / `#d5d5d5` |
| Fehler | `#b00020` auf `#ffe6e6` |
| Rahmen | `#d8d8d8` |
| Ecken | Felder und Knöpfe 8 px, Karten 10 px, Dialoge 12 px |
| Breite | für Smartphones, höchstens 480 px |

Im Web stehen die Farben als Variablen am Anfang von `style.css`; dort ändern, nicht einzeln überschreiben.

In der App stehen die Farben in `ui/Theme.kt`, hell und dunkel, abgeleitet vom selben Lila.

**Symbole im Web:** Font Awesome als Teilmenge. Neues Symbol in `public/css/fontawesome.css` und in `UNICODES` in `scripts/icons.sh`
eintragen, dann `./dev icons`.

## Shell

- Jeder Befehl ist ein Skript in `scripts/` mit der Zeile `# Kurz: …` und einer Aufrufbeschreibung im Kopf.
- Gemeinsames liegt in `scripts/lib/`. Unwiderrufliches und alles, was den Server verändert, fragt vorher nach.
