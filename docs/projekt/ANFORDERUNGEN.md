# Anforderungen

Gemeinsam genutzte Einkaufzettel für einen kleinen, geschlossenen Personenkreis (Familie), bedient am Smartphone im Laden.
Es gibt eine Web-App und eine Android-App auf denselben Daten. Ohne Zusatz gilt eine Anforderung für beide.

**Regeln:** Jede Anforderung hat eine feste Nummer, die nie neu vergeben wird. Tests nennen die Nummer im Titel oder Kommentar;
`./dev docs` meldet Anforderungen ohne Test. Steht in der letzten Spalte „Hand“, wird sie von Hand geprüft.

## Begriffe

| Begriff | Bedeutung |
|---|---|
| Benutzer | Person mit persönlichem Login-Link, optional Admin und Profilbild |
| Einkaufzettel (Liste) | Benannte Liste, z. B. „Supermarkt“. Alle Benutzer sehen alle Listen. |
| Eintrag (Artikel) | Etwas zum Einkaufen mit Menge ab 1 und dem Benutzer, der es eingetragen hat |
| Vorschlag | Früher auf derselben Liste verwendeter Name |
| Login-Link | `login.php?hash=…`; der Hash ist das einzige Zugangsmerkmal |

## Anmeldung

| Nr. | Anforderung | Nachweis |
|---|---|---|
| FA-101 | Wer seinen persönlichen Login-Link öffnet, ist angemeldet und sieht den Einkaufzettel. | Test |
| FA-102 | Ein ungültiger Link zeigt eine verständliche Fehlermeldung. | Test |
| FA-103 | Die Anmeldung bleibt im Web ein Jahr lang bestehen, in der App dauerhaft. | Test |
| FA-104 | Fehlen die Cookies (z. B. Homescreen-App auf dem iPhone), meldet der im Browser gemerkte Zugang wieder an. | Test |
| FA-105 | Abmelden entfernt den Zugang vollständig vom Gerät. | Test |
| FA-106 | Ohne Anmeldung ist nichts sichtbar: Seiten leiten zur Anmeldung, die Sync-Schnittstelle antwortet mit 401. | Test |

## Einkaufzettel

| Nr. | Anforderung | Nachweis |
|---|---|---|
| FA-201 | Jeder kann neue Listen anlegen. Ein Name ist Pflicht. | Test |
| FA-202 | Alle sehen alle Listen und wechseln über die untere Navigation. | Test |
| FA-203 | Ohne oder mit unbekannter Auswahl erscheint die älteste Liste. | Test |
| FA-204 | Android-App: Nur Admins löschen einen Einkaufzettel, durch langes Drücken auf seinen Tab oder, bei nur einem, auf den Titel. Nach Rückfrage verschwindet er samt Artikeln und Vorschlägen endgültig bei allen. | Test |
| FA-301 | Ein Eintrag wird per Eingabefeld hinzugefügt und erscheint sofort. Das Feld ist danach leer und bereit. | Test |
| FA-302 | Die Menge lässt sich erhöhen und verringern, nie unter 1. | Test |
| FA-303 | Ein erledigter Eintrag wird gelöscht und ist 3 Sekunden lang mit „Rückgängig“ zurückholbar. Ein Seitenwechsel verhindert das Löschen nicht. | Test |
| FA-304 | Hinzufügen, Menge und Löschen funktionieren im Web auch über Formulare ohne JavaScript. | Test |
| FA-305 | Lange Wörter werden umbrochen, die Seite scrollt nie seitlich. | Test |
| FA-306 | Web-App: Die Kopfzeile zeigt, wer Einträge auf der Liste hat. Ein Profilbild lässt sich groß ansehen. | Test |
| FA-307 | Steht ein Artikel schon auf der Liste, wird er hervorgehoben statt doppelt angelegt. Ein begonnenes Löschen wird dabei zurückgenommen. Tragen zwei Personen offline dasselbe ein, bleibt ein Eintrag mit der größeren Menge. | Test |
| FA-308 | Android-App: Nach dem Hinzufügen, getippt, gesprochen oder als Vorschlag, scrollt die Liste zum neuen Eintrag. Er bleibt sichtbar, auch wenn die Tastatur aufgeht, bis man selbst scrollt. | Test |
| FA-309 | Android-App: Langes Drücken auf einen Eintrag öffnet ein Menü. „Kopieren“ legt den Namen ohne Menge in die Zwischenablage. Für jeden anderen Einkaufzettel gibt es „Verschieben in …“: Der Eintrag wechselt sofort mit seiner Menge dorthin. Steht der Artikel dort schon, werden die Mengen addiert. | Test |

