# Android-App einführen

Die App ist gebaut. Aufbau und Regeln stehen in [Architektur, Abschnitt 4](../projekt/ARCHITEKTUR.md), die Gründe in
[Entscheidung 0004](../entscheidungen/0004-android-app.md), die Befehle in [Betrieb](../projekt/BETRIEB.md). Hier steht nur, was noch fehlt.

## Reihenfolge

Erledigt am 25.12.2026: Web-App veröffentlicht, Signaturschlüssel angelegt, Push eingerichtet, App auf Svens Handy installiert,
erste Fassung 1.0.1 veröffentlicht.

1. Branch durchsehen und auf GitHub hochladen.
2. Prüfen, dass sich eine Datenbank-Sicherung wiederherstellen lässt und `~/.config/einkauf/` an zwei getrennten Orten gesichert ist.
3. Google-Konto mit eingeschränkter Verteilung anlegen, Paketname und Schlüssel registrieren, Handys freigeben.
4. Selbst-Update auf Svens Handy mit der zweiten Fassung prüfen, dazu der Alltagstest.
5. Das Galaxy S10e, dann alle.

## Entschieden am 24.12.2026

- Verteilung über den eigenen Server; ein Scan-Dialog von Play Protect wird in Kauf genommen.
- Neue Fassungen zuerst per USB auf Svens Handy, kein eigener Testkanal.
- Push über Firebase, damit das Widget auch bei geschlossener App aktuell ist ([0005](../entscheidungen/0005-push.md)).
- Web-App und Android-App laufen parallel. Über ein Ende der Web-App wird nach dem Familientest entschieden.

## Nur auf echten Geräten prüfbar

- Galaxy S10e mit Android 12: Kaltstart unter 1 s, Reaktion unter 100 ms (NFA-07), Widget, Teilen, Sprache
- Update von einer Fassung auf die nächste bis zum Ende, mit ausstehenden Änderungen
- Login-Link öffnet die App direkt (`assetlinks.json` ist veröffentlicht)
- Zwei Handys gleichzeitig, eines davon im Funkloch

## Noch zu entscheiden

- Ausweichweg, falls Google den eigenen Update-Weg unpraktisch macht: interner Test bei Google Play, bis 100 Personen mit Google-Konten.

Später möglich: Listen umbenennen, löschen und sortieren; Login-Link einer Person erneuern.
