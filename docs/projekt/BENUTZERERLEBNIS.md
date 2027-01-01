# Benutzererlebnis

Die App wird im Laden benutzt: einhändig, in Eile, oft mit schlechtem Netz. Daran misst sich jede Entscheidung.

## Grundsätze

1. **Sofort reagieren.** Jede Eingabe ändert die Anzeige unmittelbar. Der Server wird im Hintergrund informiert.
2. **Nie blockieren.** Fehlendes Netz verhindert keine Bedienung des Einkaufzettels.
3. **Fehler verzeihen.** Löschen ist zurückholbar statt durch Rückfragen gebremst. Nur Unwiderrufliches (Benutzer oder Einkaufzettel löschen) fragt nach.
4. **Wenig tippen.** Vorschläge decken den Normalfall ab, das Eingabefeld bleibt nach dem Hinzufügen bereit.
5. **Keine Überraschungen.** Der Zurück-Knopf schließt zuerst den offenen Dialog. Getippter Text löst nie von allein etwas aus.

## Muster

| Situation | Verhalten |
|---|---|
| Eintrag hinzufügen | erscheint am Ende der Liste, bis zur Bestätigung durch den Server leicht gekennzeichnet |
| Eintrag erledigen | wird durchgestrichen, 3 Sekunden „Rückgängig“, dann entfernt |
| Artikel steht schon da | hinscrollen und kurz lila hervorheben, keine Meldung |
| Änderungen stehen aus | kleines, ruhiges Symbol; keine Meldung, keine Sperre |
| Eingabe fehlerhaft | Meldung in einfachem Deutsch direkt auf der Seite |
| Wichtige Aktion | Dialog statt neuer Seite |
| Leere Liste | kurzer Satz, was als Nächstes zu tun ist |

## Android-App

- Eingabefeld und Vorschläge liegen unten, erreichbar mit dem Daumen. Vorschläge sind so hoch wie das Eingabefeld, damit man sie sicher
  trifft. Zwischen Listen wird gewischt oder getippt.
- Sprechen fügt sofort hinzu, bei „Milch und Eier“ zwei Artikel. Getipptes wartet dagegen auf Enter oder „+“, weil man es noch ändert.
- Nach dem Hinzufügen ist der neue Eintrag zu sehen, damit man gleich die Menge ändern kann. Bei mehreren gesprochenen ist es der
  letzte. Einträge anderer bewegen die Liste nicht, sonst tippt man daneben.
- Der Kopf ist eine einzige Zeile: Bei mehreren Listen stehen die Tabs anstelle des Titels. Der Platz gehört den Artikeln.
- Admins löschen einen Einkaufzettel durch langes Drücken auf seinen Tab. Bewusst ohne sichtbaren Knopf: Das kommt selten vor und darf
  beim Einkaufen nicht versehentlich passieren.
- Langes Drücken auf einen Eintrag bietet „Kopieren“ und je anderem Einkaufzettel „Verschieben in …“. Ohne Rückfrage, weil sich der
  Eintrag genauso zurückschieben lässt.
- Ein Zettel mit fester Produktauswahl hat Kacheln mit Foto, das Eingabefeld schlägt alle übrigen Produkte vor. Optionen öffnen sich in einem Blatt von unten, eine
  Pflichtwahl ist schon getroffen. Oben steht das Gewählte kompakt mit allen Optionen, damit man es beim Bestellen vorlesen kann.
- Die zuletzt gezeigte Liste erscheint beim nächsten Start sofort, ohne Ladeanzeige.
- Ohne Netz steht oben ruhig „Offline · 3 Änderungen ausstehend“. Gesperrt ist nur, was wirklich Netz braucht.
- Im Widget steht die Menge vorn. Löschen geht dort direkt, der Eintrag bleibt wie in der App 3 Sekunden durchgestrichen mit „Rückgängig“.
- Updates stören nie beim Einkaufen. Ein Punkt am Profilbild zeigt, dass eines bereitliegt.

## Sprache

Deutsch, kurz, ohne Fachbegriffe. Schaltflächen benennen die Wirkung („Speichern“, „Benutzer löschen“), nicht „OK“.

## Zugänglichkeit

Schaltflächen nur mit Symbol tragen ein `aria-label`. Zustände werden nicht allein durch Farbe gezeigt.
Zielgröße für neue Bedienelemente: mindestens 44 × 44 Pixel.