## Vorschläge

| Nr. | Anforderung | Nachweis |
|---|---|---|
| FA-401 | Beim Tippen erscheinen bis zu 10 früher verwendete Namen, die den Text enthalten und gerade nicht auf der Liste stehen, häufige zuerst. | Test |
| FA-402 | Ein ausgewählter Vorschlag wird sofort hinzugefügt. | Test |
| FA-403 | Getippter Text wird erst mit Enter oder „+“ hinzugefügt, auch wenn er einem Vorschlag entspricht. | Test |
| FA-404 | Vorschläge gelten je Liste. | Test |

## Offline

| Nr. | Anforderung | Nachweis |
|---|---|---|
| FA-501 | Änderungen ohne Netz gehen nicht verloren und werden später gesendet. | Test |
| FA-502 | Solange Änderungen ausstehen, ist das sichtbar. | Test |

## Profil und Benutzerverwaltung

| Nr. | Anforderung | Nachweis |
|---|---|---|
| FA-601 | Das Profil zeigt Name, Bild und den eigenen Login-Link zum Kopieren. | Test |
| FA-602 | Das Profilbild lässt sich hochladen und quadratisch zuschneiden (JPEG, PNG, GIF, WebP, AVIF). | Test |
| FA-701 | Nur Admins sehen und nutzen die Benutzerverwaltung. | Test |
| FA-702 | Admins legen Benutzer an. Der Zugang wird automatisch erzeugt. | Test |
| FA-703 | Admins ändern Name und Admin-Recht. Der Login-Link bleibt dabei gleich. | Test |
| FA-704 | Admins löschen Benutzer nach Rückfrage, aber nie sich selbst. | Test |
| FA-705 | Admins sehen den vollständigen Login-Link jedes Benutzers zum Weitergeben. | Test |
| FA-706 | Einträge gelöschter Benutzer bleiben erhalten. | Test |

## Installation

| Nr. | Anforderung | Nachweis |
|---|---|---|
| FA-801 | Ohne Konfiguration führt jede Seite zum Installer. Er legt Schema, Konfiguration und ersten Admin an. | Test |
| FA-802 | Datenbankänderungen werden beim ersten Aufruf nach einem Update automatisch eingespielt. | Test |
| FA-803 | Nach der Installation ist der Installer gesperrt. | Test |

## Bedienung

| Nr. | Anforderung | Nachweis |
|---|---|---|
| FA-901 | Dialoge schließen mit Zurück, „Abbrechen“ und Klick daneben, ohne die Seite zu verlassen. | Test |

## Android-App

