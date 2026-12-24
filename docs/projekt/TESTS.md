# Tests

`./dev check` führt alles aus, lokal und auf GitHub identisch. Vor jedem Commit muss es bestehen.

## Testarten

| Art | Ort | Zweck |
|---|---|---|
| Unit | `tests/unit/` | reine Funktionen ohne Datenbank |
| Integration | `tests/integration/` | Seiten und Schnittstellen über echtes HTTP und echte MariaDB |
| Browser | `tests/e2e/` | Abläufe aus Sicht der Benutzer. Alle auf dem Handy-Profil, Tests mit `@kern` zusätzlich auf iPhone (WebKit) und Firefox |
| Android | `android/app/src/test/` | Offline-Regeln, Übertragung, Update und Bildschirme mit Robolectric; `ServerContractTest` lässt zwei „Geräte“ gegen den echten PHP-Code laufen |

## Umgebung

Die Tests laufen in eigenen Containern mit eigener Datenbank im Arbeitsspeicher und einer Kopie des Codes. Die Adresse
`http://einkauf.test/` existiert nur im Docker-Netz. `http://installer.test/` ist eine zweite Kopie ohne `config.php`.

## Abdeckung

`./dev coverage` misst PHP-Zeilen aus PHPUnit **und** allen HTTP-Aufrufen der Browser-Tests sowie das JavaScript in Chromium.
Die Mindestwerte stehen in `tests/abdeckung.json`; darunter schlägt die Prüfung fehl. Berichte liegen in `build/abdeckung/`.

Für die Android-App wird keine Abdeckung gemessen.

Eine hohe Zahl allein genügt nicht. Entscheidend ist, dass jede Anforderung einen Test hat, der bei falschem Verhalten scheitert.

## Regeln

- Neues oder geändertes Verhalten bekommt zuerst eine Anforderung, dann einen Test mit ihrer Nummer.
- Zu jedem behobenen Fehler gehört ein Test, der ihn vorher gezeigt hätte.
- Tests legen eigene Listen und Benutzer an, denn PHP- und Browser-Tests laufen gleichzeitig auf derselben Datenbank.
- Auf Zustände warten statt feste Zeiten zu schlafen. Vor dem Neuladen `syncAbwarten()` aufrufen.
- Bekannte Fehler stehen als `test.fail('BF-…')`. Meldet so ein Test Erfolg, ist der Fehler behoben und die Markierung muss weg.
- Schema geändert? `InstallationTest` vergleicht Migration und `schema.sql` automatisch.

## Dokumentation

`./dev docs` prüft: tote Links, nicht verlinkte Dokumente, fehlende oder erfundene Befehle, Anforderungen ohne Test und Tests
ohne Anforderung, die Schema-Version, nicht beschriebene Seiten und die Länge von `AGENTS.md`. Ob ein Text inhaltlich stimmt,
kann es nicht prüfen; das bleibt Teil jeder Änderung.
