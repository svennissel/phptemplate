# Stand der Arbeit

Aktualisiert: 24.12.2026

## Erledigt

- Projekt neu strukturiert: `./dev`, Docker-Testumgebung, Dokumentation, Prüfung auf GitHub, Veröffentlichung mit Vorschau
- Synchronisation neu: Schema 6, `api/v1/`, jede Änderung wirkt genau einmal, die Web-App nutzt dieselben Regeln
- Android-App: Einkaufzettel offline, Profil, Benutzerverwaltung, Widget, Teilen, Sprache, Dunkelmodus, Selbst-Update
- Push über Firebase in Server und App, wartet auf das Firebase-Projekt; gegen das echte Firebase noch nicht getestet
- `./dev android-start` startet Emulator und App
- Lokale Entwicklung über HTTPS auf Port 8473 mit `mkcert`, auch für die Debug-App
- Review der gesamten Änderung, Funde behoben

Nichts davon ist auf GitHub oder auf dem Server.

## In Arbeit

- [Android-App einführen](ANDROID_PLAN.md): Server aktualisieren, Schlüssel anlegen, auf echten Geräten testen

## Bekannt

- Compose und Coil sind eine Fassung zurück: Neuere brauchen das Android-SDK 37.1, installiert ist 37.0.
