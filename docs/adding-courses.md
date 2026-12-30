# Weitere Lehrgänge ergänzen

So entsteht ein Lernsatz für einen Lehrgang, oder ein bestehender wird aktualisiert.

**Lernsätze aus Unterlagen der DLRG kommen nicht in dieses öffentliche Repo und nicht in die App.** Sie liegen im privaten
Repo `DlrgLernen-Decks` (`decks/<deck-id>.json`, Quellen-Links unter `sources/`) und werden über den internen Bereich des
Lehrgangs verteilt; Teilnehmende importieren die Datei. Nur frei verteilbare Lernsätze dürfen nach
`app/src/main/assets/decks/`.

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

Ergebnis ist eine JSON-Datei im [Lernsatz-Format](deck-format.md) . Frei
verteilbare Lernsätze liegen unter `app/src/main/assets/decks/<deck-id>.json`: Alle gültigen `*.json` dort erscheinen unter „Decks
entdecken“ (Titel, Bereich, Kartenzahl, Beschreibung); eine Registrierung im Code ist nicht nötig. Installiert wird
nichts automatisch: Nutzer fügen ein Deck dort selbst hinzu, und beim App-Start werden nur hinzugefügte Decks
aktualisiert (Spezifikation: [`design/f20-deck-catalog.md`](design/f20-deck-catalog.md)). Die Beschreibung sollte
deshalb Quelle und Auflage nennen, z. B. „auf Grundlage der Teilnehmerunterlage …, 3. Auflage Oktober 2021“.

Wege, die Datei zu erstellen:

- **In der App**: „Deck hinzufügen“ → „Aus Dokument erstellen“ (braucht einen API-Key), Karten prüfen, speichern,
  dann über das Deck-Menü exportieren.
- **Mit Claude** (Claude Code oder claude.ai, ohne API-Key): Skill `skills/dlrg-lernsatz` (ZIP:
  `skills/dlrg-lernsatz.zip`) mit der Unterlage verwenden. Er nutzt dieselben Regeln wie die App und prüft die Datei
  mit `scripts/check_deck.py`; Aufbau und Pflege: [`design/skill-deck-creation.md`](design/skill-deck-creation.md).

Regeln für die Inhalte:

- `deck.id` = Ordnername des Lehrgangs, `deck.category` = Bereich, `deck.version` = `1`.
- Karten aus der Unterlage: `provenance: "author"`, `source` mit Kapitel und Seite.
- Die Unterlage ist die Grundlage. Inhalte, die nicht mehr dem aktuellen Stand entsprechen (z. B. ERC/GRC-Leitlinien),
  bleiben unverändert und bekommen einen `flag` (`info` oder `warning`, `provenance: "ai"`, `reference` mit
  Quellenangabe).
- Quellen-Links für Flags: geprüfte HTTPS-Links in `sources/<deck-id>-flag-links.json` sammeln (Schlüssel = exakter
  `reference`-Text) und mit
  `python3 scripts/add_flag_links.py ../DlrgLernen-Decks/decks/<deck-id>.json ../DlrgLernen-Decks/sources/<deck-id>-flag-links.json`
  eintragen. Jeden Link vorher im Browser öffnen und die Prüfung im Verifikationsprotokoll festhalten.

## 3. Prüfen

```bash
python3 skills/dlrg-lernsatz/scripts/check_deck.py ../DlrgLernen-Decks/decks/<deck-id>.json
```

Das Skript prüft die Datei mit denselben Regeln wie der Import (Schema, Längen, Steuerzeichen, Links) und meldet Flags
ohne Link. Danach die App auf dem Emulator starten, die Datei importieren und den Lernsatz einmal durchblättern (Reihenfolge laut `CLAUDE.md`: erst bauen, Gradle stoppen,
dann Emulator).

Für die Stellensuche im Chat („Passende Stellen“) gibt es eine Synonym- und Abkürzungsliste:
`core/domain/src/main/resources/de/vikueb/dlrglernen/domain/document/synonyms.txt` (Format im Dateikopf: eine Gruppe je
Zeile, Wörter durch Komma, das Wort der Unterlage zuerst, Unterbegriffe nach `<-`). Fachbegriffe eines neuen Lehrgangs, die Lernende anders
nennen als die Unterlage, dort ergänzen und mit Fragen im Golden Set (`SanAGoldenSetTest`) prüfen. Der Test braucht
die lokale San-A-PDF und `pdftotext`; ohne sie (z. B. auf CI) wird er übersprungen.

## 4. Bestehenden Lernsatz aktualisieren

- Karten-`id`s beibehalten: Lernstand und Chats hängen an der Kennung. Neue Karten bekommen neue Kennungen.
- Entfernte Karten einfach weglassen: Beim Import mit „Updaten“ werden sie archiviert (Lernstand bleibt erhalten).
- **`deck.version` erhöhen**, auch bei reinen
  Änderungen an Titel, Beschreibung, Bereich oder Links.

## 5. Abschließen

- Im privaten Repo committen und die Datei im internen Bereich des Lehrgangs ablegen.
