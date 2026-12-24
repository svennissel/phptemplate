# 0004 Native Android-App mit eigenem Update-Weg

**Stand:** angenommen, 24.12.2026

**Ausgangslage:** Die Web-App braucht zum Laden der Seite Netz und reagiert im Laden träge. Die Familie nutzt nur Android.

**Entscheidung:** Native App mit Kotlin und Compose im selben Repository. Verteilung und Updates über den eigenen Server, ab Android 12,
weil ab dort stille Selbst-Updates möglich sind und das älteste Handy (Galaxy S10e) diese Version hat. Die Web-App läuft weiter.

**Verworfen:** Verpackte Web-App (weiterhin Browser-Oberfläche), Flutter und React Native (lohnen erst mit iOS), Play Store (Konto mit
Ausweisprüfung, Google-Konto für jede Person). Push-Nachrichten zunächst auch, inzwischen ergänzt durch [0005](0005-push.md).

**Folgen:** Das Ziel-SDK muss etwa jährlich steigen, sonst fragt Android bei Updates nach. Der Signaturschlüssel ist unersetzlich.
Google verlangt künftig eine Entwickler-Registrierung, siehe [Betrieb](../projekt/BETRIEB.md).
