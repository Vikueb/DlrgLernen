# Phase 4 – AI-UI: Design-Spezifikation

Gilt für TODO 4.1, 4.3, 4.4 (4.2 nur, soweit die UI Fehlerarten braucht). Ergänzt `phase3-ui.md`: Farben,
Typografie, Spacing, Komponenten (`Banner`, `ContentFlagBanners`, `SourceLinkButton`, `Disclaimer`, `IconNote`,
`ErrorState`/`EmptyState`/`LoadingState`, `BackTopAppBar`, `contentWidth()`), Accessibility-Regeln (§5) und
querschnittliche Kriterien (§6) gelten unverändert. Ressourcennamen unten sind verbindlich. Anrede „du“.

**Grundsätze.** Der API-Schlüssel erscheint **nie** im Klartext außerhalb des Eingabefelds: nicht im UiState,
nicht in `rememberSaveable`/`SavedStateHandle`, nicht in Logs, nicht in `toString()`. Karteninhalte und
AI-Antworten sind **untrusted**: AI-Text nur über den eingeschränkten Markdown-Renderer (§2.6), Links nur als
`SourceLinkButton` (validierte https-URL, Anzeige nur Host). Neue Icons (Material Symbols Outlined): `ic_chat`,
`ic_send`, `ic_stop`, `ic_key`, `ic_visibility`, `ic_visibility_off`, `ic_expand_more`, `ic_expand_less`, `ic_more_vert`.

## 1. Einstellungen + API-Schlüssel (4.1)

### 1.1 Navigation

- `SettingsScreen` (Top-Level) bleibt Übersicht. Abschnitt „AI-Assistent“ enthält:
  1. `ListItem` „API-Schlüssel“ (klickbar, Chevron) → **`ApiKeyRoute`** (`data object`, Vollbild mit
     `BackTopAppBar`, keine Bottom Bar). Supporting-Text je Zustand: „Nicht hinterlegt“ / „Hinterlegt · sk-ant-…AB12“.
  2. Modellauswahl (§1.4) direkt in der Übersicht.
  3. `ListItem` „Alle Chats löschen“ (§3.2).
- `KeyLoss KEYSET`-Banner (Phase 3) bekommt `TextButton` „Zu den Einstellungen“ (`key_loss_to_settings`) → `ApiKeyRoute`.
- Begründung eigener Screen: `FLAG_SECURE` nur dort (Screenshots der restlichen Einstellungen bleiben möglich),
  Eingabefeld lebt nur so lange wie der Screen.

### 1.2 `ApiKeyScreen` – Aufbau (scrollende Column, max. 600 dp, Padding `l`)

1. **Status-Karte** (`OutlinedCard`, Icon `ic_key` dekorativ), Inhalt je Zustand (§1.3).
2. **Eingabe** (sichtbar wenn kein Schlüssel gespeichert **oder** nach „Ersetzen“):
   - `OutlinedSecureTextField` (M3, `TextFieldState`) mit `state = remember { TextFieldState() }` – **nicht**
     `rememberTextFieldState()` (wäre saveable). Label „API-Schlüssel“, Placeholder „sk-ant-…“.
   - Nie vorbelegt, auch nicht mit dem gespeicherten Schlüssel (der wird nie in die UI geladen).
   - `textObfuscationMode = Hidden` (kein Aufblitzen des letzten Zeichens); Trailing-`IconButton` Anzeigen/Verbergen
     (`ic_visibility`/`ic_visibility_off`, Beschreibung „Schlüssel anzeigen“/„Schlüssel verbergen“), Default verborgen.
   - `KeyboardOptions(keyboardType = Password, autoCorrectEnabled = false, imeAction = Done)`;
     IME-Done = „Prüfen und speichern“.
   - Einfügen: normales Long-Press-Paste; zusätzlich `TextButton` „Einfügen“ unter dem Feld (liest
     `ClipboardManager` einmalig, ersetzt den Feldinhalt). Eingabe wird vor der Prüfung getrimmt
     (Leerzeichen/Zeilenumbrüche aus Copy-Paste).
   - Lokale Formatprüfung (reine Funktion, `:core:domain` oder `:core:security`): beginnt mit `sk-ant-`,
     20–256 Zeichen, nur `[A-Za-z0-9_-]`. Fehlertext unter dem Feld (`isError`, `supportingText`).
   - `Button` „Prüfen und speichern“ (`enabled` wenn Feld nicht leer und nicht `Verifying`).
   - Nach erfolgreichem Speichern: Feld per `clearText()` leeren und ausblenden.
3. **So bekommst du einen Schlüssel** (Abschnittstitel `heading()`): Fließtext + `SourceLinkButton` auf
   `https://console.anthropic.com/settings/keys` (zeigt „console.anthropic.com“; URL als Konstante, über
   `SourceLink` validiert).
4. **Kosten** (`Banner`, `secondaryContainer`, `ic_info`), Text §4.
5. **Datenschutz** (`Banner`, `secondaryContainer`, `ic_info`), Text §4.

