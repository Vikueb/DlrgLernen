# Phase 3 – Lern-UI: Design-Spezifikation

Gilt für TODO 3.1–3.5. Ziel: ohne Raten umsetzbar und mit Compose-UI-Tests (Robolectric,
`junit4.v2.createComposeRule`) prüfbar. Alle UI-Texte in `strings.xml`/`plurals.xml` (Deutsch, Anrede „du“);
die Ressourcennamen unten sind verbindlich, damit Tests und Code dieselben Schlüssel nutzen.

Grundsätze: Material 3, keine Custom-Komponenten, wo M3 eine passende hat. Keine Animation ist Pflicht für die
Funktion. Alle Karteninhalte, Hinweise und Quellen sind **untrusted Plain Text**: `Text(...)` ohne Markdown,
ohne `AnnotatedString`-Links, ohne Autolink/Linkify.

---

## 1. Design-System (3.1)

### 1.1 Farben

**Entscheidung: keine Dynamic Color.** Begründung: Markenerkennung (DLRG-Rot/Gelb/Blau) und die unten
geprüften Kontraste wären mit Wallpaper-Farben nicht garantiert; außerdem tragen Container-Farben
Bedeutung (Gelb = wichtiger Hinweis). Hell/Dunkel folgt dem System (`isSystemInDarkTheme()`), kein In-App-Schalter
in Phase 3.

Die bisherigen Werte in `Theme.kt` werden ersetzt (der alte Dunkel-Primary `#FF8A80` erreicht nur 2,28:1 gegen
Weiß als Fläche und passt nicht zum Rollenmodell; Gelb `#FFED00` als `tertiary`-Textfarbe hätte 1,21:1 auf Weiß).
Nicht aufgeführte Rollen: M3-Defaults von `lightColorScheme()`/`darkColorScheme()`.

| Rolle | Hell | Dunkel |
|---|---|---|
| primary / onPrimary | `#C8000F` (DLRG-Rot, abgedunkelt) / `#FFFFFF` | `#FFB4AB` / `#690005` |
| primaryContainer / onPrimaryContainer | `#FFDAD6` / `#410002` | `#93000A` / `#FFDAD6` |
| secondary / onSecondary | `#003F8A` (DLRG-Blau) / `#FFFFFF` | `#ADC6FF` / `#002E69` |
| secondaryContainer / onSecondaryContainer | `#D8E2FF` / `#001A41` | `#004494` / `#D8E2FF` |
| tertiary / onTertiary | `#685F00` / `#FFFFFF` | `#E6D300` / `#363100` |
| tertiaryContainer / onTertiaryContainer | `#FFED00` (DLRG-Gelb) / `#1F1C00` | `#4F4800` / `#FFED00` |
| error / onError | `#BA1A1A` / `#FFFFFF` | `#FFB4AB` / `#690005` |
| errorContainer / onErrorContainer | `#FFDAD6` / `#410002` | `#93000A` / `#FFDAD6` |
| surface (= background) / onSurface | `#FFFBFF` / `#201A19` | `#201A19` / `#EDE0DE` |
| surfaceContainer | `#F7ECEA` | `#2D2625` |
| onSurfaceVariant | `#534341` | `#D8C2BF` |
| outline | `#857371` | `#A08C8A` |

**Kontraste (WCAG 2.1, berechnet nach relativer Luminanz):**

| Paar | Hell | Dunkel | Anforderung |
|---|---|---|---|
| primary ↔ onPrimary | 6,06 | 7,72 | ≥ 4,5 ✔ |
| primary (Text/Icon) ↔ surface | 5,92 | 10,11 | ≥ 4,5 ✔ |
| primary (Textknopf) ↔ surfaceContainer / secondaryContainer / primaryContainer / tertiaryContainer | 5,24 / 4,69 / 4,69 / 5,01 | – | ≥ 4,5 ✔ |
| primaryContainer ↔ on… | 13,26 | 7,24 | ✔ |
| secondary ↔ onSecondary | 10,11 | 7,71 | ✔ |
| secondaryContainer ↔ on… (INFO-Banner) | 13,27 | 7,20 | ✔ |
| tertiary ↔ onTertiary | 6,51 | 8,57 | ✔ |
| tertiaryContainer ↔ on… (WARNING-Banner) | 14,18 | 7,69 | ✔ |
| error ↔ onError | 6,46 | 7,72 | ✔ |
| errorContainer ↔ on… | 13,26 | 7,24 | ✔ |
| surface ↔ onSurface | 16,75 | 13,34 | ✔ |
| surface ↔ onSurfaceVariant | 9,12 | 10,13 | ✔ |
| surfaceContainer ↔ onSurfaceVariant | 8,07 | 8,75 | ✔ |
| outline ↔ surface (nur Nicht-Text: Ränder, Chart-Achsen) | 4,37 | 5,41 | ≥ 3 ✔ |

Das Logo-Rot `#E30613` erreicht als Textfarbe auf `surfaceContainer` (Deck-Karten) nur 4,22:1 und auf
`secondaryContainer` (Banner) 3,78:1 (gefunden vom ATF-Check, F.15); hell ist `primary` deshalb `#C8000F`, das
hellste DLRG-Rot mit ≥ 4,5:1 auf allen hellen Containern. Das App-Symbol bleibt `#E30613`.

