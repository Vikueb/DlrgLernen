# Lernoptionen: Trotzdem üben, Nur Multiple Choice, Prüfungssimulation

Gilt für TODO F.7, F.8 und F.11 (Feedback aus dem Live-Test 12/2026). Ergänzt `phase3-ui.md` (Deck-Übersicht,
Lernmodus); alle dort genannten Grundsätze (Material 3, untrusted Plain Text, 48-dp-Ziele, Schriftgröße 200 %,
Inhalt max. 600 dp) gelten weiter.

## Entscheidungen

- **Nichts davon ändert den Lernplan.** „Trotzdem üben“ und die Prüfungssimulation speichern weder `Review` noch
  `ReviewLog` und verschieben keine Fälligkeit. Sie sind **flüchtig**: kein neues Datenbankfeld, keine Migration.
- **Statistik:** Üben und Prüfungen zählen dort nicht (weder Karten noch Serie). Begründung: Die Statistik zeigt
  den Lernplan (FSRS); getrennt zählen hieße speichern, und der Nutzen ist gering.
- **Nur Multiple Choice** ist ein Filter für das reguläre Lernen und für das Üben. Im regulären Lernen werden dann
  nur die MC-Karten geplant (gleiche Tageslimits, gleiche FSRS-Bewertung); die Planung dieser Karten bleibt also
  korrekt, die übrigen Karten bleiben einfach fällig. Der Schalter ist nicht gespeichert (gilt bis zum Schließen der
  Lernoptionen). Beim Lernen steht „Nur Multiple Choice“ unter dem Deck-Titel; am Ende zusätzlich „Andere Karten sind
  noch fällig.“, wenn ohne Filter jetzt noch etwas zu lernen wäre.
- **Prüfungssimulation:** zufällige MC-Karten (aktive Karten des Decks), ohne Sofort-Rückmeldung, Auswertung erst
  nach „Abgeben“, immer mit Bestanden/Nicht bestanden gegen die in den Lernoptionen gewählte Bestehensgrenze
  (Vorbelegung: zuletzt für dieses Deck genutzt, sonst `deck.passPercent` aus der Deck-Datei, sonst 90 %; siehe
  `docs/deck-format.md`). Kein Timer.
  Eine MC-Frage mit mehreren richtigen Antworten zählt nur als richtig, wenn **genau** die richtigen Antworten
  gewählt sind; unbeantwortete Fragen zählen als falsch. Beides steht in der Oberfläche.

## Einstieg: Deck-Karte und Lernoptionen

Deck-Karte (Aktionen rechtsbündig, umbrechend als `FlowRow`, damit sie bei 200 % Schrift nicht abgeschnitten werden;
„Trotzdem üben“ rutscht schon bei 100 % in eine zweite Zeile, das ist gewollt):

| Knopf | Wann | Wirkung |
|---|---|---|
| `TextButton` „Karten“ | wie bisher | Kartenbrowser |
| `TextButton` „Lernoptionen“ | Deck hat Karten | öffnet das Sheet „Lernoptionen“ |
| `Button` „Lernen“ | etwas fällig/neu | reguläres Lernen (alle Karten) |
| `FilledTonalButton` „Trotzdem üben“ | Deck hat Karten, nichts fällig | Üben (alle Karten) |

Sheet „Lernoptionen“ (`ModalBottomSheet`, Inhalt scrollt; der Inhalt ist als `DeckOptionsContent` eigenständig, damit
Tests und Screenshots ihn ohne Sheet-Fenster zeigen):

1. Überschrift „Lernoptionen“ (Heading), darunter der Deck-Titel.
2. `Switch`-Zeile „Nur Multiple Choice (125)“ (ganze Zeile `toggleable`, Rolle Switch). Nur sichtbar, wenn das
   Deck MC-Karten **und** andere Karten hat. Gilt für 3. und 4.
3. `Button` „Lernen“ (volle Breite), darunter „12 fällig · 5 neu“ bzw. „Für heute erledigt“; die Zahlen folgen dem
   Filter. Deaktiviert, wenn nichts fällig ist.
