# 0003 Synchronisation mit vollständigem Stand

**Stand:** angenommen, 24.12.2026

**Ausgangslage:** Die Android-App muss offline voll nutzbar sein. Der bisherige Sync kannte keine Wiederholungen, dadurch entstanden
doppelte Einträge, und eine ungültige Änderung blockierte alle folgenden.

**Entscheidung:** Geräte vergeben UUIDs für Listen, Einträge und Änderungen selbst. Der Server merkt sich verarbeitete Änderungen und
antwortet mit dem vollständigen Stand, falls sich etwas geändert hat. Das Gerät wendet darauf seine noch offenen Änderungen erneut an.

**Verworfen:** Übertragung nur der Unterschiede. Sie bräuchte Löschmarkierungen und Änderungszähler; bei wenigen Listen mit wenigen
Einträgen lohnt das nicht.

**Folgen:** Das Datenbankschema wird nur ergänzt, das alte Format von `api/sync.php` bleibt gültig. Der Vergleichsschlüssel für
Artikelnamen existiert dreimal (PHP, JavaScript, Kotlin) und muss gleich bleiben.