Regel: Text nur in `on*`-Rollen auf der passenden Fläche bzw. `primary`/`onSurface`/`onSurfaceVariant` auf
`surface*`. `tertiary`-Gelb (`#FFED00`) nie als Text- oder Iconfarbe auf hellem Grund.

**Bedeutungsfarben (immer zusätzlich Icon + Text, nie nur Farbe):**
- INFO-Hinweis: `secondaryContainer` + Icon „Info“.
- WARNING-Hinweis: `tertiaryContainer` (Gelb) + Icon „Warning“.
- Fehler: `errorContainer` + Icon „Error“.
- MC richtig/falsch: Icon (Häkchen/Kreuz) + Textlabel, Farbe nur unterstützend (richtig: `secondaryContainer`,
  falsch: `errorContainer`).

### 1.2 Typografie

M3-Standard-Typeskala (`Typography()`), Systemschrift, keine eigene Font-Datei. Alle Größen in `sp`.
Verwendung:

| Stil | Einsatz |
|---|---|
| `titleLarge` | TopAppBar-Titel, Kartenfrage (Lernmodus, Detail) |
| `titleMedium` | Deck-Titel in DeckCard, Abschnittsüberschriften, Banner-Titel |
| `bodyLarge` | Antwort, MC-Optionen, Erklärung |
| `bodyMedium` | Deck-Beschreibung, Listen-Supporting-Text, Hinweistext |
| `bodySmall` | Quelle, Disclaimer |
| `labelLarge` | Buttons (M3-Default) |
| `labelMedium` | Rating-Intervall, Chip-Labels, Karte „Frage“-Label auf Antwortseite |
| `displaySmall` | große Zahlen in der Statistik (heute, Streak) |

Keine festen Höhen für Textcontainer; Texte umbrechen statt abschneiden. Ausnahmen mit `maxLines` + Ellipsis:
Deck-Titel (2), Deck-Beschreibung (2), Frage in Kartenliste (3).

### 1.3 Abstände, Layout, Formen

Spacing-Tokens (`object Spacing` in `ui/theme`): `xs = 4.dp`, `s = 8.dp`, `m = 12.dp`, `l = 16.dp`, `xl = 24.dp`,
`xxl = 32.dp`.
- Bildschirmrand horizontal `l`; Abstand zwischen Listenelementen `m`; innerhalb von Karten Padding `l`.
- Inhalt max. **600 dp** breit, horizontal zentriert (Tablet/Querformat).
- Edge-to-edge (`enableEdgeToEdge()`), Insets über `Scaffold`.

Formen: M3-Defaults (`extraSmall 4`, `small 8`, `medium 12`, `large 16`, `extraLarge 28`). DeckCard und Banner
`medium`, FlipCard `large`, Buttons M3-Default.

### 1.4 Icons

Keine `material-icons-extended`-Abhängigkeit. Benötigte Icons als Vector-Drawables (Material Symbols Outlined,
Apache 2.0) in `app/src/main/res/drawable/`: `ic_decks`, `ic_stats`, `ic_settings`, `ic_search`, `ic_info`,
`ic_warning`, `ic_error`, `ic_check`, `ic_close`, `ic_arrow_back`, `ic_chat`, `ic_filter_flag`, `ic_cards`.
Rein dekorative Icons: `contentDescription = null`; bedeutungstragende Icons ohne Begleittext: Beschreibung Pflicht.

### 1.5 Komponenten (`app/.../ui/components/`)

Jede Komponente ist zustandslos (State hoch, Events als Lambdas) und hat eine Preview in Hell/Dunkel.

**DeckCard** (`ElevatedCard`, nicht selbst klickbar – nur die Buttons)
- Zeile 1: Titel (`titleMedium`, 2 Zeilen). Zeile 2: Beschreibung (`bodyMedium`, 2 Zeilen, entfällt wenn leer).
- Status-Zeile (`bodyMedium`), siehe 3.2.
- Fortschritt: `LinearProgressIndicator(progress = seen / cardCount)` + Text `deck_progress`.
- Aktionen rechtsbündig: `TextButton` „Karten“ (→ Browser), `Button` „Lernen“ (→ Lernmodus;
  `enabled = due + new > 0`).
- Semantik: Card ist `semantics(mergeDescendants = false)`; Titel ist `heading()`.

**FlipCard** (Lernmodus, Frage/Antwort)
- `OutlinedCard`, Shape `large`, Mindesthöhe 200 dp, Inhalt scrollt mit dem Screen (kein eigener Scroll).
- Vorderseite: Label „Frage“ (`labelMedium`, `onSurfaceVariant`), Frage (`titleLarge`).
- Rückseite: Label „Frage“ + Frage (`bodyMedium`, `onSurfaceVariant`), `HorizontalDivider`, Label „Antwort“,
  Antwort (`bodyLarge`). Die Frage bleibt also sichtbar.
- Umdrehen: Button „Antwort zeigen“ unter der Karte **und** Tap auf die Karte (`onClickLabel` = „Antwort zeigen“).
  Nach dem Umdrehen ist die Karte nicht mehr klickbar (kein Zurückdrehen).
- Animation: `rotationY` 0→180° über 300 ms (`FastOutSlowInEasing`), Inhaltswechsel bei 90°, Rückseite mit
  `rotationY` gespiegelt. **Reduced Motion**: ist `Settings.Global.ANIMATOR_DURATION_SCALE == 0f`, sofortiger
  Wechsel ohne Rotation. Wert über einen injizierbaren `ReducedMotion`-Provider
  (`CompositionLocal`, Default liest Settings), damit Tests ihn setzen können.