`FLAG_SECURE`: `DisposableEffect` im `ApiKeyScreen` setzt `WindowManager.LayoutParams.FLAG_SECURE` auf das
Activity-Window und entfernt es in `onDispose`. Nur auf diesem Screen.

### 1.3 Zustände (`ApiKeyUiState`)

Der ViewModel-State enthält nur `last4: String?` (nie den Schlüssel) und `status`.

| Zustand | Status-Karte | Aktionen |
|---|---|---|
| `NoKey` | „Kein Schlüssel hinterlegt“ + „Ohne Schlüssel funktioniert alles außer dem AI-Chat.“ | Eingabe sichtbar |
| `Verifying` (Eingabe) | `LinearProgressIndicator` + „Schlüssel wird geprüft …“ (`liveRegion`) | Feld + Button disabled |
| `Stored(last4, Unchecked)` | „sk-ant-…AB12“ + „Hinterlegt, noch nicht geprüft“ | „Prüfen“, „Ersetzen“, „Löschen“ |
| `Stored(last4, Verifying)` | wie oben + Progress + „Schlüssel wird geprüft …“ | alle disabled |
| `Stored(last4, Valid)` | „sk-ant-…AB12“ + `ic_check` „Geprüft – funktioniert“ | „Prüfen“, „Ersetzen“, „Löschen“ |
| `Stored(last4, Invalid)` | `errorContainer`: „Schlüssel wurde abgelehnt“ + Hilfetext | „Ersetzen“, „Löschen“ |
| `EntryError(Invalid)` | Feld `isError`: „Anthropic hat diesen Schlüssel abgelehnt.“ | nichts gespeichert |
| `EntryError(Network/Server)` | Feld `isError`: Netz- bzw. Servertext | „Erneut versuchen“, „Ohne Prüfung speichern“ |
| `EntryError(Format)` | Feld `isError`: Formattext | – |

- **Ablauf „Prüfen und speichern“**: Formatprüfung → Prüfaufruf mit dem *eingegebenen* Schlüssel → nur bei Erfolg
  speichern (`Stored(Valid)`). 401/403 → nichts speichern. Netz/5xx/429 → nicht speichern, aber Option „Ohne
  Prüfung speichern“ (→ `Stored(Unchecked)`), damit man offline einrichten kann.
- **Prüfaufruf**: der billigste mögliche Aufruf, bevorzugt `GET /v1/models` (kostet keine Tokens); Details 4.2.
- **Maskierung**: `"sk-ant-…" + last4`; TalkBack-Beschreibung „Gespeicherter Schlüssel, endet auf A B 1 2“
  (Zeichen einzeln, `api_key_masked_description`). Keine weiteren Zeichen anzeigen.
- **Löschen**: `AlertDialog` „API-Schlüssel löschen?“ / „Der AI-Chat ist danach nicht mehr verfügbar, bis du
  einen neuen Schlüssel hinterlegst. Deine Chat-Verläufe bleiben erhalten.“ / „Löschen“ (Text in `error`-Farbe)
  / „Abbrechen“. Danach `NoKey` + Snackbar „API-Schlüssel gelöscht“.
- **Ersetzen**: blendet die Eingabe ein (Button „Abbrechen“ daneben); der alte Schlüssel bleibt bis zum
  erfolgreichen Speichern gültig.
- Prozess-Tod/Rotation während der Eingabe: Feldinhalt geht bewusst verloren.

### 1.4 Modellauswahl

Abschnitt in der Settings-Übersicht unter dem API-Schlüssel, Überschrift „Modell“ (`heading()`).
`Column(Modifier.selectableGroup())`, je Option eine ganze Zeile `selectable(role = RadioButton)`, ≥ 56 dp:
Titel (`bodyLarge`) + Beschreibung und Kostenhinweis (`bodyMedium`, `onSurfaceVariant`).

| Option (Enum `AiModelChoice`) | Titel | Beschreibung |
|---|---|---|
| `BALANCED` (Sonnet, aktuell 5.5) | „Ausgewogen (Sonnet)“ | „Gute Erklärungen, zügig. Mittlere Kosten.“ |
| `THOROUGH` (Opus, aktuell 5.5) | „Gründlich (Opus)“ | „Für knifflige Fragen. Höchste Kosten.“ |
| `FAST` (Haiku, aktuell 5.5) | „Schnell (Haiku)“ | „Kurze Antworten, sehr schnell. Geringste Kosten.“ |

- Default: `BALANCED` (Entwickler darf begründet abweichen). Gespeichert als Enum-Name (DataStore, unverschlüsselt
  ok); Mapping Enum → Modell-ID nur in `:core:ai`, damit Modell-Updates ohne UI-Änderung möglich sind.
- Auswahl auch ohne Schlüssel möglich. Keine Preise in € (ändern sich, Währung); nur relative Angabe.

### 1.5 Akzeptanzkriterien 4.1