| Nr. | Anforderung | Nachweis |
|---|---|---|
| FA-1001 | Ein Widget zeigt eine wählbare Liste mit Mengen und dem Zeitpunkt des letzten Abgleichs. Antippen öffnet sie, „+“ öffnet das Eingabefeld. | Hand |
| FA-1002 | Text aus anderen Apps lässt sich teilen: Jede Zeile wird ein Artikel, vor dem Hinzufügen änderbar und abwählbar. | Test |
| FA-1003 | Gesprochene Artikel kommen sofort auf die Liste. „und“ sowie Aufzählungskommas trennen mehrere Artikel. Getippter Text bleibt im Feld. | Test |
| FA-1004 | Die Darstellung folgt dem hellen oder dunklen Modus des Geräts. | Hand |
| FA-1005 | Der gesamte Einkaufzettel ist ohne Netz lesbar und änderbar, auch nach einem Neustart. Nur Profil und Benutzerverwaltung brauchen Netz. | Test |
| FA-1006 | Änderungen anderer erscheinen bei geöffneter App nach wenigen Sekunden. | Test |
| FA-1007 | Ändert jemand etwas, holt die App anderer den neuen Stand auch geschlossen und aktualisiert das Widget. Es erscheint keine Benachrichtigung. Im Ruhezustand kann Android das bis zur nächsten Nutzung verzögern. | Test |
| FA-1008 | Im Widget lässt sich ein Eintrag direkt löschen und 3 Sekunden lang zurückholen, ohne die App zu öffnen. | Test |
| FA-1101 | Die App findet neue Fassungen auf dem eigenen Server, prüft und installiert sie nach einmaliger Erlaubnis selbst. | Test |
| FA-1102 | Das Web-Profil bietet die App zum Laden an und meldet sie mit einem Antippen an. | Test |

## Feste Produktauswahl (Android-App)

| Nr. | Anforderung | Nachweis |
|---|---|---|
| FA-1201 | Beim Anlegen eines Einkaufzettels lässt sich eine feste Produktauswahl wählen, z. B. McDonalds. Die Auswahl kommt vom Server, neue Produkte brauchen kein Update der App. | Test |
| FA-1202 | Ein solcher Zettel zeigt oben das Gewählte und darunter die Produkte als Kacheln mit Foto. Antippen öffnet die Optionen; ohne Optionen kommt das Produkt sofort auf die Liste. Nochmal dasselbe erhöht die Menge, andere Optionen ergeben einen eigenen Eintrag. | Test |
| FA-1203 | Optionen können sich ausschließen (6er oder 9er), Pflicht sein oder erst mit einer anderen erscheinen (Soße nur zum Menü). Alles, was es als Menü gibt, hat dieselben Menü-Optionen. Fester Inhalt, z. B. eines Happy Meals, steht im Auswahlblatt und beim gewählten Produkt. | Test |
| FA-1204 | Antippen eines gewählten Produkts ändert seine Optionen oder löscht es. Andere Einträge, z. B. aus der Web-App, bleiben sichtbar und löschbar. | Test |
| FA-1205 | Das Eingabefeld schlägt beim Tippen alle Produkte des Anbieters mit Foto vor. Ein Vorschlag wirkt wie eine Kachel. Passt keiner, kommt der Text ohne Foto auf die Liste. Die Fotos sind in der App enthalten und ohne Netz da. | Test, Fotos von Hand |

## Technische Anforderungen

| Nr. | Anforderung | Nachweis |
|---|---|---|
| NFA-01 | Eingaben werden immer als Text ausgegeben, nie als HTML ausgeführt. | Test |
| NFA-02 | Zugänge sind nicht erratbar (128 Bit), Cookies sind `HttpOnly`, `SameSite` und unter HTTPS `Secure`. | Test |
| NFA-03 | Datenbankfehler beim Verbindungsaufbau verraten keine Einzelheiten. | Test |
| NFA-04 | Das Format von `api/sync.php` bleibt mit älteren, noch offenen Seiten verträglich. | Test |
| NFA-05 | Jede Änderung wirkt genau einmal, auch wenn die Antwort verloren geht. Eine ungültige blockiert die übrigen nicht. | Test |
| NFA-06 | Die Schnittstelle der App gibt nie Login-Hashes anderer Personen an Nicht-Admins heraus und überträgt unveränderte Daten nicht erneut. | Test |
| NFA-07 | Die App reagiert auf Tippen in unter 100 ms und ist nach einem Kaltstart in unter 1 s bedienbar (Galaxy S10e). | Hand |
| NFA-08 | Die App läuft ab Android 12. Zugang und Daten bleiben auf dem Gerät und landen in keiner Cloud-Sicherung. | Hand |

Bewusst **nicht** vorgesehen: Passwörter, Rechte pro Liste, Kategorien.