- Nach dem Umdrehen: Fokus/TalkBack-Ansage der Antwort (`liveRegion = Polite` am Antworttext).

**RatingBar**
- Vier `FilledTonalButton` in Reihenfolge Nochmal · Schwer · Gut · Einfach, gleich breit (`weight(1f)`),
  Mindesthöhe 56 dp, zweizeilig: Label (`labelLarge`) + Intervall (`labelMedium`), z. B. „Gut“ / „3 T.“.
- Keine Farbcodierung, keine Vorauswahl.
- Layout: eine Zeile; bei `fontScale ≥ 1.5` **oder** verfügbarer Breite < 360 dp ein 2×2-Raster
  (Nochmal|Schwer / Gut|Einfach).
- `contentDescription` je Button: „Gut, nächste Wiederholung in 3 Tagen“ (Plurals, ausgeschriebene Einheit).
- Während das Speichern läuft: alle vier `enabled = false` (verhindert Doppelbewertung).
- Intervall-Hinweis = `FsrsScheduler.review(...)` für jede Bewertung mit demselben `now`, Differenz
  `due - now`, formatiert mit `formatInterval` (siehe 1.6).

**ContentFlagBanner** (`ContentFlag` → ein Banner je Flag, untereinander, WARNING vor INFO)
- `Surface` (Shape `medium`) in `secondaryContainer` (INFO) bzw. `tertiaryContainer` (WARNING), Padding `m`.
- Kopfzeile: Icon (`ic_info`/`ic_warning`, dekorativ) + Titel (`titleSmall`):

  INFO „Hinweis“, WARNING „Wichtiger Hinweis“ (unabhängig von der Provenienz; Änderung nach dem Live-Test 12/2026:
  die Hinweise in kuratierten Decks sind durch geprüfte Quellen belegt).

- Text: `note` (`bodyMedium`). Falls `reference`: „Quelle: {reference}“ (`bodySmall`).
- Nur bei Provenienz AI **ohne** Quellen-Links zusätzlich (`bodySmall`): „Automatisch erstellt – bitte mit aktuellen
  Leitlinien prüfen.“
- Semantik: `mergeDescendants = true`, damit TalkBack Titel, Text und Quelle als eine Einheit liest.

**SourceReference**: `bodySmall`, `onSurfaceVariant`: „Quelle: {sourceReference}“; nicht klickbar.

**EmptyState / ErrorState / LoadingState** (zentriert, max. 600 dp, Padding `xl`)
- `LoadingState(text)`: `CircularProgressIndicator` + Text darunter; Indikator mit
  `contentDescription` = Text (bzw. nur Text, Indicator dekorativ).
- `EmptyState(title, body, action?)`: Icon (dekorativ, 48 dp), Titel `titleMedium`, Text `bodyMedium`,
  optional `Button`.
- `ErrorState(title, body, action?)`: wie Empty, Icon `ic_error` in `error`-Farbe, Titel-Semantik `heading()`,
  Container mit `liveRegion = Polite`.

**Disclaimer**: `Row(Icon ic_info dekorativ, Text bodySmall onSurfaceVariant)` mit Text `disclaimer`.

### 1.6 Zeitformatierung (reine Funktionen, unit-getestet)

`formatInterval(Duration)` – kurz, für Buttons:

| Bereich | Ausgabe |
|---|---|
| < 1 min | „< 1 min“ |
| < 60 min | „{n} min“ (gerundet, min. 1) |
| < 24 h | „{n} Std.“ (gerundet) |
| < 30 Tage | „{n} T.“ (gerundet) |
| < 365 Tage | „{n} Mon.“ (Tage/30, gerundet) |
| sonst | „{x} J.“ (Tage/365, eine Nachkommastelle, deutsches Komma; „,0“ entfällt) |

`describeInterval(Duration)` – ausgeschrieben für TalkBack, gleiche Grenzen, Plurals:
`interval_minutes` „%d Minute/Minuten“, `interval_hours` „%d Stunde/Stunden“, `interval_days` „%d Tag/Tagen“,
`interval_months` „%d Monat/Monaten“, `interval_years` „%s Jahr/Jahren“; „< 1 min“ → „weniger als einer Minute“.

`formatNextDue(nextDue: Instant?, now, zone)` – für Deck-Liste und Sitzungsende:
- `null` → `next_due_none` „Keine weiteren Karten geplant.“
- < 60 min → „Nächste Karte in {n} min“; < 24 h und gleicher Kalendertag → „Nächste Karte in {n} Std.“;
  nächster Kalendertag → „Nächste Karte morgen“; sonst → „Nächste Karte in {n} Tagen“ (Kalendertage, Plurals).

---

## 2. Navigation

- Single-Activity, Navigation Compose mit **type-safe Routes** (`@Serializable`), IDs als `String`
  (`DeckId.value`/`CardId.value`; beim Lesen wieder validiert):
  - Top-Level: `DecksRoute` (Start), `StatsRoute`, `SettingsRoute` (`data object`s)
  - `StudyRoute(deckId: String)`
  - `CardBrowserRoute(deckId: String)`
  - `CardDetailRoute(deckId: String, cardId: String)`
