# Bekannte Fehler

Behobene Einträge werden gelöscht, Nummern nicht neu vergeben. Lässt sich ein Fehler testen, belegt ihn ein `test.fail('BF-…')`.

| Nr. | Fehler | Folge |
|---|---|---|
| BF-10 | Kein CSRF-Schutz bei Formularen; `SameSite` mildert das | gering |
| BF-11 | Wird ein Einkaufzettel gelöscht, während er in der Web-App noch offen ist, gehen dort neu eingetragene Artikel ohne Meldung verloren | gering, bis zum Neuladen der Seite |
