# Stand der Arbeit

Aktualisiert: 01.01.2027

## Erledigt

- Projekt neu strukturiert: `./dev`, Docker-Testumgebung, Dokumentation, Prüfung auf GitHub, Veröffentlichung mit Vorschau
- Synchronisation neu: `api/v1/`, jede Änderung wirkt genau einmal, die Web-App nutzt dieselben Regeln
- Android-App: Einkaufzettel offline, Profil, Benutzerverwaltung, Widget, Teilen, Sprache, Dunkelmodus, Selbst-Update
- Push über Firebase in Server und App, eingerichtet lokal und auf dem Server
- `./dev android-start` startet Emulator und App
- Lokale Entwicklung über HTTPS auf Port 8473 mit `mkcert`, auch für die Debug-App
- Review der gesamten Änderung, Funde behoben
- Einkaufzettel mit fester Produktauswahl, zuerst McDonalds (FA-1201 bis FA-1205). Weitere Produkte folgen
- Admins löschen Einkaufzettel in der Android-App durch langes Drücken (FA-204)
- Android-App: Einträge durch langes Drücken kopieren oder auf einen anderen Einkaufzettel verschieben (FA-309)

Die Web-App ist seit 25.12.2026 auf dem Server, seit 30.12.2026 mit Schema 7. Die Android-App ist seit 25.12.2026 veröffentlicht,
aktuell als 1.2.0, und läuft auf dem ersten Handy (Fairphone 4, Android 15). Alles liegt auf GitHub im Branch `einkauf`.

## In Arbeit

- [Android-App einführen](ANDROID_PLAN.md): Selbst-Update und Alltagstest auf dem ersten Handy, dann die übrigen Handys

## Bekannt

- Compose und Coil sind eine Fassung zurück: Neuere brauchen das Android-SDK 37.1, installiert ist 37.0.
