# F.20 Mitgelieferte Decks zum Hinzufügen („Decks entdecken“)

Stand: 24.12.2026

**Nachtrag 30.12.2026:** Die App liefert kein Deck mehr mit. San A liegt im privaten Repo `DlrgLernen-Decks` und wird über
den internen Bereich des Lehrgangs verteilt (Rechte an der Unterlage: DLRG). Ohne mitgelieferte Decks blendet die App
„Decks entdecken“ aus, die leere Deck-Liste führt zum Import. Ein gespeichertes mitgeliefertes Deck, das nicht mehr in der
APK ist, wird beim Start zum eigenen Deck (Lernstand und Chats bleiben) und lässt sich danach per Datei „Updaten“.

## Ziel

Die mitgelieferten Decks bleiben in der APK (`app/src/main/assets/decks/`), werden aber nicht mehr automatisch
angelegt. Wer die App neu installiert, startet mit einer leeren Deck-Liste und wählt unter „Decks entdecken“, was er
lernen will.

## Verhalten

- **Katalog „Decks entdecken“:** listet jedes mitgelieferte Deck mit Titel, Bereich, Kartenzahl (davon Multiple
  Choice) und Beschreibung. Die Beschreibung nennt die Quelle samt Auflage (San A: „Teilnehmerunterlage …, 3. Auflage
  Oktober 2021“); ein eigenes Feld dafür im Deck-Format gibt es bewusst nicht (Formatänderung samt Skill-Neubau für
  eine Zeile, die die Beschreibung schon enthält). Jeder Eintrag hat „Hinzufügen“ bzw. den Zustand „Hinzugefügt“.
  Erreichbar über „+“ → „Decks entdecken“ und aus der leeren Deck-Liste (Erklärtext + Knopf).
- **Hinzufügen** legt das Deck so an wie bisher die Startsynchronisierung (Herkunft „mitgeliefert“, Version, Bereich,
  Bestehensgrenze aus der Datei). Ein eigenes Deck mit derselben id blockiert das (kann nur bei sehr alten Importen
  vorkommen; Import reserviert die ids der mitgelieferten Decks schon) → Hinweis.
- **Startsynchronisierung:** aktualisiert nur noch mitgelieferte Decks, die gespeichert sind; fehlende werden nie
  angelegt. Ein entferntes Deck kommt so nicht zurück.
- **Entfernen:** Das Deck-Menü bietet „Löschen“ jetzt auch für mitgelieferte Decks, mit Rückfrage „Lernstand und Chats
  werden gelöscht. Du kannst es unter „Decks entdecken“ jederzeit neu hinzufügen.“ Neu hinzugefügt beginnt es ohne
  Lernstand. Umbenennen und Bereich ändern bleiben eigenen Decks vorbehalten (die Synchronisierung würde Titel und
  Bereich überschreiben, und ein umbenanntes mitgeliefertes Deck könnte ein eigenes vortäuschen).
- **Bestehende Installationen:** gespeicherte mitgelieferte Decks (San A) bleiben mit Lernstand und Chats.

## Wo der Zustand „installiert“ liegt

In der Deck-Tabelle selbst (Room): Ein mitgeliefertes Deck ist genau dann installiert, wenn es gespeichert ist.
Entfernen löscht die Zeile, Hinzufügen legt sie an; die Synchronisierung rührt nur vorhandene Zeilen an. Damit gibt es
keine zweite Quelle, die von den Decks abweichen kann (etwa ein DataStore-Flag „entfernt“ ohne passendes Deck nach
einem fehlgeschlagenen Löschen), und keine Migration: Bestehende Installationen haben ihre Decks bereits gespeichert.
Ein eigenes Flag bräuchte man erst, wenn Decks ohne Zutun nachinstalliert werden sollen (z. B. „neue Decks automatisch
hinzufügen“) – das ist nicht gewünscht.

## Architektur

- `DeckCatalog` (Port in `:core:domain`): `entries()` (Metadaten) und `deck(id)` (der vollständige Inhalt).
  Umsetzung jetzt: `BundledDeckCatalog` über die vorhandene `BundledDeckSource` (Assets) und `DeckFormat` (dieselbe
  Prüfung wie beim Import). Später kann eine signierte Fernquelle (GitHub-Release mit signiertem Katalog) als weitere
  Umsetzung dazukommen, ohne die Oberfläche zu ändern; sie ist hier nicht gebaut.
- `AddCatalogDeck` (Domain): legt ein Katalog-Deck an; Ergebnis `Added`, `AlreadyAdded`, `BlockedByUserDeck`, `NotFound`.
- `SyncBundledDecks`: ohne Installieren; Bericht ohne `installed`.
- Daten: `DeckRepository.delete` löscht jetzt jedes Deck (vorher nur eigene); `rename`/`changeCategory` bleiben auf
  eigene Decks beschränkt.

## Datenschutz

Kein Netz: Der Katalog liest nur die Assets der App. `docs/datenschutz.md` muss nicht geändert werden (geprüft: es erwähnt
weder mitgelieferte Decks noch Downloads).
