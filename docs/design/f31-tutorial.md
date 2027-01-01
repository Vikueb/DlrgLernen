# F.31 Tutorial und Update-Anleitung

Stand: 01.01.2027 – umgesetzt

## Ziel

Wer die App zum ersten Mal öffnet, weiß nach etwa einer Minute, wie Karten in die App kommen, wie man lernt und wie man
Updates bekommt. Laien können ein Update ohne fremde Hilfe installieren.

## Grundidee

Das Tutorial führt durch die **echte App**: Der Teil, um den es geht, ist gelb umrandet, alles andere abgedunkelt und
gesperrt. Antippen des umrandeten Teils löst die echte Funktion aus und führt das Tutorial dort weiter. Was man dabei
importiert oder einstellt, ist gespeichert. Gezeichnete Bilder gibt es nur für Abläufe außerhalb der App.

- Eine Leiste unter der App erklärt den Teil. Mit „Zurück“ und „Weiter“ kommt man immer zur vorigen oder nächsten
  Station; „Weiter“ ist nur dort rot, wo nicht der umrandete Teil der Hauptweg ist.
- **„Tutorial überspringen“** steht immer in der Leiste, auch in den aufklappenden Menüs. Eine Rückfrage nennt den
  späteren Fundort: Einstellungen → Über die App → „Tutorial ansehen“. Die Zurück-Geste fragt dasselbe.
- Bildschirme, auf denen man selbst etwas auswählt (Import, API-Schlüssel, Modell auf dem Gerät, Update-Anleitung), sind
  frei bedienbar; die Leiste nennt nur den Schritt. Nach der Rückkehr geht es weiter.

## Ablauf beim ersten Start

1. Start-Animation (F.22)
2. Tutorial über der App
3. „Wie möchtest du antworten?“ (F.29) wie bisher bei der ersten aufgedeckten Karte, also meist im Tutorial

- Die Frage „Nach Updates suchen?“ (F.23) steht in Schritt 6. Wer sie dort nicht beantwortet, bekommt danach den
  bisherigen Dialog.
- Beim ersten Start mit dieser Version wird festgehalten, ob die App neu ist (`PENDING`) oder schon benutzt wird (`DONE`:
  Decks vorhanden oder Update-Frage beantwortet). **Bestehende Nutzer** sehen es deshalb nicht von selbst.
- Öffnet eine Datei die App, geht die Datei vor; das Tutorial kommt beim nächsten Start über das App-Symbol.
- Mittendrin geschlossen: Beim nächsten Start beginnt es von vorn. Drehen und Prozessneustart behalten die Stelle.

## Stationen (`TutorialStop`)

| Schritt | Umrandet | Weiter durch |
|---|---|---|
| 1 Willkommen | – | „Weiter“ |
| 2 AI (freiwillig) | Tab „Einstellungen“, Anbieter, dann Schlüssel oder Modell | Auswahl nach Wunsch, „Weiter“ |
| 3 Karten hinzufügen | „+“, im Menü „Deck-Datei importieren“, mit API-Schlüssel auch „Aus Dokument erstellen“ | Import, Erstellung oder „Weiter“ |
| 4 Lernen | „Lernen“ am ersten Deck mit fälligen Karten, dann Karte und Knöpfe | eine beantwortete Karte (zählt); ohne Deck eine Übungskarte (zählt nicht) |
| 5 Üben, Prüfung, Fortschritt | „Lernoptionen“ (Menü nur zum Ansehen), Tab „Statistik“ | „Weiter“ |
| 6 Updates | „Nach Updates suchen“, Update-Anleitung, „Tutorial ansehen“ | „Weiter“, „Fertig“ |

Die AI kommt vor den Karten, damit sie in Schritt 3 schon Karten erstellen kann. Schritt 2 stellt beide Wege vor: „Auf dem Gerät“ (lokal, kostenlos, ohne Schlüssel, langsamer und ungenauer, keine Karten
aus Unterlagen) und Anbieter über das Internet mit eigenem Schlüssel.

## Update-Anleitung („So installierst du ein Update“)

Eigener Bildschirm, offline lesbar. Erreichbar in Schritt 6, unter Einstellungen → Über die App und im Dialog „Neue
Version verfügbar“. Sechs Schritte mit Bild: Download-Seite öffnen, Datei herunterladen, Datei öffnen, Installation
erlauben, Aktualisieren, Erlaubnis wieder ausschalten. Ganz oben: die alte App nicht löschen. Am Ende Hilfe bei „App nicht
installiert“, Play Protect und zugeklappten „Assets“.

- Der Knopf öffnet die neuere Version, wenn die App eine kennt, sonst `/releases`. `/releases/latest` lässt
  Vorabversionen aus und führt deshalb ins Leere.
- Die Bilder sind in Compose gezeichnet, dick umrandet ist, worauf man tippt. Sie passen sich Design und Schriftgröße an
  und veralten nicht mit jeder Änderung von GitHub oder Android. Für TalkBack sind sie ausgeblendet; der Text sagt alles.

## Technik

- Bildschirme markieren ihre Teile mit `Modifier.tutorialTarget(…)`; ohne Tutorial ändert das nichts. `SpotlightBox` dunkelt
  ab und schluckt Berührungen außerhalb, bevor ein Element darunter sie sieht. Aufklappende Menüs sind eigene Fenster und
  haben eine eigene `SpotlightBox` mit Leiste (`SheetTutorial`).
- `TutorialHost` hält Station und Bildschirm zusammen, `TutorialViewModel` merkt sich die Station im `SavedStateHandle`,
  `TutorialProgress` den Status im DataStore `app_settings`. Keine Datenbank-Änderung, keine neue Berechtigung.
- **Grenze:** TalkBack und Tastatur lösen Elemente direkt aus; dort führt das Tutorial, sperrt aber nicht. Öffnet jemand so
  einen anderen Bildschirm, führt die Leiste zurück.
- Ist beim ersten Start die Datenbank nicht lesbar, wird nichts festgelegt und das Tutorial kommt diesmal nicht.

## Offen

- [ ] Test auf einem echten Handy, auch mit TalkBack.
- [ ] Jemand ohne Vorwissen installiert mit der Anleitung ein Update.