- **Entscheidung: `NavigationBar` (Bottom Bar)** mit 3 Zielen – Decks (`ic_decks`, „Decks“), Statistik
  (`ic_stats`, „Statistik“), Einstellungen (`ic_settings`, „Einstellungen“). Begründung: 3 gleichrangige Ziele,
  Daumenreichweite, M3-Standard. Ab Breite ≥ 600 dp `NavigationRail` (über
  `NavigationSuiteScaffold` falls ohne Zusatzabhängigkeit verfügbar, sonst eigene `when`-Weiche).
- Bottom Bar nur auf den drei Top-Level-Screens. Lernmodus, Browser und Detail sind Vollbild mit
  `TopAppBar` + Zurück-Pfeil (`contentDescription` „Zurück“).
- Tab-Wechsel: `popUpTo(DecksRoute) { saveState = true }`, `launchSingleTop = true`, `restoreState = true`.
  Erneutes Tippen auf den aktiven Tab: zur Wurzel des Tabs.
- **Zurück-Verhalten**:
  - Statistik/Einstellungen → Decks; Decks → App verlassen.
  - Lernmodus → Decks **ohne Bestätigungsdialog**: jede Bewertung ist sofort gespeichert, eine nicht bewertete
    Karte geht nicht verloren (sie bleibt fällig).
  - Detail → Browser → Decks.
  - Predictive Back: `android:enableOnBackInvokedCallback="true"` im Manifest.

---

## 3. Screens

Jeder Screen hat ein `ViewModel` mit genau einem `StateFlow<…UiState>` (sealed: `Loading`, `Empty`, `Error`,
`Content` bzw. wie unten). Screen-Composables bekommen den State als Parameter (testbar ohne Hilt).

### 3.1 Deck-Übersicht (`DecksRoute`, TODO 3.2)

TopAppBar: „DLRG Lernen“ (`app_name`).

**Daten**: `ObserveDeckOverviews` (Ticker 1×/min, Zeitzone System), `BundledDeckSync.state`,
`KeyLossSignal.losses`. **Benötigte Erweiterung**: `DeckOverview.seenCount` = aktive Karten mit
Review-State (für den Fortschritt); in `countStudyCards`/`ObserveDeckOverviews` per TDD ergänzen.

**Zustände** (Priorität von oben nach unten):

1. Sync `Running` und keine Decks → `LoadingState("Decks werden eingerichtet …")` (`decks_setting_up`).
2. Sync `Failed` und keine Decks → `ErrorState`
   Titel `decks_sync_failed_title` „Decks konnten nicht geladen werden“,
   Text `decks_sync_failed_body` „Die mitgelieferten Lernkarten ließen sich nicht einrichten. Bitte starte die App neu.“
   Keine Aktion (Sync läuft einmal pro Prozess).
3. Sync `Done` und keine Decks → `EmptyState`
   Titel `decks_empty_title` „Noch keine Decks“, Text `decks_empty_body` „Es sind keine Lernkarten vorhanden.“
4. Sonst Content: `LazyColumn` mit
   - (optional) **KeyLoss-Banner** ganz oben (siehe unten),
   - (optional) Sync-Hinweise:
     - `Running` → schmaler unbestimmter `LinearProgressIndicator` unter der TopAppBar,
       `contentDescription` „Decks werden aktualisiert“.
     - `Done` mit `failed` oder `invalidFiles` nicht leer, oder `Failed` → Banner (`errorContainer`, Icon
       `ic_error`): `decks_sync_partial` „Einige mitgelieferte Decks konnten nicht aktualisiert werden. Dein
       Lernfortschritt ist davon nicht betroffen.“ (nicht wegklickbar, verschwindet beim nächsten Start).
   - je nicht leerem Bereich (`DeckCategory`, feste Reihenfolge, „Sonstiges“ zuletzt) eine **Abschnittsüberschrift**
     (`titleSmall`, `primary`, `heading()`) und darunter je Deck eine **DeckCard** (ohne eigenes Bereichs-Label),
   - als letztes Element der **Disclaimer**.

   Ab zwei Bereichen steht über der Liste (scrollt nicht mit) eine horizontal scrollbare Zeile **FilterChips**:
   „Alle“ (`decks_filter_all`) + ein Chip je vorhandenem Bereich, Einfachauswahl (`selectableGroup`), Auswahl per
   `rememberSaveable` (überlebt Rotation). Wird der gewählte Bereich leer, gilt wieder „Alle“.

**DeckCard-Status-Zeile**:
- `due > 0 || new > 0`: `deck_due_new` „{due} fällig · {new} neu“ (Plurals nicht nötig, Zahlen + Adjektiv).
- sonst: „Für heute erledigt“ (`deck_done_today`) + Zeilenumbruch + `formatNextDue(nextDue)`.
- Kartenzahl und Fortschritt: `deck_progress` „{seen} von {cardCount} Karten gelernt“ (Plural über `cardCount`:
  „1 Karte“/„%d Karten“). Bei `cardCount == 0` kein Fortschrittsbalken, Text „Keine Karten“, beide Buttons
  disabled.

**KeyLoss-Banner** (wenn `losses` nicht leer; `errorContainer`, Icon `ic_warning`, Titel `heading()`):
- Titel `key_loss_title` „Daten wurden zurückgesetzt“.
- Bei `DATABASE`: `key_loss_database` „Der Schlüssel deiner verschlüsselten Daten war nicht mehr verfügbar
  (z. B. nach Änderung der Displaysperre oder einer Gerätewiederherstellung). Lernfortschritt und eigene Decks
  wurden deshalb zurückgesetzt; die mitgelieferten Decks sind neu eingerichtet.“