- [ ] `NoKey`: „Kein Schlüssel hinterlegt“, leeres Eingabefeld, „Prüfen und speichern“ disabled bis Eingabe.
- [ ] `Stored(last4 = "AB12")`: Text „sk-ant-…AB12“ vorhanden; kein Knoten enthält mehr als die letzten 4 Zeichen
      eines (Test-)Schlüssels; Eingabefeld nicht vorhanden.
- [ ] Eingabe ist verborgen (Semantik `Password`); nach „Schlüssel anzeigen“ ist der Text sichtbar.
- [ ] Eingabe „abc“ → Formatfehler, kein Aufruf von `onVerifyAndSave`.
- [ ] Gültige Eingabe + Klick ruft `onVerifyAndSave(key)` genau einmal; während `Verifying` sind Feld und Button
      disabled und „Schlüssel wird geprüft …“ ist sichtbar.
- [ ] `EntryError(Invalid)` zeigt „Anthropic hat diesen Schlüssel abgelehnt.“; `EntryError(Network)` zusätzlich
      „Ohne Prüfung speichern“ → ruft `onSaveUnchecked(key)`.
- [ ] „Löschen“ öffnet den Dialog; „Abbrechen“ ruft nichts; „Löschen“ ruft `onDelete()` einmal.
- [ ] Robolectric: während `ApiKeyScreen` angezeigt wird, hat das Window `FLAG_SECURE`; nach Verlassen nicht mehr.
- [ ] Recreation (`StateRestorationTester`): eingegebener Text ist danach leer.
- [ ] Link-Button zeigt „console.anthropic.com“; Kosten- und Datenschutztext sind vorhanden.
- [ ] Modellauswahl: drei Radio-Zeilen, genau eine `selected`; Klick ruft `onSelectModel(FAST)`.
- [ ] Settings-Übersicht zeigt „Nicht hinterlegt“ bzw. „Hinterlegt · sk-ant-…AB12“.

## 2. Karten-Chat (4.3)

### 2.1 Form: Vollbild-Route, kein Bottom Sheet

**`CardChatRoute(deckId: String, cardId: String)`**, Vollbild mit `BackTopAppBar`.
Begründung: Chat braucht Tastatur + lange, wachsende Antworten. Ein `ModalBottomSheet` mit IME, Streaming und
eigenem Scroll kollidiert auf Phones (Sheet-Höhe vs. Tastatur, verschachteltes Scrollen, Drag-to-dismiss verwirft
Eingaben versehentlich) und TalkBack-Fokus ist im Sheet fehleranfälliger. Vollbild hat Predictive Back, eine klare
Zurück-Semantik und bleibt per `contentWidth()` (600 dp, zentriert) auf Tablets lesbar. Der Lernmodus-State
überlebt im Backstack (ViewModel), nach Zurück steht man wieder auf derselben aufgedeckten Karte.

### 2.2 Einstiege

- **Lernmodus**: TopAppBar-`IconButton` `ic_chat`, nur in `Answer`/`Checked` (wie Phase-3-Spec), Beschreibung
  „Frage zur Karte“ (`chat_title`); existiert ein Verlauf: `BadgedBox` mit Punkt-Badge und Beschreibung
  „Frage zur Karte, Chat vorhanden“.
- **Kartendetail**: `OutlinedButton` mit `ic_chat` nach dem Lernstand-Abschnitt: „Frage zur Karte“ bzw.
  „Chat fortsetzen“, wenn ein Verlauf existiert.
- **Ohne API-Schlüssel**: Einstieg trotzdem sichtbar und öffnet den Chat (ersetzt den Phase-3-Dialog): so bleibt
  ein vorhandener Verlauf lesbar und der Hinweis steht an *einer* Stelle (§2.7 `NoKey`).

### 2.3 Aufbau

`Scaffold(topBar, bottomBar = Eingabeleiste)`; Inhalt `LazyColumn` (max. 600 dp), Insets:
`contentWindowInsets = WindowInsets.safeDrawing`, Eingabeleiste mit `Modifier.imePadding()` – sie sitzt immer
direkt über der Tastatur, die Liste schrumpft.

- **TopAppBar**: Titel „Frage zur Karte“, Zurück; Overflow (`ic_more_vert`, „Weitere Optionen“) mit
  „Verlauf löschen“ (nur wenn Verlauf existiert, §3.1).
