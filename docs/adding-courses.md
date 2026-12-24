# Weitere Lehrgänge ergänzen

So kommt ein neuer Lehrgang als mitgelieferter Lernsatz in die App, oder ein bestehender wird aktualisiert.

## 1. Material ablegen

```
material/<bereich>/<lehrgang>/
```

- `<bereich>`: einer der Werte aus `deck.category`: `schwimmen`, `rettungsschwimmen`, `sanitaetswesen`, `einsatz`,
  `verwaltung`, `sonstiges` (Liste und Bedeutung: [`deck-format.md`](deck-format.md)).
- `<lehrgang>`: kurzer Ordnername in Kleinbuchstaben, z. B. `san-b` oder `rettungsschwimmen-silber`. Er sollte
  der späteren Deck-Kennung entsprechen.
- Die Unterlagen (PDF o. Ä.) kommen unverändert in diesen Ordner, bleiben aber **nur lokal**: Das Repo ist
  öffentlich, die Rechte an den Teilnehmerunterlagen liegen bei der DLRG. `.gitignore` schließt `material/**/*.pdf`
  aus; andere Formate (z. B. `.docx`) nicht einchecken. Nach dem Erstellen der Karten wird die Unterlage nur noch für
  lokale Suchqualitäts-Tests gebraucht (siehe [`material/README.md`](../material/README.md)).

Beispiel (lokal): `material/sanitaetswesen/san-a/TeilnehmerunterlageSan_A_2021.pdf`.

## 2. Lernsatz-Datei erzeugen

Ergebnis ist eine JSON-Datei im [Lernsatz-Format](deck-format.md) unter
`app/src/main/assets/decks/<deck-id>.json`. Alle gültigen `*.json` in diesem Ordner erscheinen unter „Decks
entdecken“ (Titel, Bereich, Kartenzahl, Beschreibung); eine Registrierung im Code ist nicht nötig. Installiert wird
nichts automatisch: Nutzer fügen ein Deck dort selbst hinzu, und beim App-Start werden nur hinzugefügte Decks
aktualisiert (Spezifikation: [`design/f20-deck-catalog.md`](design/f20-deck-catalog.md)). Die Beschreibung sollte
deshalb Quelle und Auflage nennen, z. B. „auf Grundlage der Teilnehmerunterlage …, 3. Auflage Oktober 2021“.

Wege, die Datei zu erstellen:

- **In der App**: „Deck hinzufügen“ → „Aus Dokument erstellen“ (braucht einen API-Key), Karten prüfen, speichern,
  dann über das Deck-Menü exportieren und die Datei nach `assets/decks/` kopieren.
- **Mit Claude** (Claude Code oder claude.ai, ohne API-Key): Skill `skills/dlrg-lernsatz` (ZIP:
  `skills/dlrg-lernsatz.zip`) mit der Unterlage verwenden. Er nutzt dieselben Regeln wie die App und prüft die Datei
  mit `scripts/check_deck.py`; Aufbau und Pflege: [`design/skill-deck-creation.md`](design/skill-deck-creation.md).

Regeln für die Inhalte:

- `deck.id` = Ordnername des Lehrgangs, `deck.category` = Bereich, `deck.version` = `1`.
- Karten aus der Unterlage: `provenance: "author"`, `source` mit Kapitel und Seite.
- Die Unterlage ist die Grundlage. Inhalte, die nicht mehr dem aktuellen Stand entsprechen (z. B. ERC/GRC-Leitlinien),
  bleiben unverändert und bekommen einen `flag` (`info` oder `warning`, `provenance: "ai"`, `reference` mit
  Quellenangabe).
- Quellen-Links für Flags: geprüfte HTTPS-Links in `docs/sources/<deck-id>-flag-links.json` sammeln (Schlüssel = exakter
  `reference`-Text, siehe `docs/sources/san-a-flag-links.json`) und mit
  `python3 scripts/add_flag_links.py app/src/main/assets/decks/<deck-id>.json docs/sources/<deck-id>-flag-links.json`
  eintragen. Jeden Link vorher im Browser öffnen und die Prüfung im Verifikationsprotokoll festhalten.

## 3. Prüfen

```bash
./gradlew build
```

`BundledDeckAssetsTest` liest jede mitgelieferte Datei mit denselben Regeln wie der Import (Schema, Längen,
Steuerzeichen, Links) und prüft, dass jeder Flag mit Quellenangabe mindestens einen Link hat. Danach die App auf dem
Emulator starten und den Lernsatz einmal durchblättern (Reihenfolge laut `CLAUDE.md`: erst bauen, Gradle stoppen,
dann Emulator).

Für die Stellensuche im Chat („Passende Stellen“) gibt es eine Synonym- und Abkürzungsliste:
`core/domain/src/main/resources/de/vikueb/dlrglernen/domain/document/synonyms.txt` (Format im Dateikopf: eine Gruppe je
Zeile, Wörter durch Komma, das Wort der Unterlage zuerst, Unterbegriffe nach `<-`). Fachbegriffe eines neuen Lehrgangs, die Lernende anders
nennen als die Unterlage, dort ergänzen und mit Fragen im Golden Set (`SanAGoldenSetTest`) prüfen. Der Test braucht
die lokale San-A-PDF und `pdftotext`; ohne sie (z. B. auf CI) wird er übersprungen.

## 4. Bestehenden Lernsatz aktualisieren

- Karten-`id`s beibehalten: Lernstand und Chats hängen an der Kennung. Neue Karten bekommen neue Kennungen.
- Entfernte Karten einfach weglassen: Installierte Apps archivieren sie (Lernstand bleibt erhalten).
- **`deck.version` erhöhen** – sonst übernehmen Apps, die das Deck hinzugefügt haben, die Änderung nicht. Das gilt auch für reine
  Änderungen an Titel, Beschreibung, Bereich oder Links.

## 5. Abschließen

- `README.md` (Tabelle „Stand“) und `docs/TODO.md` ergänzen.
- Commit im Conventional-Commits-Stil, z. B. `feat(content): add the San B deck`.