- Bei `KEYSET`: `key_loss_keyset` „Dein gespeicherter API-Schlüssel ließ sich nicht mehr entschlüsseln und wurde
  gelöscht. Du kannst ihn in den Einstellungen neu hinterlegen.“
- Button `TextButton` „Verstanden“ (`key_loss_ack`) → `KeyLossSignal.acknowledge()`; danach verschwindet das
  Banner. Kein automatisches Ausblenden.

**Akzeptanzkriterien**
- [ ] Sync Running + 0 Decks zeigt „Decks werden eingerichtet …“ und keine DeckCard.
- [ ] Sync Failed + 0 Decks zeigt „Decks konnten nicht geladen werden“.
- [ ] Sync Done + 0 Decks zeigt „Noch keine Decks“.
- [ ] Deck mit due=3, new=20, seen=10, cardCount=120 zeigt Titel, „3 fällig · 20 neu“, „10 von 120 Karten gelernt“
      und einen aktivierten „Lernen“-Button; Klick ruft `onStudy(deckId)`.
- [ ] Deck mit due=0, new=0 zeigt „Für heute erledigt“ und den formatierten nächsten Termin; „Lernen“ ist disabled.
- [ ] „Karten“ ruft `onBrowse(deckId)`.
- [ ] Losses = {DATABASE} zeigt Titel + DATABASE-Text, nicht den KEYSET-Text; „Verstanden“ ruft `acknowledge()`.
- [ ] Done mit `failed` nicht leer zeigt den Teil-Fehler-Hinweis zusätzlich zu den Decks.
- [ ] Disclaimer-Text ist nach Scrollen ans Listenende vorhanden.

### 3.2 Lernmodus (`StudyRoute`, TODO 3.3)

Scaffold: TopAppBar (Titel = Deck-Titel, 1 Zeile Ellipsis; Zurück-Pfeil; Aktion „Frage zur Karte“ siehe unten),
direkt darunter `LinearProgressIndicator(progress = reviewed / (reviewed + remaining))` mit
`stateDescription` „{reviewed} von {reviewed + remaining} Karten“. Text rechts in der TopAppBar-Unterzeile
oder unter dem Balken: `study_remaining` „Noch {remaining}“.
Inhalt: `verticalScroll`-Column (max. 600 dp). `bottomBar`: Aktionsbereich (Button „Antwort zeigen“/„Prüfen“
bzw. RatingBar) – immer sichtbar, auch bei 200 % Schrift.

**Sitzungslogik (für die UI relevant)**: Plan per `planStudySession`; nach jeder Bewertung neu planen
(Karten mit Lernschritt ≤ 20 min erscheinen wieder). `reviewed` = Bewertungen dieser Sitzung,
`remaining` = Größe des aktuellen Plans.

**UiState**: `Loading` | `NotFound` | `Studying(card, phase, intervals, reviewed, remaining, hasApiKey)` |
`Finished(reviewed, nextDue)`; `phase` = `Question` | `Answer` (QA) bzw. `Choosing(selected)` |
`Checked(selected)` (MC).

**Frage/Antwort**
1. `Question`: FlipCard Vorderseite; bottomBar: `Button` „Antwort zeigen“ (`study_show_answer`), volle Breite.
2. `Answer`: FlipCard Rückseite; darunter ContentFlagBanner(s), dann SourceReference; bottomBar: RatingBar.

**Multiple Choice**
1. `Choosing`: Frage (`titleLarge`). Bei genau einer richtigen Antwort: `RadioButton`-Zeilen
   (`selectableGroup`, `Modifier.selectable(role = RadioButton)`); bei mehreren: `Checkbox`-Zeilen
   (`toggleable(role = Checkbox)`) und Hinweis `study_mc_multiple` „Mehrere Antworten sind richtig.“
   Ganze Zeile ist Touch-Ziel (≥ 48 dp hoch). bottomBar: `Button` „Prüfen“ (`study_check`), `enabled` ab einer
   Auswahl.
2. `Checked`: Auswahl gesperrt. Jede Option erhält Icon + Label rechts (`labelMedium`):
   - richtig & gewählt: `ic_check`, „Richtig“, Hintergrund `secondaryContainer`
   - richtig & nicht gewählt: `ic_check`, „Richtige Antwort“, Hintergrund `secondaryContainer`
   - falsch & gewählt: `ic_close`, „Falsch“, Hintergrund `errorContainer`
   - falsch & nicht gewählt: unverändert, kein Label.
   Über den Optionen Ergebnis (`titleMedium`, `liveRegion = Polite`): „Richtig beantwortet“
   (`study_mc_correct`) bzw. „Nicht ganz richtig“ (`study_mc_wrong`) – richtig heißt: Auswahl == correctIndices.
   Danach Erklärung (falls vorhanden) mit Label „Erklärung“, ContentFlagBanner(s), SourceReference.
   bottomBar: RatingBar (keine automatische Bewertung).

**Hinweise (ContentFlags)**: erst nach dem Aufdecken (Answer/Checked), da sie sich auf die Lösung beziehen.
Zusätzlich auf der Frageseite, wenn ein WARNING-Flag existiert: kleiner Text mit Icon `ic_warning`
„Zu dieser Karte gibt es einen wichtigen Hinweis.“ (`study_flag_teaser`) unter der Karte.

