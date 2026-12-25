# Stand der Arbeit

Aktualisiert: 25.12.2026

## Erledigt

- Projekt neu strukturiert: `./dev`, Docker-Testumgebung, Dokumentation, Prüfung auf GitHub, Veröffentlichung mit Vorschau
- Synchronisation neu: Schema 6, `api/v1/`, jede Änderung wirkt genau einmal, die Web-App nutzt dieselben Regeln
- Android-App: Einkaufzettel offline, Profil, Benutzerverwaltung, Widget, Teilen, Sprache, Dunkelmodus, Selbst-Update
- Push über Firebase in Server und App, eingerichtet lokal und auf dem Server
- `./dev android-start` startet Emulator und App
- Lokale Entwicklung über HTTPS auf Port 8473 mit `mkcert`, auch für die Debug-App
- Review der gesamten Änderung, Funde behoben

Die Web-App ist seit 25.12.2026 mit Schema 6 auf dem Server. Die Android-App ist seit demselben Tag veröffentlicht, zuerst
als 1.0.1, und läuft auf dem ersten Handy (Fairphone 4, Android 15). Auf GitHub ist noch nichts davon.

## In Arbeit

- Nach 1.0.2, noch nicht veröffentlicht: Neuer Eintrag bleibt nach dem Hinzufügen im Blick (FA-308)
- [Android-App einführen](ANDROID_PLAN.md): Selbst-Update und Alltagstest auf dem ersten Handy, dann die übrigen Handys

## Bekannt

- Compose und Coil sind eine Fassung zurück: Neuere brauchen das Android-SDK 37.1, installiert ist 37.0.