- **Listen-Elemente von oben**:
  1. **Disclaimer** (fest, nicht ausblendbar): `IconNote(ic_info, chat_disclaimer)` – „AI kann sich irren.
     Ersetzt keine Ausbildung. Im Notfall 112.“
  2. **Karten-Kontext** (`OutlinedCard`, einklappbar): eingeklappt (Default) Label „Karte“ + Frage (`bodyLarge`,
     max. 3 Zeilen). Ausgeklappt zusätzlich Antwort (QA) bzw. richtige Optionen mit `ic_check` (MC) und Quelle.
     Ganze Kopfzeile klickbar, `ic_expand_more/less`, `stateDescription` „Eingeklappt“/„Ausgeklappt“,
     `onClickLabel` „Karte ausklappen“/„Karte einklappen“. Plain Text (wie Phase 3), kein Markdown.
  3. **Start-Vorschläge** (nur bei leerem Verlauf und vorhandenem Schlüssel): Text „Du kannst zum Beispiel
     fragen:“ + `FlowRow` aus `SuggestionChip`s: „Erklär mir das genauer“, „Warum ist das so?“, „Ist das noch
     aktuell?“. Tippen sendet sofort (nicht nur ins Feld kopieren).
  4. **Nachrichten** chronologisch: Nutzer rechtsbündig (`primaryContainer`, Shape `large`, max. 85 % Breite),
     AI linksbündig volle Breite ohne Blase (`surface`, Text `onSurface`, Label „AI“ `labelMedium`) – lange
     Antworten lesen sich so besser. Nutzertext = Plain Text. Jede Nachricht `mergeDescendants`, TalkBack liest
     „Du: …“ bzw. „AI: …“ (`chat_sender_user`/`chat_sender_ai`).
  5. Laufende Antwort / Fehler-Element (§2.5, §2.7).
- **Scrollen**: Bei neuer Nachricht und während des Streamings automatisch ans Ende – nur, wenn der Nutzer
  bereits am Ende war. Hat er hochgescrollt: `SmallFloatingActionButton` „Zum Ende“ (`ic_expand_more`).

### 2.4 Eingabeleiste

- `OutlinedTextField`, Placeholder „Deine Frage zur Karte …“, 1–5 Zeilen (dann intern scrollend),
  `KeyboardOptions(capitalization = Sentences, imeAction = Default)` (Enter = Zeilenumbruch); Senden per Button.
- **Limit 1000 Zeichen** (`maxLength` in `InputTransformation`); ab 800 Zeichen Zähler „{n}/1000“ als
  `supportingText`. Leerzeichen-only zählt als leer.
- Rechts `FilledIconButton` „Senden“ (`ic_send`), `enabled` wenn nicht leer und nicht streamend. Während des
  Streamings an derselben Stelle `FilledTonalIconButton` „Antwort stoppen“ (`ic_stop`).
- Nach dem Senden wird das Feld geleert; Eingabetext darf `rememberSaveable` sein (kein Geheimnis).
- Fragen und Antworten gehen an Anthropic; der Hinweis dazu steht in den Einstellungen (§1.2) und einmalig als
  `IconNote` über der Eingabeleiste, solange der Verlauf leer ist: „Karte und Frage werden an Anthropic gesendet.“

### 2.5 Streaming

| Phase | Darstellung |
|---|---|
| Gesendet, noch kein Token | AI-Element mit Tipp-Indikator: drei Punkte, die pulsieren (600 ms Zyklus); bei Reduced Motion statisch „…“. Daneben Text „AI schreibt …“ |
| Tokens kommen | Text wächst im AI-Element (Markdown-Renderer läuft auf dem jeweiligen Teiltext; unvollständige Marker werden als Text gezeigt) |
| Fertig | Element final; ggf. Hinweis „Antwort wurde gekürzt.“ (`max_tokens`), `bodySmall`, `ic_info` |
| Gestoppt | Teiltext bleibt + `IconNote` „Antwort abgebrochen“; wird so gespeichert. Leerer Teiltext → Element entfällt, Frage wird nicht gespeichert |

- Rendering höchstens alle ~50 ms neu (Tokens im ViewModel puffern), damit lange Antworten nicht ruckeln.
- **TalkBack**: Das streamende Element hat *keine* Live-Region und ist während des Streamings mit
  `contentDescription = "AI schreibt …"` überschrieben (keine Teilsätze beim Wischen). Ein separater, visuell
  nicht dargestellter Status-Knoten (`liveRegion = Polite`) wechselt: „AI schreibt …“ → bei Abschluss
  „Antwort fertig“ / „Antwort abgebrochen“ / Fehlertext. Danach liest das Element seinen vollen Text.
- Verlassen des Screens während des Streamings bricht ab (wie „Stoppen“).

### 2.6 Markdown-Teilmenge (reine Funktion in `:core:domain`, unit-getestet)

`parseChatMarkdown(text): List<ChatBlock>`; die UI rendert nur diese Blöcke als `AnnotatedString` **ohne**
`LinkAnnotation`. Alles andere erscheint als wörtlicher Text.

