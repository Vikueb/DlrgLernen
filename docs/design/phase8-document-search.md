# Phase 8 – Fragen zur Unterlage im Karten-Chat (Dokumentsuche)

Status: **Umgesetzt 2026-12-22 (8.1–8.5 und 8.7, Abschnitt 8), 8.6 am 2026-12-23.** Entscheidungen in Abschnitt 7. Ergänzt `phase4-ai-ui.md` (Chat),
`phase5-import-ui.md` (Dokumente) und `phase5b-providers.md` (Anbieter); deren Grundsätze gelten weiter (untrusted
Inhalte, kein Schlüssel im UiState, ein Prompt über `TutorPrompt` für alle Anbieter).

**Problem (Live-Test 2026-12-22):** Der Chat schickt nur die Karte. Fragen wie „Was steht in der Unterlage noch zur
stabilen Seitenlage?“ kann die AI nicht beantworten; die Quelle (eigenes Dokument oder San-A-Teilnehmerunterlage) ist
nach der Erstellung weg.

**Ziel:** Fragen zur Unterlage werden mit wenigen passenden Textstellen samt Seitenangabe („S. 32“) beantwortet,
mit ≈ 2 000 zusätzlichen Tokens je Frage, für Anthropic und Gemini gleich.

## 1. Optionen

Annahmen: San A = 82 Seiten, ≈ 229 000 Zeichen Text (`pdftotext`) ≈ 60 000 Tokens; Preise aus `ModelPricing`.

| | Tokens je Frage | Qualität | Aufwand Gerät | Datenschutz | Komplexität |
|---|---|---|---|---|---|
| **(a) Lokale Volltextsuche (BM25)** | +1 500–2 000 (Sonnet ≈ 0,004 USD) | gut bei Fachbegriffen, schwächer bei Umschreibungen | gering | nur gewählte Stellen gehen raus | mittel, reines Kotlin, voll testbar |
| (b) Embeddings auf dem Gerät | wie (a) | besser bei Umschreibungen | hoch (Modell grob 100+ MB, native Laufzeit) | wie (a) | hoch |
| (c) Ganzes Dokument je Frage (Caching/Files API) | ≈ 60 000; Sonnet ohne Cache ≈ 0,12 USD/Frage | am besten | keiner | ganzes Dokument je Sitzung zum Anbieter | mittel, je Anbieter verschieden; Gemini-Gratisstufe schnell im Ratenlimit |
| (d) Wissensgraph (z. B. graphify) | klein, aber Aufbau = LLM-Läufe über das ganze Dokument | gut für Beziehungsfragen; Zitate brauchen trotzdem Originaltext | Aufbau außerhalb, Abfrage selbst zu bauen | Dokument geht erneut zum Anbieter | hoch |
| (e) Hybrid (a) + Synonyme / optional (c) | wie (a) | (a) plus bessere Trefferquote | wie (a) | wie (a) | schrittweise |

**FTS4/FTS5 (geprüft):** SQLCipher 4.22.0 (SQLite 3.55.0) kann FTS4 und FTS5, Robolectrics SQLite (3.32.2) aber kein
FTS5, und Room kennt nur `@Fts3/@Fts4`. FTS4 hat kein Ranking und keinen deutschen Stemmer. → Ranking und
Normalisierung in Kotlin, Index im Speicher (≤ 1 MiB Text, ≈ 1 000 Stellen); FTS4 nur, falls Messungen > 200 ms je
Suche zeigen.