**„Frage zur Karte“ (Einstieg Phase 4)**
- Phase 3: **nicht angezeigt** (Feature existiert noch nicht; `hasApiKey` ist immer false, Aktion fehlt).
- Phase 4: TopAppBar-`IconButton` `ic_chat`, `contentDescription` „Frage zur Karte“, nur in Answer/Checked.
  Ohne API-Schlüssel sichtbar und aktiv; Tippen öffnet Dialog „API-Schlüssel fehlt“ / „Hinterlege zuerst deinen
  Anthropic-API-Schlüssel in den Einstellungen.“ / „Zu den Einstellungen“ / „Abbrechen“ (statt
  disabled-Button ohne Erklärung).

**Fehler**
- Laden fehlgeschlagen → `ErrorState` „Lernkarten konnten nicht geladen werden“ + Button „Zurück“.
- `NotFound` (Deck gelöscht) → `ErrorState` „Deck nicht gefunden“ + „Zurück“.
- Speichern einer Bewertung fehlgeschlagen → Snackbar „Bewertung konnte nicht gespeichert werden.“ mit Aktion
  „Erneut versuchen“; Karte und Zustand bleiben, RatingBar wieder aktiv.
- Plan beim Öffnen leer → direkt `Finished(reviewed = 0, …)`.

**Sitzungsende** (`Finished`), zentriert:
- Titel `study_finished_title` „Geschafft!“ (`headlineSmall`, `heading()`).
- `reviewed > 0`: „Du hast {n} Karten wiederholt.“ (Plurals); `reviewed == 0`: „Hier gibt es gerade nichts zu
  lernen.“
- `formatNextDue(nextDue)`, z. B. „Nächste Karte in 45 min“.
- `Button` „Zurück zur Übersicht“ → `navigateUp`.

**Akzeptanzkriterien**
- [ ] QA: „Antwort zeigen“ macht die Antwort sichtbar, die Frage bleibt sichtbar, danach sind 4 Bewertungs-Buttons
      da; vorher existiert die Antwort nicht im Semantik-Baum.
- [ ] Tap auf die Karte deckt ebenfalls auf.
- [ ] Buttons zeigen die übergebenen Intervalle („< 1 min“, „10 min“, „3 T.“, „2 Mon.“) und haben die
      ausgeschriebene `contentDescription`.
- [ ] Klick auf „Gut“ ruft `onRate(GOOD)` genau einmal; während `saving` sind alle 4 disabled.
- [ ] MC mit einer richtigen Option zeigt Radio-Rollen, mit mehreren Checkbox-Rollen + Hinweistext.
- [ ] „Prüfen“ ist ohne Auswahl disabled; nach „Prüfen“ zeigt eine falsch gewählte Option „Falsch“ und eine nicht
      gewählte richtige „Richtige Antwort“; Erklärung ist sichtbar; Optionen sind nicht mehr umschaltbar.
- [ ] ContentFlag INFO/AI ohne Links zeigt „Hinweis“ + „Automatisch erstellt …“; WARNING/AUTHOR zeigt „Wichtiger Hinweis“;
      vor dem Aufdecken ist der Hinweistext nicht vorhanden, bei WARNING aber der Teaser.
- [ ] Quelle wird als „Quelle: …“ angezeigt, wenn vorhanden, sonst nicht.
- [ ] Fortschritt: `stateDescription` und „Noch {n}“ entsprechen dem State.
- [ ] Finished zeigt „Geschafft!“, Anzahl und „Nächste Karte in 45 min“ (bei nextDue = now + 45 min).
- [ ] Phase 3: kein Element mit Beschreibung „Frage zur Karte“.
- [ ] Mit ReducedMotion = true wechselt die Karte ohne Animation (Test: nach Klick ohne `mainClock`-Vorschub ist
      die Antwort sichtbar).

### 3.3 Kartenbrowser + Suche (`CardBrowserRoute`, TODO 3.4)

TopAppBar: Titel „Karten“, Untertitel Deck-Titel; Zurück-Pfeil.
Oben (nicht mitscrollend): `OutlinedTextField` mit Icon `ic_search`, Placeholder „Karten durchsuchen“
(`browser_search_hint`), Clear-Button (`contentDescription` „Suche löschen“) wenn nicht leer, IME-Aktion Suche.
Darunter horizontal scrollende `FilterChip`-Reihe:
- „Mit Hinweis“ (`browser_filter_flagged`, Icon `ic_filter_flag`) – Karten mit ≥ 1 ContentFlag.
- je Tag des Decks ein Chip (alphabetisch). Mehrere Tags = ODER; Kombination mit „Mit Hinweis“ und Suche = UND.

**Suche**: 300 ms Debounce, case-insensitiv, Locale-unabhängig (`lowercase(Locale.ROOT)`), Teilstring in Frage,
Antwort, Optionen, Erklärung, Tags. Archivierte Karten erscheinen nie. Eingabe auf 100 Zeichen begrenzt.

**Liste** (`LazyColumn`, `ListItem`, ganze Zeile klickbar → Detail):
- Headline: Frage (3 Zeilen, Ellipsis).
- Supporting: Typ „Frage/Antwort“ bzw. „Multiple Choice“ · Lernstand („Neu“, „Fällig“, „Nächste Wiederholung in
  3 T.“).
- Trailing bei Flags: Icon `ic_warning` (WARNING vorhanden) oder `ic_info`, `contentDescription`
  „Wichtiger Hinweis“ bzw. „Hinweis“.