| Eingabe | Darstellung |
|---|---|
| Absätze (Leerzeile) | `Text` `bodyLarge`, Abstand `s` |
| `**fett**` | `FontWeight.Bold` |
| `*kursiv*`, `_kursiv_` | `FontStyle.Italic` |
| `# …` bis `### …` | fette Zeile `titleSmall`, `heading()` |
| `- `, `* `, `1. ` (eine Ebene; tiefere Ebenen flach) | Liste mit Einzug `l`, Bullet „•“ bzw. Nummer; TalkBack liest Nummer mit |
| `` `code` `` / Codeblock | `FontFamily.Monospace`, kein Syntax-Highlight |
| `[Text](https://…)` | Inline nur „Text“; **unter** der Nachricht ein `SourceLinkButton` je Link, nur wenn die URL `SourceLink`-Validierung besteht (https, Host, keine Userinfo); sonst nur „Text“. Max. 5 Links je Nachricht |
| nackte URLs | Plain Text, kein Autolink |
| Bilder `![alt](…)` | nur `alt` als Text |
| HTML-Tags, Tabellen, Zitate `>` | wörtlicher Text (Tabellen-Zeilen unverändert) |
| `:::abweichung` … `:::` | Leitlinien-Hinweis (§2.6.1) |

Limits: Antworttext wird bei 20 000 Zeichen abgeschnitten (+ „Antwort wurde gekürzt.“).

#### 2.6.1 Abweichungen zu aktuellen Leitlinien hervorheben

Der Systemprompt (4.3) weist das Modell an, Abweichungen der Karte von aktuellen Leitlinien (z. B. ERC/GRC) in
einen Block `:::abweichung` … `:::` zu setzen (Inhalt = Markdown-Teilmenge ohne verschachtelte Blöcke).
Darstellung mit der vorhandenen `Banner`-Komponente im WARNING-Stil: `tertiaryContainer`, `ic_warning`, Titel
„Mögliche Abweichung von aktuellen Leitlinien“, Fußzeile `flag_ai_generated` („Automatisch erstellt – bitte mit
aktuellen Leitlinien prüfen.“), `mergeDescendants`. Nicht geschlossener Block (während Streaming) → Banner bis
Textende. Ein Block mit leerem Inhalt entfällt. Der Banner ist nur Hervorhebung; er ändert die Karte nicht (keine
automatische ContentFlag-Erzeugung in Phase 4).

### 2.7 Zustände und Fehler (`CardChatUiState`)

Screen: `Loading` | `NotFound` | `Content(card, messages, pending, error?, hasKey, contextExpanded)`.
Fehler erscheinen als letztes Listenelement: `Banner(ic_error, errorContainer, title)` mit Text und Aktion; die
gestellte Frage bleibt sichtbar (nicht gespeichert, siehe §3). Wiederholen sendet dieselbe Frage erneut.

| Zustand / Fehler (aus 4.2-Mapping) | Titel / Text | Aktion |
|---|---|---|
| `Loading` | `LoadingState` „Chat wird geladen …“ | – |
| `NotFound` | `ErrorState` „Karte nicht gefunden“ | „Zurück“ |
| `NoKey` (statt Eingabeleiste) | Banner `secondaryContainer`: „API-Schlüssel fehlt“ / „Hinterlege deinen Anthropic-API-Schlüssel, um Fragen zu stellen.“ | „Zu den Einstellungen“ → `ApiKeyRoute` |
| `Unauthorized` (401/403) | „Schlüssel abgelehnt“ / „Anthropic hat deinen API-Schlüssel abgelehnt. Prüfe ihn in den Einstellungen.“ | „Zu den Einstellungen“ |
| `RateLimited(retryAfter)` (429) | „Zu viele Anfragen“ / „Bitte warte {n} Sekunden und versuch es dann erneut.“ (ohne Angabe: „einen Moment“) | „Erneut versuchen“ – disabled bis `retryAfter` abgelaufen; kein sekündlicher Countdown-Text (TalkBack-Lärm) |
| `Overloaded` (529) / `Server` (5xx) | „AI gerade nicht erreichbar“ / „Der AI-Dienst ist überlastet oder gestört. Versuch es gleich noch einmal.“ | „Erneut versuchen“ |
| `Offline` / Timeout | „Keine Verbindung“ / „Prüfe deine Internetverbindung und versuch es erneut.“ | „Erneut versuchen“ |
| `Billing` (400, Guthaben) | „Kein Guthaben“ / „Dein Anthropic-Konto hat kein ausreichendes Guthaben.“ | – |
| `Refusal` (`stop_reason = refusal`) | „Keine Antwort“ / „Die AI hat diese Frage nicht beantwortet. Formuliere sie gern anders.“ | – (Frage zurück ins Eingabefeld) |
| Abbruch mitten im Stream | Teiltext bleibt mit „Antwort unvollständig“ + jeweiliger Fehler-Banner | „Erneut versuchen“ ersetzt den Teiltext |
| `Unknown` | „Etwas ist schiefgelaufen“ / „Die Anfrage ist fehlgeschlagen.“ | „Erneut versuchen“ |

Keine Fehlertexte vom Server anzeigen (untrusted, ggf. Schlüssel-Fragmente) – nur die eigenen Texte oben.

### 2.8 Accessibility / Schriftgröße

- 200 %: Eingabeleiste bleibt sichtbar (max. 5 Zeilen → bei `fontScale ≥ 1.5` max. 3 Zeilen), Kontextkarte
  eingeklappt max. 2 Zeilen, Chips umbrechen (`FlowRow`). Senden-/Stopp-Button 48 dp.
