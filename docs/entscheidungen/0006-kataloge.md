# 0006 Feste Produktauswahl als Katalog

**Stand:** angenommen, 30.12.2026

**Ausgangslage:** Für McDonald’s soll man Produkte mit Foto und Optionen antippen statt tippen. Es werden mehr Produkte und Optionen dazukommen.

**Entscheidung:** Produkte und Optionen stehen in einer Datei auf dem Server, eine Liste verweist nur auf deren Kennung. Ein gewähltes
Produkt ist ein gewöhnlicher Eintrag, dessen Name die Optionen enthält: „Big Mac (ohne Käse)“.

**Gründe:**

- Web-App, Widget und ältere Apps zeigen und ändern solche Einträge ohne Anpassung. Zusammenführen und Offline-Regeln bleiben gleich.
- Neue Produkte brauchen nur eine Veröffentlichung der Web-App, kein Update auf jedem Handy.

**Verworfen:** Optionen in eigenen Spalten (ältere Apps würden sie verschweigen), Produkte fest in der App (jede Änderung wäre ein Update),
Fotos direkt vom Hersteller laden (Adressen ändern sich, und jedes Handy meldete sich dort).

**Folgen:** Umbenannte Produkte erkennt die App in alten Einträgen nicht wieder. Optionen ändern heißt, einen neuen Eintrag anzulegen und den
alten zu löschen; er rückt dabei ans Ende. Die Fotos sind geschützt und liegen deshalb nicht im Repository. Damit sie
ohne Netz da sind, enthält die gebaute App sie (rund 2 MB); neuere lädt sie vom Server.
