# Dokumentation

| Bereich | Inhalt | Regel |
|---|---|---|
| `projekt/` | Dauerhafte Beschreibung des **heutigen** Zustands | wird mit jeder Änderung am Verhalten angepasst |
| `entscheidungen/` | Warum etwas so gebaut ist | wird nicht umgeschrieben, sondern durch eine neue Entscheidung abgelöst |
| `arbeit/` | Pläne, Zwischenstände, bekannte Fehler | wird gelöscht, sobald das Ergebnis in `projekt/` steht |

Jede Information steht nur an einer Stelle, alle anderen verlinken dorthin. `./dev docs` prüft die Doku gegen das Projekt.

## Projekt

- [Anforderungen](projekt/ANFORDERUNGEN.md): was die App können muss, mit Nummern
- [Benutzererlebnis](projekt/BENUTZERERLEBNIS.md): wie sie sich anfühlen und verhalten soll
- [Architektur](projekt/ARCHITEKTUR.md): Aufbau, Datenmodell, Schnittstellen
- [Styleguide](projekt/STYLEGUIDE.md): Regeln für Code und Gestaltung
- [Tests](projekt/TESTS.md): Testarten, Abdeckung, Prüfungen
- [Betrieb](projekt/BETRIEB.md): alle Befehle, Einrichtung, Veröffentlichung

## Entscheidungen

- [0001 Dokumentation und Befehle](entscheidungen/0001-dokumentation-und-befehle.md)
- [0002 Getrennte Testumgebung in Docker](entscheidungen/0002-testumgebung-in-docker.md)
- [0003 Synchronisation mit vollständigem Stand](entscheidungen/0003-synchronisation.md)
- [0004 Native Android-App mit eigenem Update-Weg](entscheidungen/0004-android-app.md)
- [0005 Push über Firebase, gesendet mit reinem PHP](entscheidungen/0005-push.md)
- [0006 Feste Produktauswahl als Katalog](entscheidungen/0006-kataloge.md)

## Aktuelle Arbeit

- [Stand](arbeit/STAND.md): woran gerade gearbeitet wird und was als Nächstes kommt
- [Bekannte Fehler](arbeit/BEKANNTE_FEHLER.md)
- [Android-App einführen](arbeit/ANDROID_PLAN.md)