- Fokusreihenfolge: TopAppBar → Liste → Eingabe → Senden.
- Reduced Motion (`LocalReducedMotion`): Tipp-Indikator statisch, Auto-Scroll ohne Animation (`scrollToItem`).

### 2.9 Akzeptanzkriterien 4.3

- [ ] Lernmodus: `Question` hat kein „Frage zur Karte“; `Answer`/`Checked` hat es; Klick ruft `onOpenChat(cardId)`.
- [ ] Mit Verlauf lautet die Beschreibung „Frage zur Karte, Chat vorhanden“; Detail zeigt „Chat fortsetzen“.
- [ ] Disclaimer-Text „AI kann sich irren. …“ ist in jedem Content-Zustand vorhanden.
- [ ] Kontext eingeklappt: Frage vorhanden, Antwort nicht; nach Klick Antwort vorhanden, `stateDescription`
      „Ausgeklappt“.
- [ ] Leerer Verlauf zeigt die 3 Vorschläge; Klick auf „Warum ist das so?“ ruft `onSend("Warum ist das so?")`;
      mit Verlauf keine Vorschläge.
- [ ] Senden disabled bei leerem/Leerzeichen-Feld; nach Klick `onSend(text)` einmal und Feld leer.
- [ ] Eingabe von 1200 Zeichen ergibt 1000; Zähler „1000/1000“ sichtbar.
- [ ] Streaming ohne Token: „AI schreibt …“ sichtbar, Stopp-Button statt Senden; Klick ruft `onStop()`.
- [ ] Streaming-Element hat `contentDescription` „AI schreibt …“; Status-Knoten hat `liveRegion = Polite` und
      nach Abschluss Text „Antwort fertig“.
- [ ] Markdown: `**a**` fett, `[x](https://dlrg.de/p)` zeigt „x“ + Button „dlrg.de“; `[x](http://a.de)` und
      `[x](javascript:…)` zeigen nur „x“ ohne Button; `<b>a</b>` erscheint wörtlich (Unit-Tests am Parser,
      Compose-Test für Link-Button).
- [ ] `:::abweichung\nText\n:::` erzeugt einen Banner mit Titel „Mögliche Abweichung …“ und `flag_ai_generated`.
- [ ] Je Fehlerart der Tabelle: Titel sichtbar, Aktion vorhanden/nicht vorhanden wie angegeben; `RateLimited`
      mit `retryAfter` in der Zukunft → „Erneut versuchen“ disabled.
- [ ] `NoKey`: keine Eingabeleiste, Button „Zu den Einstellungen“ ruft `onOpenSettings()`; vorhandener Verlauf
      bleibt sichtbar.
- [ ] `fontScale = 2f`: Eingabefeld und Senden ohne Scrollen auffindbar.

## 3. Verlauf (4.4)

### 3.1 Speicherung und Löschen pro Karte

- Verlauf pro `CardId` in der SQLCipher-DB (`chat_messages`: id, cardId, role, text, status, createdAt).
  Gespeichert wird ein Frage-Antwort-Paar erst, wenn die Antwort fertig oder mit Teiltext gestoppt ist
  (`status` = `COMPLETE` | `STOPPED` | `TRUNCATED`); fehlgeschlagene Fragen werden nicht gespeichert.
- Limit 200 Nachrichten pro Karte (älteste fallen weg); an die API gehen höchstens die letzten 20 Nachrichten
  (Wert in 4.3 festlegen). Kartendaten werden nicht mitgespeichert, nur referenziert.
- Archivierte/gelöschte Karte: Verlauf wird mit der Karte gelöscht (FK `ON DELETE CASCADE`).
- „Verlauf löschen“ (Overflow im Chat): `AlertDialog` „Verlauf löschen?“ / „Alle Nachrichten zu dieser Karte
  werden gelöscht.“ / „Löschen“ / „Abbrechen“. Danach leerer Chat mit Vorschlägen, Snackbar „Verlauf gelöscht“.
  Während des Streamings deaktiviert.

### 3.2 Alle Chats löschen (Einstellungen)

`ListItem` „Alle Chats löschen“, Supporting „{n} Karten mit Chat“ (Plurals; 0 → „Keine Chats gespeichert“,
Element dann `enabled = false`). Dialog „Alle Chats löschen?“ / „Alle Chat-Verläufe zu allen Karten werden
gelöscht. Das lässt sich nicht rückgängig machen.“ / „Alle löschen“ / „Abbrechen“. Danach Snackbar
„Alle Chats gelöscht“. Unabhängig vom API-Schlüssel (Löschen des Schlüssels löscht keine Chats und umgekehrt).

### 3.3 Kennzeichnung von Karten mit Chat

- **Browser-Zeile**: zusätzliches Trailing-Icon `ic_chat` (Beschreibung „Chat vorhanden“) links neben dem
  Hinweis-Icon; beide in einer `Row`, je 24 dp, kein eigenes Touch-Ziel.