- Kopfzeile über der Liste: „{n} Karten“ (Plurals, `liveRegion = Polite` damit TalkBack Trefferzahl ansagt).

**Zustände**: Loading → `LoadingState("Karten werden geladen …")`; Fehler → `ErrorState` „Karten konnten nicht
geladen werden“; Deck ohne Karten → `EmptyState` „Keine Karten“; Filter/Suche ohne Treffer → `EmptyState`
„Keine Treffer“ / „Ändere den Suchbegriff oder die Filter.“ / Button „Filter zurücksetzen“.

**Detail** (`CardDetailRoute`, nur lesen):
Frage (`titleLarge`) · bei QA „Antwort“ + Antwort · bei MC alle Optionen, richtige mit `ic_check` + „Richtige
Antwort“ · Erklärung · ContentFlagBanner(s) (sofort sichtbar) · Quelle · Tags als Text „Themen: a, b“ (`bodyMedium`; keine Chips, weil nicht interaktiv) ·
Abschnitt „Lernstand“: „Neu – noch nicht gelernt“ oder „Nächste Wiederholung: 24.12.2026“
(`DateTimeFormatter.ofLocalizedDate(MEDIUM)`, Locale de), „Wiederholungen: {reps}“, „Vergessen: {lapses}“.
Karte nicht gefunden → `ErrorState` „Karte nicht gefunden“ + „Zurück“.

**Akzeptanzkriterien**
- [ ] Suche „atemspende“ findet eine Karte mit „Atemspende“ in der Antwort, nicht eine ohne.
- [ ] Chip „Mit Hinweis“ zeigt nur Karten mit Flags; zweimal tippen hebt den Filter auf (Chip `selected`-State).
- [ ] Zwei Tag-Chips zeigen die Vereinigung, mit Suche die Schnittmenge.
- [ ] Keine Treffer → „Keine Treffer“; „Filter zurücksetzen“ leert Suche und Chips.
- [ ] Trefferzahl-Text entspricht der Listengröße.
- [ ] Karte mit WARNING-Flag hat ein Element mit Beschreibung „Wichtiger Hinweis“.
- [ ] Klick auf eine Zeile ruft `onOpen(cardId)`; Detail zeigt Banner ohne vorheriges Aufdecken.
- [ ] Detail einer MC-Karte markiert genau die richtigen Optionen mit „Richtige Antwort“.

### 3.4 Statistik (`StatsRoute`, TODO 3.5)

Bewusst einfach, alle Werte aus `ReviewRepository.reviewLogs(since = heute − 29 Tage, Mitternacht lokal)` und
`observeSchedules()`; Tagesgrenze lokale Mitternacht (wie `ObserveDeckOverviews`). Berechnung als reine Funktion
in `:core:domain` (`summarizeStats(logs, schedules, studyDays, now, zone)`), unit-getestet. Die Serie kommt nicht aus
dem 30-Tage-Fenster, sondern aus `ReviewRepository.reviewDays(zone)` (alle Tage mit Reviews; SQL liefert die
eindeutigen Viertelstunden, da jeder Zonen-Offset ein Vielfaches von 15 min ist), sonst wäre sie auf 30 Tage begrenzt.

Inhalt (scrollbar, Abschnittstitel als `heading()`):
1. **Heute** – drei Kennzahlen nebeneinander (bei `fontScale ≥ 1.3` untereinander, damit Zahlen und Labels nicht umbrechen), Zahl `displaySmall` + Label:
   „Wiederholt“ (alle Logs heute), „Davon neu“ (`previousPhase == null`), „Gewusst“ (Anteil ≠ AGAIN in %, „–“ ohne
   Logs). Jede Kennzahl `mergeDescendants`, z. B. TalkBack „12 Wiederholt“.
2. **Serie** – „{n} Tage in Folge“ (Plurals; 0 → „Noch keine Serie“). Definition: aufeinanderfolgende Tage mit ≥ 1
   Review, endend heute; hat heute noch keinen Review, endet sie gestern (Serie bleibt sichtbar, Zusatz
   „Lerne heute, um sie fortzusetzen.“).
3. **Verlauf** – `SingleChoiceSegmentedButtonRow` „7 Tage“ | „30 Tage“; Balkendiagramm (Compose `Canvas`, keine
   Chart-Bibliothek): ein Balken je Tag in `secondary` (DLRG-Blau; Rot wirkt wie ein Fehler), Achse `outline`, heute rechts; x-Labels: 7 Tage Wochentag
   („Mo“), 30 Tage nur jedes 7. Datum („14.12.“), ein Label, das das vorige überlappen würde (große Schrift), entfällt; y: Maximalwert als Label. Ganze Grafik ein Semantik-Knoten mit
   `contentDescription`: „Wiederholungen der letzten 7 Tage: Mo 12, Di 0, …“ (30 Tage: „Wiederholungen der letzten
   30 Tage: insgesamt {sum}, höchstens {max} an einem Tag“).
4. **Prognose** – „Fällig in den nächsten 7 Tagen“: Liste mit 7 Zeilen „Heute“, „Morgen“, dann Wochentag + Datum,
   rechts Anzahl (überfällige zählen zu heute; ohne Tageslimit). Liste statt Diagramm (einfacher, zugänglich).

