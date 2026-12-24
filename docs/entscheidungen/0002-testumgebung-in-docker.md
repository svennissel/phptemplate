# 0002 Getrennte Testumgebung in Docker

**Stand:** angenommen, 24.12.2026

**Ausgangslage:** Tests brauchten einen von Hand eingerichteten Webserver unter `einkauf.de`. Ohne lokalen Eintrag zeigt dieser Name auf
eine fremde, öffentliche Website. Die Abdeckung war nicht messbar.

**Entscheidung:** Entwicklung und Tests laufen in Docker mit denselben Versionen wie der Server (PHP 8.5, MariaDB 11.8). Tests nutzen eine
eigene Datenbank und eine Kopie des Codes. PHP-Abdeckung wird pro Prozess mit pcov geschrieben und zusammengeführt, damit auch echte
HTTP-Aufrufe zählen.

**Folgen:** Außer Docker ist nichts zu installieren. Die Datei `.test_database` als Umleitung der Datenbank entfällt.