- **Detail**: Button-Text „Chat fortsetzen“ (§2.2) + Supporting „{n} Nachrichten“ (Plurals).
- **Lernmodus**: Badge am Chat-Icon (§2.2).
- Datenquelle: `ChatRepository.observeCardsWithChat(): Flow<Set<CardId>>` bzw. Zähler je Karte.

### 3.4 Akzeptanzkriterien 4.4

- [ ] Gespeicherte Nachrichten erscheinen nach erneutem Öffnen in Reihenfolge (Repository-Test + Screen-Test).
- [ ] Gestoppte Antwort wird mit „Antwort abgebrochen“ wieder angezeigt; fehlgeschlagene Frage nicht.
- [ ] „Verlauf löschen“ → Dialog; „Löschen“ ruft `onClearHistory()`; ohne Verlauf kein Menüeintrag.
- [ ] Settings: 0 Chats → „Keine Chats gespeichert“ und disabled; 3 → „3 Karten mit Chat“; Bestätigen ruft
      `onDeleteAllChats()` einmal, „Abbrechen“ nie.
- [ ] Browser: Karte mit Chat hat Knoten „Chat vorhanden“, Karte ohne nicht.
- [ ] Löschen einer Karte löscht ihren Verlauf (DAO-Test).

## 4. Strings (`strings.xml`, neu)

Format `key = Text`, mehrere Einträge je Zeile mit „ | “ getrennt.

```
settings_api_key_none = Nicht hinterlegt | settings_api_key_stored = Hinterlegt · %1$s | settings_model_title = Modell
model_balanced_title = Ausgewogen (Sonnet) | model_balanced_desc = Gute Erklärungen, zügig. Mittlere Kosten.
model_thorough_title = Gründlich (Opus) | model_thorough_desc = Für knifflige Fragen. Höchste Kosten.
model_fast_title = Schnell (Haiku) | model_fast_desc = Kurze Antworten, sehr schnell. Geringste Kosten.
settings_chats_delete_all = Alle Chats löschen | settings_chats_none = Keine Chats gespeichert
(plurals) settings_chats_count = %d Karte mit Chat / %d Karten mit Chat | chats_delete_all_title = Alle Chats löschen?
chats_delete_all_body = Alle Chat-Verläufe zu allen Karten werden gelöscht. Das lässt sich nicht rückgängig machen.
chats_delete_all_confirm = Alle löschen | chats_deleted_all = Alle Chats gelöscht
key_loss_to_settings = Zu den Einstellungen

api_key_title = API-Schlüssel | api_key_none_title = Kein Schlüssel hinterlegt
api_key_none_body = Ohne Schlüssel funktioniert alles außer dem AI-Chat. | api_key_masked = sk-ant-…%1$s
api_key_masked_description = Gespeicherter Schlüssel, endet auf %1$s
api_key_unchecked = Hinterlegt, noch nicht geprüft | api_key_valid = Geprüft – funktioniert
api_key_invalid_title = Schlüssel wurde abgelehnt
api_key_invalid_body = Anthropic akzeptiert diesen Schlüssel nicht mehr. Ersetze oder lösche ihn.
api_key_verifying = Schlüssel wird geprüft … | api_key_field_label = API-Schlüssel
api_key_field_placeholder = sk-ant-… | api_key_show = Schlüssel anzeigen | api_key_hide = Schlüssel verbergen
api_key_paste = Einfügen | api_key_verify_and_save = Prüfen und speichern | api_key_verify = Prüfen
api_key_replace = Ersetzen | api_key_delete = Löschen | api_key_save_unchecked = Ohne Prüfung speichern
api_key_error_format = Das sieht nicht wie ein Anthropic-API-Schlüssel aus (beginnt mit „sk-ant-“).
api_key_error_rejected = Anthropic hat diesen Schlüssel abgelehnt.
api_key_error_network = Keine Verbindung – der Schlüssel konnte nicht geprüft werden.
api_key_error_server = Anthropic ist gerade nicht erreichbar – der Schlüssel konnte nicht geprüft werden.
api_key_delete_title = API-Schlüssel löschen?
api_key_delete_body = Der AI-Chat ist danach nicht mehr verfügbar, bis du einen neuen Schlüssel hinterlegst. Deine Chat-Verläufe bleiben erhalten.
api_key_deleted = API-Schlüssel gelöscht | api_key_howto_title = So bekommst du einen Schlüssel
api_key_howto_body = Melde dich in der Anthropic-Konsole an, lege unter „API Keys“ einen Schlüssel an und füge ihn hier ein. Der Schlüssel wird verschlüsselt nur auf diesem Gerät gespeichert.
api_key_cost_title = Kosten
api_key_cost_body = Du nutzt deinen eigenen Schlüssel: Jede Frage wird über dein Anthropic-Konto abgerechnet, meist nur wenige Cent. Die App selbst kostet nichts und verdient daran nichts.
api_key_privacy_title = Datenschutz
api_key_privacy_body = Beim Chat werden die Karte (Frage, Antwort, Quelle) und deine Fragen an Anthropic gesendet. Es werden keine Kontodaten, Namen oder Lernstände übertragen.

chat_title = Frage zur Karte | chat_open_has_history = Frage zur Karte, Chat vorhanden
chat_continue = Chat fortsetzen | (plurals) chat_message_count = %d Nachricht / %d Nachrichten
chat_has_history = Chat vorhanden | chat_disclaimer = AI kann sich irren. Ersetzt keine Ausbildung. Im Notfall 112.
chat_card_label = Karte | chat_card_expand = Karte ausklappen | chat_card_collapse = Karte einklappen
chat_card_expanded = Ausgeklappt | chat_card_collapsed = Eingeklappt
chat_suggestions_intro = Du kannst zum Beispiel fragen: | chat_suggestion_explain = Erklär mir das genauer
chat_suggestion_why = Warum ist das so? | chat_suggestion_current = Ist das noch aktuell?
chat_sender_user = Du: %1$s | chat_sender_ai = AI: %1$s | chat_ai_label = AI
chat_input_placeholder = Deine Frage zur Karte … | chat_input_counter = %1$d/%2$d | chat_send = Senden
chat_stop = Antwort stoppen | chat_scroll_to_end = Zum Ende
chat_privacy_note = Karte und Frage werden an Anthropic gesendet. | chat_typing = AI schreibt …
chat_done = Antwort fertig | chat_stopped = Antwort abgebrochen | chat_incomplete = Antwort unvollständig
chat_truncated = Antwort wurde gekürzt. | chat_deviation_title = Mögliche Abweichung von aktuellen Leitlinien
chat_loading = Chat wird geladen … | chat_more_options = Weitere Optionen | chat_clear = Verlauf löschen
chat_clear_title = Verlauf löschen? | chat_clear_body = Alle Nachrichten zu dieser Karte werden gelöscht.
chat_cleared = Verlauf gelöscht | chat_retry = Erneut versuchen | chat_no_key_title = API-Schlüssel fehlt
chat_no_key_body = Hinterlege deinen Anthropic-API-Schlüssel, um Fragen zu stellen.
chat_to_settings = Zu den Einstellungen | chat_error_unauthorized_title = Schlüssel abgelehnt
chat_error_unauthorized_body = Anthropic hat deinen API-Schlüssel abgelehnt. Prüfe ihn in den Einstellungen.
chat_error_rate_limit_title = Zu viele Anfragen
(plurals) chat_error_rate_limit_body = Bitte warte %d Sekunde und versuch es dann erneut. / Bitte warte %d Sekunden und versuch es dann erneut.
chat_error_rate_limit_body_unknown = Bitte warte einen Moment und versuch es dann erneut.
chat_error_overloaded_title = AI gerade nicht erreichbar
chat_error_overloaded_body = Der AI-Dienst ist überlastet oder gestört. Versuch es gleich noch einmal.
chat_error_offline_title = Keine Verbindung
chat_error_offline_body = Prüfe deine Internetverbindung und versuch es erneut.
chat_error_billing_title = Kein Guthaben
chat_error_billing_body = Dein Anthropic-Konto hat kein ausreichendes Guthaben.
chat_error_refusal_title = Keine Antwort
chat_error_refusal_body = Die AI hat diese Frage nicht beantwortet. Formuliere sie gern anders.
chat_error_unknown_title = Etwas ist schiefgelaufen | chat_error_unknown_body = Die Anfrage ist fehlgeschlagen.
```