**Zustände**: Loading → `LoadingState`; Fehler → `ErrorState` „Statistik konnte nicht geladen werden“; keine Logs
in 30 Tagen und keine Schedules → `EmptyState` „Noch keine Statistik“ / „Sobald du Karten lernst, siehst du hier
deinen Verlauf.“ / Button „Zu den Decks“.

**Akzeptanzkriterien**
- [ ] Mit 5 Logs heute (2 neu, 1 AGAIN): „5“, „2“, „80 %“.
- [ ] Logs gestern und vorgestern, heute keiner: „2 Tage in Folge“ + Fortsetzungshinweis.
- [ ] 40 Tage ohne Lücke ergeben „40 Tage in Folge“ (nicht 30).
- [ ] Umschalten auf „30 Tage“ ändert die `contentDescription` des Diagramms auf die 30-Tage-Variante.
- [ ] Prognose zeigt 7 Zeilen, beginnend mit „Heute“; eine überfällige Karte zählt zu „Heute“.
- [ ] Keine Daten → „Noch keine Statistik“; Button ruft `onGoToDecks`.
- [ ] Unit-Tests für `summarizeStats` inkl. Tageswechsel um Mitternacht und Sommerzeitumstellung.

### 3.5 Einstellungen (`SettingsRoute`, Platzhalter)

TopAppBar „Einstellungen“. Inhalt:
- Abschnitt „AI-Assistent“: `ListItem` (nicht klickbar) „API-Schlüssel“ / „Kommt in einer der nächsten Versionen.“
- Abschnitt „Darstellung“: Radiogruppe „Design“ mit „Wie im System“ (Standard, „Folgt der Einstellung deines Geräts.“), „Hell“, „Dunkel“; gespeichert in DataStore (`app_settings`), wirkt sofort app-weit (auch Symbole der Systemleisten).
- Abschnitt „Über die App“: „Version“ / `BuildConfig.VERSION_NAME`; Disclaimer-Text vollständig
  (`disclaimer_long`, s. u.).

**Akzeptanzkriterien**
- [ ] Zeigt die drei Abschnittstitel als Überschriften und die Versionsnummer.
- [ ] Langer Disclaimer ist sichtbar.

---

## 4. Medizinischer Disclaimer

- `disclaimer` (kurz): „Ersetzt keine Ausbildung. Im Notfall 112.“
- `disclaimer_long`: „DLRG Lernen ist eine Lernhilfe und ersetzt keine Ausbildung, Prüfung oder ärztliche
  Beratung. Maßgeblich sind die Lehrgangsunterlagen und deine Ausbilder. Im Notfall wähle 112.“
- Platzierung: (1) letztes Element der Deck-Übersicht, (2) Einstellungen → Über die App, (3) Phase 4: fest im
  Kopf des Karten-Chats. Nicht im Lernmodus (lenkt ab), kein Startdialog.
- „112“ ist kein Link (keine Intents aus der UI nötig, siehe Sicherheitskonzept).

---

## 5. Accessibility (gilt für alle Screens)

- **TalkBack**: Bedeutungstragende Icons mit deutscher `contentDescription`; Screen-Titel und Abschnitte
  `semantics { heading() }`; zusammengehörige Inhalte (Kennzahl, Banner, ListItem) `mergeDescendants`;
  Zustandswechsel (Antwort aufgedeckt, MC-Ergebnis, Trefferzahl, Fehler) über `liveRegion = Polite`.
- **Touch-Ziele ≥ 48 × 48 dp** (M3-Default nicht unterschreiten; MC-Zeilen und Chips ganz klickbar;
  `minimumInteractiveComponentSize()` bei eigenen Elementen).
- **Schrift bis 200 %**: keine festen Höhen; alle Inhalte scrollen; RatingBar 2×2 ab `fontScale ≥ 1.5`;
  Kennzahlen untereinander. Preview/Test mit `fontScale = 2f` je Screen.
- **Keine Bedeutung nur über Farbe**: Hinweisschwere über Titeltext + Icon; MC-Ergebnis über Icon + Label;
  Fortschritt zusätzlich als Text.
- **Reduced Motion**: FlipCard ohne Rotation bei Animator-Skala 0; sonst keine bedeutungstragenden Animationen.
- **Kontrast**: nur Farbpaare aus 1.1 verwenden.
- Keine Zeitlimits, kein Auto-Weiter im Lernmodus.

## 6. Querschnittliche Akzeptanzkriterien

- [ ] Jeder Screen hat je einen Test pro Zustand (Loading/Empty/Error/Content), der den genannten Text findet.
- [ ] Jeder Screen-Test läuft zusätzlich mit `fontScale = 2f` und findet die primäre Aktion
      (`performScrollTo()` erlaubt, bottomBar-Aktionen ohne Scrollen).
- [ ] Hell- und Dunkel-Theme verwenden exakt die Werte aus 1.1 (Unit-Test auf `ColorScheme`).
- [ ] Kein UI-Text als Literal im Code (Lint `HardcodedText`/Review).
- [ ] Bottom Bar nur auf Decks/Statistik/Einstellungen; Zurück von Statistik landet auf Decks.

## 7. Bewusst nicht in Phase 3

Kartenbearbeitung, Deck-Löschen/-Import, einstellbare Tageslimits, In-App-Theme-Schalter, Erneut-Versuchen des
Asset-Syncs (bräuchte eine neue API in `BundledDeckSync`), Benachrichtigungen, globale Suche über alle Decks.
