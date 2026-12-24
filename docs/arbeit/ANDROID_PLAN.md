# Android-App einführen

Die App ist gebaut. Aufbau und Regeln stehen in [Architektur, Abschnitt 4](../projekt/ARCHITEKTUR.md), die Gründe in
[Entscheidung 0004](../entscheidungen/0004-android-app.md), die Befehle in [Betrieb](../projekt/BETRIEB.md). Hier steht nur, was noch fehlt.

## Reihenfolge

1. Branch durchsehen und auf GitHub hochladen.
2. Prüfen, dass sich eine Datenbank-Sicherung wiederherstellen lässt. Das Update hebt das Schema auf Version 6.
3. `./dev deploy --vorschau`, dann `./dev deploy`. Die Web-App läuft unverändert weiter.
4. `./dev android-key` (macht Sven selbst), den Ordner `~/.config/einkauf/` an zwei getrennten Orten sichern.
5. Firebase-Projekt anlegen und Push einrichten, siehe [Betrieb](../projekt/BETRIEB.md), Abschnitt „Push einrichten“ (macht Sven selbst).
6. Google-Konto mit eingeschränkter Verteilung anlegen, Paketname und Schlüssel registrieren, Handys freigeben.
7. `./dev android-build --install` auf Svens Handy, danach `./dev android-release 1.0 "Erste Fassung"`.
8. Alltagstest auf Svens Handy, dann das Galaxy S10e, dann alle.

## Entschieden am 24.12.2026

- Verteilung über den eigenen Server; ein Scan-Dialog von Play Protect wird in Kauf genommen.
- Neue Fassungen zuerst per USB auf Svens Handy, kein eigener Testkanal.
- Push über Firebase, damit das Widget auch bei geschlossener App aktuell ist ([0005](../entscheidungen/0005-push.md)).
- Web-App und Android-App laufen parallel. Über ein Ende der Web-App wird nach dem Familientest entschieden.

## Nur auf echten Geräten prüfbar

- Galaxy S10e mit Android 12: Kaltstart unter 1 s, Reaktion unter 100 ms (NFA-07), Widget, Teilen, Sprache
- Update von einer Fassung auf die nächste bis zum Ende, mit ausstehenden Änderungen
- Login-Link öffnet die App direkt (braucht die veröffentlichte `assetlinks.json`)
- Zwei Handys gleichzeitig, eines davon im Funkloch

## Noch zu entscheiden

- Ausweichweg, falls Google den eigenen Update-Weg unpraktisch macht: interner Test bei Google Play, bis 100 Personen mit Google-Konten.

Später möglich: Listen umbenennen, löschen und sortieren; Login-Link einer Person erneuern.