Wiederverwendet: `disclaimer`, `flag_ai_generated`, `source_link`, `source_link_description`, `navigate_back`
(„Zurück“). Neu für alle Dialoge: `action_cancel` „Abbrechen“, `action_delete` „Löschen“.
`settings_api_key` bleibt; `coming_soon` entfällt, sobald nicht mehr genutzt (Lint `UnusedResources`).

## 5. Querschnittliche Akzeptanzkriterien Phase 4

- [ ] Kein Test, Log oder UiState-`toString()` enthält einen (Test-)Schlüssel; `ApiKeyUiState` hat kein Feld vom
      Typ des Klartext-Schlüssels (Review + Test auf `toString()`).
- [ ] Jeder neue Screen: Test je Zustand + `fontScale = 2f`-Test (Phase-3 §6).
- [ ] Keine `LinkAnnotation`/`Linkify`/`autoLink` im AI-Rendering; Links nur über `SourceLinkButton`.
- [ ] Neue Routen `ApiKeyRoute`, `CardChatRoute` ohne Bottom Bar; Zurück aus Chat führt in den Lernmodus bzw. ins
      Detail mit unverändertem Zustand.

## 6. Bewusst nicht in Phase 4

Chats über mehrere Karten/Decks, Exportieren von Chats, Übernahme von AI-Abweichungen als ContentFlag, Kosten-
bzw. Token-Anzeige pro Nachricht, Sprachausgabe/-eingabe, eigene Modell-IDs eingeben.