4. `FilledTonalButton` „Trotzdem üben“, darunter „Übungsmodus – zählt nicht für den Lernplan“.
5. Trenner, Überschrift „Prüfungssimulation“, Text „Zufällige Multiple-Choice-Fragen ohne Rückmeldung, Auswertung
   am Ende. Zählt nicht für den Lernplan.“ Darunter „Anzahl Fragen (verfügbar: 125)“ als
   `SingleChoiceSegmentedButtonRow` (Rolle RadioButton, nicht Checkbox wie bei Filter-Chips): 20 · 30 · 50 · „Alle“;
   nur Größen kleiner als die Zahl der MC-Karten, „Alle“ immer (die Zahl steht in der Beschriftung, damit „Alle“ in
   das Segment passt). Darunter das Feld „Eigene Anzahl“ (nur Ziffern, Zahlentastatur, Hinweis „1 bis 125“):
   eine eigene Zahl hebt die Auswahl der Segmente auf, ein Segment leert das Feld. Dann „Bestehensgrenze in %“
   (1–100, Tastatur-Aktion „Fertig“). Ungültige Eingaben stehen als Fehlertext unter dem Feld (auch als
   Fehler-Semantik für TalkBack) und sperren „Prüfung starten“ (`OutlinedButton`).
   Vorbelegung je Deck: die Werte der letzten gestarteten Prüfung dieses Decks (Tabelle `exam_settings`, Room v7,
   gelöscht mit dem Deck), sonst 20 Fragen (bzw. „Alle“ bei höchstens 20 MC-Karten) und `deck.passPercent` bzw.
   90 %. Gespeichert wird beim Start einer neuen Prüfung (nicht bei der Wiederherstellung nach Prozesstod). Das
   Sheet scrollt; `ModalBottomSheet` rückt seinen Inhalt standardmäßig um `safeDrawing` (inklusive Tastatur) ein.
   Ohne MC-Karten stattdessen „Dieses Deck hat keine Multiple-Choice-Fragen.“
6. Während die Zahlen geladen werden: Fortschrittsbalken; Fehler: „Lernoptionen konnten nicht geladen werden“.

Die Zahlen berechnet `studyOptions(...)` in `:core:domain` aus den Karten des Decks mit derselben Planung wie das
Lernen (`countStudyCards`), einmal für alle Karten und einmal nur für MC-Karten.

## Trotzdem üben (`PracticeRoute`)

- **Reihenfolge** (`practiceOrder`, `:core:domain`): zuerst Karten in Lernschritten (Phase LEARNING oder
  RELEARNING), dann Karten mit Fehlern (`lapses > 0`), dann übrige gesehene Karten – jeweils nach Fälligkeit
  (früheste zuerst); zuletzt neue Karten in Deck-Reihenfolge. Archivierte Karten nie.
- **Runden** (`PracticeSession`): 20 Karten je Runde. Eine nicht gewusste Karte kommt in derselben Runde **einmal**
  wieder (drei Karten später bzw. am Ende); beim zweiten Fehler nicht noch einmal, und auch nicht, wenn sie die letzte Karte
  der Runde war (sie käme sofort wieder). Ende der Runde: „Runde geschafft“,
  „15 von 20 auf Anhieb gewusst“, „Weiter üben“ (nächste 20 der Reihenfolge, nur wenn noch Karten übrig sind),
  „Zurück zur Übersicht“.
- **Bildschirm:** wie der Lernmodus (dieselbe Kartendarstellung, Hinweise, Quelle, Chat), oben unter dem
  Fortschritt ein Banner (`secondaryContainer`, Icon Info) „Übungsmodus – zählt nicht für den Lernplan“.
  Fortschritt „Karte 3 von 20“. Unten statt der Bewertung:
  - Frage-Antwort: vor dem Umdrehen „Antwort zeigen“, danach „Nicht gewusst“ (`OutlinedButton`) und „Gewusst“
    (`Button`), nebeneinander, bei Schriftgröße ≥ 1,5 untereinander.
  - Multiple Choice: „Prüfen“ wie gehabt; nach falscher Auswahl nur „Weiter“ (nicht gewusst), nach richtiger
    dieselben zwei Knöpfe (nur geraten = „Nicht gewusst“).
  - Wischen und „Rückgängig“ wie im Lernmodus (F.28, `f28-swipe-to-answer.md`).
- „Falsche Antworten üben“ aus der Prüfung startet das Üben mit genau diesen Karten (Reihenfolge der Prüfung), über
  eine eigene Route `PracticeCardsRoute(deckId, cardIds)`; `PracticeRoute(deckId, multipleChoiceOnly)` übt das Deck.
- Der Übungsstand lebt im ViewModel (übersteht Drehen), nicht den Prozesstod – es geht nichts verloren.

## Prüfungssimulation (`ExamRoute`)