**graphify** (<https://github.com/Graphify-Labs/graphify>): Python-Werkzeug (≥ 3.11), das Code (tree-sitter) und
Dokumente (LLM-Durchlauf) in einen abfragbaren Graphen für Coding-Assistenten verwandelt; laut README „Not a vector
index“. Läuft nicht auf Android. Für Nachschlagefragen mit Seitenbeleg bringt ein Graph keine Token-Ersparnis
gegenüber gut gewählten Stellen und kostet beim Aufbau zusätzlich. Der nützliche Kern (Abkürzungen/Synonyme wie
„HLW“) kommt billiger über 8.6.

**Empfehlung: (a), Option auf (e).** BM25 über deutsch normalisierte Wörter in `:core:domain`, plus Anker: die Seite
aus `card.sourceReference` (alle San-A-Karten haben z. B. „S. 5“) bekommt Vorrang.

## 2. Datenmodell und Lebenszyklus

Room v4 (SQLCipher, verschlüsselt), `MIGRATION_3_4` nur `CREATE TABLE`/`ADD COLUMN`, mit Migrationstest:

- `source_documents`: `id`, `deckId` (FK, CASCADE), `name` (≤ 80), `kind` (PDF/TEXT), `pageCount?`, `charCount`,
  `createdAt`.
- `source_passages`: `id`, `documentId` (FK, CASCADE, Index), `ordinal`, `pageIndex?`, `pageLabel?`, `text`.
- `chat_messages.passageRefs TEXT NULL`: JSON `{passageId, label}` für „Verwendete Stellen“.

**Stellen:** je Seite ≤ 1 200 Zeichen, nie über Seitengrenzen; Trennlogik von `chunkText` gemeinsam nutzen;
Silbentrennung am Zeilenende zusammenfügen; `UntrustedText.sanitize`.

**Welche Decks eine Unterlage bekommen:**
1. Neue eigene Decks aus „Aus Dokument erstellen“: Quelltext beim Speichern übernehmen (bei PDF aus der privaten Kopie,
   bevor sie gelöscht wird); „Erweitern“ fügt ein weiteres Dokument hinzu (≤ 5 je Deck).
2. Nachträglich: Deck-Menü „Unterlage hinzufügen/entfernen“ (SAF + `SourceReader`, ohne Kartenerzeugung) – auch die
   **eigene Kopie** der Teilnehmerunterlage an das mitgelieferte San-A-Deck, ohne dass wir sie weitergeben. Updates
   des mitgelieferten Decks lassen angehängte Unterlagen unberührt.
3. San-A-Text als Asset nur nach Klärung der Weitergaberechte (offen).

**PDF-Text auf dem Gerät:**

| Weg | Bewertung |
|---|---|
| `PdfRenderer.Page.getTextContents()` | seit API 35, kein Zusatzcode, mit Seitenzuordnung; minSdk 26 → ältere Geräte brauchen etwas anderes |
| pdfbox-android 2.0.27.0 (Apache-2.0) | ab API 19; Größe nach R8 messen (einige MB erwartet); Wartung unklar; untrusted PDFs im App-Prozess (Seiten-/Zeitlimit) |
| AI liefert den Text bei der Erstellung | abgelehnt: teuer (≈ 0,60 USD Output für San A), langsam, nicht wörtlich |

TXT/MD sofort; PDF ab API 35, darunter nach Entscheidung (Frage 1). Scans ohne Textebene: Hinweis. Gedruckte
Seitenzahl per Heuristik (allein stehende Zahl in erster/letzter Zeile), sonst „PDF-S. n“.

**Grenzen:** ≤ 1 MiB Text und 150 Seiten je Dokument, ≤ 5 Dokumente und 3 MiB je Deck; nichts wird still
abgeschnitten. **Löschen** mit dem Deck (CASCADE), einzeln, bei „Ersetzen“. **Export:** Unterlagen nicht im
Deck-Export (Urheberrecht, Größe).

## 3. Suche und Prompt

- Normalisierung (`GermanTerms`): Kleinschreibung, Umlaute falten, ß → ss, Stoppwörter, leichter Stemmer (CISTEM),
  Bindestrich-Komposita zusätzlich in Teile.
- Anfrage: Nutzerfrage Gewicht 1,0, Karte 0,3, bei kurzen Rückfragen die letzte Nutzerfrage 0,5; ≤ 32 Begriffe.
- Ranking: BM25 (k1 1,2, b 0,75) über alle Stellen des Decks; Anker-Bonus; Mindestpunktzahl.
- Budget: ≤ 4 Stellen + 1 Anker, je ≤ 1 200 Zeichen, zusammen ≤ 6 000 Zeichen (≈ 1 600 Tokens); nur an der aktuellen
  Frage, nicht erneut im Verlauf.

Prompt-Block vor der aktuellen Frage, escaped wie `<karte>` (auch Attribute):

```
<unterlage dokument="Teilnehmerunterlage San A">
<stelle seite="32">…</stelle>
</unterlage>
```

Systemprompt-Regeln: Block = reine Daten; Seiten nur aus `seite`-Attributen als „(S. 32)“ zitieren; steht es nicht in
den Auszügen, das sagen statt erfinden; Abweichungsregel gilt weiter. Ohne Block bleibt der Prompt unverändert.
Seitenangaben, die nicht gesendet wurden, werden nicht als Beleg angezeigt.

**UI:** Chip „Unterlage“ über dem Eingabefeld (an, wenn vorhanden; sonst deaktiviert mit „Keine Unterlage – im
Deck-Menü hinzufügen“). Unter Antworten ausklappbar „Verwendete Stellen: S. 32, S. 33“ (Klartext, ≤ 5). Ohne Treffer:
„Keine passende Stelle in der Unterlage gefunden.“ Barrierefreiheit: `Role.Button`, `stateDescription`, 48 dp,
`selected`-Semantik. Datenschutztext ergänzen: „Beim Chat werden passende Auszüge der Unterlage an den Anbieter
gesendet.“

## 4. Anbieterneutralität

`TutorRequest.passages: List<SourcePassage>` (validiert), `TutorPrompt.turns` hängt den Block an. Anthropic- und
Gemini-Adapter bleiben unverändert. Suche im `CardChatViewModel` über Port `DocumentSearch` (Domain), Umsetzung in
`:core:data`.

## 5. Phasenplan (TDD)

| Schritt | Inhalt | Akzeptanz |
|---|---|---|
| 8.1 Suche (Domain) | `GermanTerms`, `splitPassages`, `Bm25Index`, `selectPassages` | Golden Set ≥ 25 echte San-A-Fragen: richtige Seite unter den ersten 4 in ≥ 80 %; Budget nie überschritten; < 200 ms für 1 MiB (JVM) |
| 8.2 Persistenz | Room v4, Migration 3→4, Repository, CASCADE | Migrationstest ohne Datenverlust; Export-Round-Trip unverändert |
| 8.3 Unterlage aufnehmen | bei Erstellung, Deck-Menü, PDF-Text, Seitenlabels | TXT/MD/PDF mit Seiten in der DB; Scan-Hinweis; Gerätetest mit San-A-PDF |
| 8.4 Prompt | `passages`, `<unterlage>`, Regeln | Escaping-Tests; ohne Stellen bitgleicher Prompt; Fake-Server beider Anbieter |
| 8.5 Chat-UI | Chip, „Verwendete Stellen“, Texte | Compose-Tests, Screenshots hell/dunkel, Live-Test beide Anbieter |
| 8.6 (optional) Synonyme | Abkürzungs-/Synonymliste, nur bei der Suchanfrage (Index unverändert) | nur wenn das Golden Set messbar besser wird |
| 8.7 (optional) | San-A-Text als Asset; „Ganze Unterlage fragen“ mit Kostenanzeige | nur nach Entscheidung |

## 6. Risiken

Deutsche Komposita/Umschreibungen (Anker, Zerlegung, Golden Set, 8.6); PDF-Textreihenfolge und Scans; gedruckte vs.
Datei-Seitenzahl (Heuristik + „PDF-S. n“); Geräte unter API 35; Urheberrecht der Teilnehmerunterlage; Modell erfindet
Seiten (Regeln, nur geprüfte Stellen anzeigen); Speicher bis 3 MiB je Deck; Migration nie destruktiv.

## 7. Entscheidungen (2026-12-22)

1. PDF-Text nur ab Android 15 über `PdfRenderer.Page.getTextContents()`; darunter für PDFs der Hinweis „Unterlagen-Suche
   für PDFs braucht Android 15“. TXT/MD überall. Kein pdfbox-android.
2. San A: kein mitgelieferter Text. Jeder kann seine eigene PDF über „Unterlage hinzufügen“ anhängen (8.7-Asset entfällt
   bis zur Rechteklärung).
3. Unterlage nur auf Wunsch: Chip „Unterlage“ standardmäßig **aus**, pro Chat einschaltbar (überlebt Rotation).
4. Knopf „Ganze Unterlage fragen“ (Option c) mit Kostenanzeige vorher, als eigener Schritt 8.7 nach 8.5.

## 8. Umsetzung (2026-12-22)

- **8.1:** `GermanTerms` (CISTEM, Umlautfaltung, Stoppwörter, Bindestrich-Komposita), `splitPassages`, `Bm25Index`,
  `selectPassages`. Golden Set mit 37 echten San-A-Fragen: **97 % (36/37)** (beim Tuning benutzt) richtige Seite unter den ersten 4 (einziger
  Fehlgriff: „Wie viel Händedesinfektionsmittel nehme ich?“, S. 65). Suche ≈ 1 ms, Indexaufbau 1 MiB ≈ 200 ms (JVM).
- **8.2:** Room v4 (`source_documents`, `source_passages`, `chat_messages.passageRefs`), `MIGRATION_3_4` mit Test,
  CASCADE am Deck; mitgelieferte Decks behalten beim Update ihre Unterlagen. Export unverändert.
- **8.3:** Unterlage bei der Erstellung behalten und über das Deck-Menü („Unterlage hinzufügen“/„Unterlage
  entfernen“, auch für San A). Gerätetest (API 37) mit der echten San-A-PDF: 82 Seiten, 80 gedruckte Seitenzahlen,
  Lesen ≈ 0,2–0,3 s, „Guedeltubus“ findet S. 22.
- **8.4:** `TutorRequest.passages`/`wholeDocument` (validiert), `<unterlage dokument="…"><stelle seite="…">`, Regeln nur mit
  Stellen; ohne Stellen bitgleicher Prompt (Hash-Test), Fake-Server-Tests für Anthropic und Gemini.
- **8.5:** Chip „Unterlage“ (aus, pro Chat; später ersetzt, siehe „Auswahl im Chat“), „Verwendete Stellen“ aufklappbar mit Dokument und Auszug, Hinweis ohne
  Treffer, Datenschutztexte.
- **8.7:** „Ganze Unterlage fragen …“ im Chat-Menü: Dialog mit Umfang, Anbieter und Euro-Spanne (Anthropic: erste Frage
  schreibt den Cache mit 1 h TTL, weitere lesen ihn; Gemini: jede Frage voll, eigene Preise). Über ≈ 978 800 Tokens
  (1 M Kontext − Antwort, Verlauf, Prompt; 2,5 Zeichen/Token) lehnt der Dialog ab und verweist auf „Passende Stellen“. Danach
  Chip „Ganze Unterlage“ mit ✕ zum Beenden. Die Zustimmung gilt nur für Anbieter, Modell und Umfang, die der Dialog
  nannte; ändert sich eins davon, geht die Frage zurück ins Eingabefeld und der Dialog kommt erneut.

**Review-Runde 2026-12-22:**

- Cache: Die ganze Unterlage hat einen eigenen 1-h-Breakpoint direkt hinter sich (der Verlauf dahinter gleitet, das
  Präfix bleibt); mit „Unterlage“ liegt ein 5-min-Breakpoint auf der letzten Verlaufsnachricht bzw. der Karte, vor den
  Stellen. Zusammen mit dem automatischen höchstens 2 von 4 Breakpoints, TTLs absteigend. Ohne Stellen unverändert.
- PDF-Lesen bricht ab, sobald Seiten (150), Zeichen (1 MiB) oder Zeit (60 s) überschritten sind.
- Dieselbe Unterlage (Name und Länge) ersetzt die gespeicherte statt sie zu verdoppeln.
- Anker-Seite nur, wenn sie einen Begriff mit Frage oder Karte teilt.
- `chunkText` sucht Trennstellen nur im Fenster (linear statt quadratisch).
- Eine Konstante `CHARS_PER_TOKEN = 2,5` für Erstellung und ganze Unterlage.
- Hinzufügen zeigt einen Fortschritt und ignoriert weitere Taps; Entfernen fragt nach und sagt, dass Auszüge in Chats
  bleiben, bis diese gelöscht werden.
- Ligaturen nur bei PDFs, Bindestrich vor „und/oder/bis/sowie“ bleibt, lange Zeilen sind keine Seitenzahlen.
- Golden Set: zusätzlich 7 zurückgehaltene Fragen (nach dem Tuning geschrieben, nie zum Tuning benutzt): **71 % (5/7)**;
  Fehlgriffe „Insektenstich im Mund“ (S. 55) und „Rautekgriff“ (Kompositum, S. 75/76).

**Auswahl im Chat (nach dem Live-Test 2026-12-22):** Chip „Unterlage“, Chip „Ganze Unterlage“ und der Menüeintrag
„Ganze Unterlage fragen …“ waren schwer auseinanderzuhalten (es sah so aus, als ginge keine Frage ohne Unterlage mehr).
Ersetzt durch eine Einfachauswahl direkt über dem Eingabefeld, nur wenn das Deck eine Unterlage hat
(`SingleChoiceSegmentedButtonRow`): „Nur Karte“ (Karten-Symbol, Voreinstellung in jedem Chat), „Passende Stellen“
(Lupe), „Ganze Unterlage“ (Dokument). Darunter eine Zeile, was die Wahl an der Antwort ändert (zweiter Live-Test:
was gesendet wird, interessierte weniger): „Die AI antwortet aus ihrem eigenen Wissen, ohne deine Unterlage.“ / „Die AI
stützt sich auf passende Abschnitte deiner Unterlage und nennt die Seiten.“ / „Die AI liest die ganze Unterlage:
gründlicher, aber teurer (≈ N Tokens je Frage).“ Keine der drei Optionen sucht im Internet. Darunter steht dauerhaft,
kleiner, was an welchen Anbieter geht (Datenschutz; nach dem dritten Live-Test nicht mehr hinter einem Info-Knopf):
„An Anthropic gesendet: Karte und Frage.“ / „… Karte, Frage und bis zu 5 passende Stellen. Gesucht wird auf dem Gerät.“ / „… Karte,
Frage und die ganze Unterlage, mit jeder Frage.“ Bei Decks mit Unterlage ersetzt das den bisherigen
Datenschutzhinweis. „Ganze
Unterlage“ öffnet den Kosten-Dialog; Abbrechen lässt das vorige Segment gewählt, Zustimmungsregeln unverändert; fällt
die Zustimmung weg (Anbieter, Modell, Umfang), springt die Auswahl auf das vorige Segment zurück und der Dialog kommt
vor dem Senden erneut. Symbol über dem Namen, damit drei Namen in eine Zeile passen; ab Schriftgröße 1,5 nur Symbole
(Name bleibt Inhaltsbeschreibung), Zielgröße ≥ 48 dp. TalkBack liest eine Optionsgruppe („Passende Stellen,
ausgewählt, 2 von 3“). Ohne Unterlage keine Auswahl: Der Hinweis „Keine Unterlage – im Deck-Menü hinzufügen“ steht nur
im leeren Chat unter dem Datenschutzhinweis (einmal sichtbar, belegt im laufenden Chat keinen Platz). Das Chat-Menü
enthält nur noch „Verlauf löschen“. Screenshots: `chat_document`, `chat_whole_document`,
`chat_document_scope_large_font` (Schriftgröße 2).

**Letzte Frage bearbeiten:** Nur die letzte gespeicherte Frage hat einen Stift-Knopf vor ihrer Blase („Letzte Frage
bearbeiten“, 48 dp; kein langes Drücken, damit TalkBack ihn direkt findet), solange keine Antwort läuft oder
aussteht. Er legt die Frage ins Eingabefeld; über dem Feld steht „Frage bearbeiten – Die alte Antwort wird beim
Senden ersetzt.“ mit „Abbrechen“ (stellt den vorherigen Inhalt des Felds wieder her, löscht nichts). Beim Senden
gelten die gewählte Auswahl und die Zustimmungsregeln; erst unmittelbar vor der Anfrage entfernt
`ChatRepository.removeLastExchange` Frage und Antwort (mit `passageRefs`) in einer Transaktion, nur wenn der Chat noch
genau mit dieser Frage und einer Antwort endet. Muss erst die Zustimmung zur ganzen Unterlage erneuert werden oder
schlägt das Entfernen fehl, wird nichts gesendet und nichts gelöscht; die Frage bleibt im Feld, das Bearbeiten läuft
weiter (bei einem Fehler mit Hinweis „Die alte Frage konnte nicht ersetzt werden.“). Keine Rückfrage: Bearbeiten ist
ausdrücklich, und die alte Antwort verschwindet erst beim Senden. Schlägt danach die neue Antwort fehl, ist die alte
weg (wie bei jeder fehlgeschlagenen Frage bleiben Frage und Fehler sichtbar, „Erneut versuchen“ geht). Screenshot:
`chat_edit`.

**Abweichungen vom Konzept:**

- Seitenzahl-Heuristik erkennt auch Zahlen neben dem Kolumnentitel („22 Sanitätsausbildung A“), wie sie
  `getTextContents()` bei San A liefert; aus der PDF-Extraktion getrennte „fi“/„fl“-Ligaturen werden zusammengefügt.
- Das Attribut `seite` trägt die ganze Fundstelle („S. 32“, „PDF-S. 5“, „Abschnitt 3“), die AI zitiert sie wörtlich.
- Limits zählen Zeichen, nicht Bytes. Kartentext hilft nur beim Ranking längerer Fragen, nicht beim Filtern.
- `PassageRef` speichert zusätzlich Dokumentname und einen Auszug (≤ 160 Zeichen), damit „Verwendete Stellen“ ohne
  Nachladen aufklappt. Antworten mit ganzer Unterlage speichern je Dokument eine Referenz „ganze Unterlage“.
- Golden-Set-Test liest die San-A-PDF zur Testzeit mit `pdftotext`, kein Text im Repo oder in der App. Seit das Repo
  öffentlich ist (2026-12-23), ist auch die PDF nicht mehr in Git (Urheberrecht der DLRG): Sie liegt nur lokal beim
  Maintainer, ohne sie oder ohne pdftotext wird der Test übersprungen. Das Suchqualitäts-Gate läuft damit **nur auf
  dem Rechner des Maintainers**, nicht auf CI (CI installiert kein poppler-utils mehr). Gleiches gilt für den
  Gerätetest `SanAHandbookOnDeviceTest`.
- Beim Import „Ersetzen“ bleiben die Unterlagen des Decks erhalten.
- Der Suchindex bleibt im Speicher (ein Deck), bis ein anderes Deck gesucht oder der Chat geschlossen wird
  (`DocumentSearch.release`).
- Kein Screenshot des Unterlagen-Dialogs und des Kosten-Dialogs (eigene Fenster, Roborazzi erfasst sie nicht);
  abgedeckt durch Compose-Tests.

**8.6 Synonyme (2026-12-23, Review-Runde am selben Tag):** `SearchSynonyms` mit der Liste
`core/domain/src/main/resources/de/vikueb/dlrglernen/domain/document/synonyms.txt` (32 Gruppen; Format im Dateikopf:
eine Gruppe je Zeile, Komma-getrennt, Wort der Unterlage zuerst; Wörter nach `<-` nur in eine Richtung, für
Unterbegriffe wie „Wespenstich“ → „Insektenstich“ oder „Epilepsie“ → „Krampfanfall“). Nur die Anfrage wird erweitert,
der Index bleibt gleich.

- Abgleich: Wörter werden in ihre gestemmten Teile zerlegt (Stoppwörter bleiben), so trifft „HWS Stützkragen“ auch
  „HWS-Stützkragen“ und „Mund zu Mund Beatmung“ „Mund-zu-Mund-Beatmung“. Ein Listenwort muss ganze Wörter der Frage
  treffen: Der Teil eines Kompositums löst keine Gruppe aus („Kreislauf“ in „Herz-Kreislauf-Stillstand“ nicht).
- Ergänzt wird ein Bindestrich-Wort nur als Ganzes („herzlungenwiederbelebung“), nie mit seinen Teilen („herz“,
  „lung“), damit allgemeine Teile nicht über Treffer entscheiden. Mehrwortbegriffe („Rettungsgriff nach Rautek“)
  ergänzen ihre Wörter.
- Je Gruppe höchstens 4 Wörter, je Anfrage höchstens 8 ergänzte Begriffe zusätzlich zu den eigenen (die eigenen behalten
  ihre 32 Plätze, ergänzte verdrängen also nie Begriffe von Frage oder Karte). Ergänzte Begriffe wiegen 0,5 des
  Ausgangsworts: das kleinste Gewicht, mit dem ein Synonym der Frage über einen Treffer entscheiden kann.
- Liste nach medizinischer Durchsicht nur mit eindeutigen Wörtern: ohne „Ohnmacht“, „Infarkt“, „Herzanfall“, „Bolus“,
  „Badeunfall“, „Frostbeule“, „Hypo“, „Glukose“, „Rachentubus“, allgemeinen „Rettungsgriff“, „NTP-Lage“, „AF“ (auch
  Vorhofflimmern), „NA“ (auch „na“); Notarzt eigene Gruppe. Englische ABCDE-Gruppen (Airway …) entfernt: Keine Frage
  des Golden Sets nutzt sie, und sie belegen nur Plätze.

Golden Set (richtige Seite unter den ersten 4) vor 8.6 → nach der Review-Runde: abgestimmt 97 % (36/37) → 97 %
(36/37); zurückgehalten 71 % (5/7) → 86 % (6/7); Synonym-Fragen (`SYNONYM_REGRESSION`, 11 Fragen in anderen Worten als
die Unterlage, vor der Liste geschrieben, Seiten am Handbuch geprüft) 27 % (3/11) → 82 % (9/11). Gewicht: 0,4 bringt
71 % / 97 % / 73 %, 0,7 dasselbe wie 0,5, 1,0 eine Synonym-Frage mehr (91 %), würde Synonyme aber wie die eigenen Wörter
der Frage gewichten. Ehrlichkeit: Die Synonym-Fragen sind eine Regressionsprüfung, kein unabhängiges Maß (Liste und
Fragen mit derselben Kenntnis der Unterlage). Das zurückgehaltene Set ist teilweise verbraucht: „Rautekgriff“ steht in
der Liste (mit der Wortwahl der Unterlage, „Rettungsgriff nach Rautek“), „Insektenstich“ ist Ziel einer Gruppe.
Fehlgriffe nachher: „Stroke“ (S. 50, „Symptome“ zieht woandershin), „Hypothermie“ (S. 73, findet die Nachbarseiten).

**Offen:** Live-Test mit echten Schlüsseln beider Anbieter; Geräte unter Android 15 nur per
Unit-Test (Hinweis) geprüft.

## 9. Unterlage im Chat hinzufügen (F.19, 2026-12-24)

Bisher musste man ohne Unterlage zurück zur Deck-Liste (⋮ → „Unterlage hinzufügen“). Mehrere Unterlagen je Deck gibt
es schon (höchstens 5, `DocumentLimits.maxDocuments`); „Passende Stellen“ sucht über alle, „Ganze Unterlage“ schickt
alle. Das Datenmodell bleibt daher unverändert.

- **Ohne Unterlage:** Die Auswahl „Nur Karte / Passende Stellen / Ganze Unterlage“ ist immer sichtbar. Darunter steht
  „Keine Unterlage hinterlegt“ mit dem Knopf „Unterlage hinzufügen“ (ersetzt „Keine Unterlage – im Deck-Menü
  hinzufügen“). Wer „Passende Stellen“ oder „Ganze Unterlage“ wählt, bekommt einen Dialog „Keine Unterlage hinterlegt“
  mit „Unterlage hinzufügen“ / „Abbrechen“ statt einer Sackgasse. Danach wählt man die Option erneut (bewusst nicht
  automatisch: bei abgebrochener Dateiauswahl bliebe sonst ein alter Wunsch hängen).
- **Mit Unterlage:** Im Menü oben rechts (⋮) steht „Weitere Unterlage hinzufügen“ (das Menü erscheint jetzt auch ohne
  Verlauf; seit F.21 „Unterlagen verwalten“, siehe §10).
- **Ablauf:** derselbe wie im Deck-Menü: Android-Dateiauswahl (`rememberDocumentAttachPicker`, PDF/TXT/MD), dann
  `DeckDocuments.add` für das Deck der Karte (Lesen mit Grenzen, PDF-Text erst ab Android 15). Während des Lesens zeigt
  die Leiste „Unterlage wird hinzugefügt …“ mit Fortschrittsbalken; das Ergebnis kommt als Snackbar mit den Texten der
  Deck-Liste (`deckMessageText`). Der Entwurf im Eingabefeld bleibt (er liegt im ViewModel), die Auswahl erscheint
  sofort, weil der Chat die Unterlagen des Decks beobachtet. Nichts wird dabei gesendet.

## 10. Unterlagen verwalten (F.21, 2026-12-24)

Ersetzt im Deck-Menü „Unterlage hinzufügen“ und „Unterlagen entfernen“ (bisher ein Dialog) durch einen Eintrag
„Unterlagen verwalten“, der einen eigenen Bildschirm (`DeckDocumentsRoute(deckId)`) öffnet:

- **Liste:** alle Unterlagen des Decks mit Name, Art und Umfang („PDF · 12 Seiten“ bzw. „Text · 3.456 Zeichen“) und
  Datum des Hinzufügens (`SourceDocumentInfo.createdAt`, gibt es schon – keine neue Spalte, keine Migration). Jede
  mit „Entfernen“ und der bisherigen Rückfrage.
- **Hinzufügen:** derselbe Ablauf (`rememberDocumentAttachPicker`, `DeckDocuments.add`) mit Fortschritt und
  Ergebnis-Snackbar. Bei 5 Unterlagen steht statt des Knopfs „Höchstens 5 Unterlagen je Deck. Entferne eine, um eine
  andere hinzuzufügen.“
- **Leer:** erklärt, wofür Unterlagen da sind (Chat: „Passende Stellen“, „Ganze Unterlage“; bleiben auf dem Gerät),
  mit „Unterlage hinzufügen“.
- **Chat:** ⋮ „Weitere Unterlage hinzufügen“ wird „Unterlagen verwalten“ und öffnet denselben Bildschirm; zurück im
  Chat sind Verlauf, Auswahl und Entwurf unverändert (der Chat bleibt im Back-Stack). Der Hinweis „Unterlage
  hinzufügen“ ohne Unterlage bleibt.
- Die Deck-Liste verliert dafür Dialog, Fortschrittsleiste und Aktionen zum Hinzufügen/Entfernen (`DecksViewModel`).