- **Ziehen** (`sampleExam`, injizierbares `Random`): die gewählte Zahl zufälliger aktiver MC-Karten, höchstens alle.
- **Frage-Bildschirm:** TopAppBar „Prüfung“ + Deck-Titel und Aktion „Abgeben“ (auf jeder Frage außer der letzten),
  Fortschritt „Frage 3 von 30“, dieselbe MC-Darstellung wie im Lernmodus, aber nie aufgelöst. Bei mehreren
  richtigen Antworten steht über den Optionen „Mehrere Antworten sind richtig. Es zählt nur, wenn genau die richtigen
  gewählt sind.“ Unten „Vorherige Frage“ (`OutlinedButton`, auf Frage 1 deaktiviert; nicht „Zurück“, das ist der
  Pfeil oben) und „Weiter“ bzw. auf der letzten Frage „Abgeben“.
- **Abgeben** fragt nach (aus der TopAppBar wie unten): „Prüfung abgeben?“ / „Danach kannst du nichts mehr ändern.“ plus ggf. „2 Fragen sind
  unbeantwortet und zählen als falsch.“
- **Zurück** (Systemgeste oder Pfeil) während der Prüfung fragt: „Prüfung abbrechen?“ / „Deine Antworten gehen
  verloren.“ – „Prüfung beenden“ (Fehlerfarbe) / „Weiter prüfen“. Auf dem Ergebnis geht Zurück direkt.
- **Bestehensgrenze:** ganz oben ein `Banner` – bestanden: `secondaryContainer`, Icon
  Haken, „Bestanden“; nicht bestanden: `errorContainer`, Icon Kreuz, „Nicht bestanden“ (dieselbe Farbbedeutung wie
  „Richtig“/„Falsch“ bei den Optionen) – darunter „Bestehensgrenze: 70 %“. Aussage steht als Text, nicht nur in Farbe
  und Icon; das Banner ist ein zusammengefasster Überschrift-Knoten und bekommt statt der Punktzahl den Fokus
  („Bestanden, Bestehensgrenze: 70 %“). Bestanden heißt `richtig × 100 ≥ Grenze × Fragen` (exakt, nicht die
  gerundete Prozentzahl: 69,5 % wird als „70 %“ angezeigt, besteht eine 70-%-Grenze aber nicht). Screenshots `exam_result_passed`, `exam_result_failed`.
- **Ergebnis:** Überschrift „24 von 30 richtig (80 %)“ (Prozent kaufmännisch gerundet; bekommt nach dem Abgeben
  den Fokus, TalkBack liest sie vor), „Zählt nicht für den
  Lernplan.“, `Button` „Falsche Antworten üben (6)“ (nur wenn es falsche gibt), dann „Falsche Antworten“ als
  Liste (Reihenfolge der Prüfung): je Frage die Frage (als Überschrift) mit markierten Optionen wie im Lernmodus nach
  „Prüfen“ (richtige Antworten, eigene falsche Wahl, Erklärung; ohne die Zeile „Nicht ganz richtig“) bzw. „Nicht beantwortet“, darunter Hinweise (`ContentFlagBanners`) und Quelle.
  Alles richtig: „Alles richtig beantwortet.“ Am Ende „Zurück zur Übersicht“.
- **Zustand übersteht Drehen und Prozesstod:** gezogene Karten-IDs, Antworten, die ID der aktuellen Frage und
  „abgegeben“ liegen im `SavedStateHandle`; nach dem Neustart werden die Karten per ID neu geladen. Eine inzwischen
  gelöschte Karte fällt heraus, die aktuelle Frage bleibt dieselbe; gespeicherte Auswahlen, deren Option es nicht mehr
  gibt, fallen weg. Sind alle Karten weg: „Die Fragen dieser Prüfung gibt es nicht mehr.“
- Eine Route mit 0 oder weniger Fragen fragt eine Frage.

## Gemeinsame Teile

- Regeln einer MC-Frage (`hasSeveralAnswers`, `isAnsweredBy`, `toggle`) gehören zu `MultipleChoice` in `:core:domain`.
- Fortschritt (`LabeledProgress`): der Balken zeigt die vor der aktuellen Karte erledigten Karten (die erste beginnt
  leer), in Lernen, Üben und Prüfung gleich. Laden/Deck fehlt/Ladefehler: `SessionStatusView`.

## Barrierefreiheit

- Banner und Ergebnis-Überschrift sind Text, nicht nur Farbe; Überschriften mit `heading()`.
- Die Ergebniszeile einer MC-Frage im Lernen/Üben bleibt Live-Region; in der Ergebnisliste der Prüfung fehlt sie
  (`showVerdict = false`), die Fragen sind dort Überschriften.
- Alle Knöpfe ≥ 48 dp, Fragenzahl als Segmente mit Rolle RadioButton, Switch-Zeile als eine Einheit.
