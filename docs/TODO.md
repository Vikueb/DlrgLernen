# DLRG Lernen – Umsetzungsplan

Status-Legende: `[ ]` offen · `[~]` in Arbeit · `[x]` erledigt (mit grüner CI)

Vorgehen pro Feature (siehe `CLAUDE.md`): PM schneidet Feature → Designer (bei UI) →
Developer (TDD: Test rot → grün → refactor) → Tester (Lücken/Edge Cases) →
Reviewer + Critical Reviewer + Security (parallel) → Elegancy-Reworker → Commit, Push, CI grün.

## Architektur-Entscheidungen

- **Kotlin, Jetpack Compose, Material 3**, Single-Activity, Navigation Compose (type-safe routes).
- **Module**: `:app` (UI, DI, Navigation) · `:core:domain` (reines Kotlin: Modelle, FSRS, Merge-Logik, Use Cases) ·
  `:core:data` (Room + SQLCipher, Repositories, Asset-Decks) · `:core:ai` (Anthropic-Java-SDK, Prompts, Parsing) ·
  `:core:security` (Keystore, Secret-Storage).
- **DI**: Hilt. **Async**: Coroutines/Flow. **Serialisierung**: kotlinx.serialization.
- **AI**: BYOK – jeder Nutzer hinterlegt seinen eigenen Anthropic-API-Key. Direktaufruf der Messages-API via
  offiziellem `com.anthropic:anthropic-java` SDK. Default-Modell Sonnet (`claude-sonnet-5-6`), in Einstellungen wählbar
  (Opus 5.6 / Sonnet 5.6 / Haiku 5.5). Streaming für Chat, Structured Outputs für Kartengenerierung,
  PDFs werden als `document`-Block direkt übergeben (kein lokales PDF-Parsing nötig).
- **Lernalgorithmus**: FSRS (aktuelle Version), rein in `:core:domain`, vollständig unit-getestet.
- **Mitgelieferte Datensätze**: versionierte JSON-Dateien unter `app/src/main/assets/decks/`, erzeugt aus
  den Lehrgangsmaterialien (`material/<bereich>/<lehrgang>/`, die Unterlagen selbst nur lokal, nicht in Git:
  Urheberrecht der DLRG, siehe `material/README.md`), mit JSON-Schema validiert.

## Sicherheitskonzept (gilt für alle Features)

- API-Key: AES-256-GCM mit Schlüssel im **Android Keystore** (StrongBox wenn verfügbar), gespeichert in DataStore;
  nie geloggt, nie in Crash-Reports, nie im UI-State-Log. Eingabefeld maskiert, `FLAG_SECURE` auf Key-Screen.
- Datenbank: **SQLCipher**, Passphrase zufällig generiert und Keystore-gewrappt.
- Dokument einer unterbrochenen Erstellung: Tink-`StreamingAead` (AES-256-GCM-HKDF, 1-MB-Segmente) mit eigenem,
  Keystore-gewrapptem Keyset in `noBackupFilesDir/generation/`; geht mit der Datenbank verloren, wenn deren Schlüssel
  verloren ist.
- `allowBackup=false` + `dataExtractionRules` (keine Cloud-/Device-Transfer-Backups von Key/DB).
- Netzwerk: nur HTTPS (`networkSecurityConfig`, `cleartextTrafficPermitted=false`), einzige Gegenstellen
  `api.anthropic.com` und (nur wenn Gemini bzw. OpenAI gewählt ist) `generativelanguage.googleapis.com` bzw.
  `api.openai.com`; Gemini-Key nur im Header `x-goog-api-key`, OpenAI-Key nur in `Authorization: Bearer`, nie in der
  URL; Redirects werden nie verfolgt; kein HTTP-Logging; nur `INTERNET`-Permission,
  keine weiteren.
- Uploads über Storage Access Framework (keine Storage-Permission), Größen-/MIME-Limits, Inhalte werden
  als **untrusted data** behandelt (Prompt-Injection-Schutz: klare Trennung Systemprompt ↔ Dokument,
  Structured Output + Schema-Validierung jeder AI-Antwort vor Persistierung, Längenlimits).
- AI-Antworten werden als Plain-Text/eingeschränktes Markdown gerendert (keine HTML/Links mit Intents).
- Release: R8/Minify, keine Debug-Logs (Timber nur in Debug), Dependency-Verification, Dependabot,
  Android Lint + ktlint + Gitleaks in CI.
- Medizinischer Disclaimer: App ersetzt keine Ausbildung; im Notfall 112.

## Phase 0 – Fundament

- [x] 0.1 Tooling installiert (JDK 21, Android SDK 36, gh)
- [x] 0.2 Gradle-Projekt (Version Catalog, Convention Plugins in `build-logic/`, Module-Skelett)
- [x] 0.3 Code-Qualität: Spotless/ktlint, Android Lint (warningsAsErrors), Kover (Coverage-Gate)
- [x] 0.4 CI (GitHub Actions): build, unit tests, lint, coverage, Gitleaks, Debug-APK als Artefakt
- [x] 0.5 Dependabot, `.gitignore`, Gradle Dependency Verification (`gradle/verification-metadata.xml`, SHA-256)
- [x] 0.6 Leere App startet (Compose-Theme in DLRG-Farben, Navigation-Skelett) – Smoke-Test

## Phase 1 – Domäne (reines Kotlin, 100 % TDD)

- [x] 1.1 Modelle: `Deck`, `Card` (Frage/Antwort, Multiple Choice), `CardId` (stabiler Schlüssel),
      `ReviewState`, `ContentFlag` (Hinweis „nicht mehr aktueller Stand“ + Begründung + Quelle)
- [x] 1.2 FSRS-Scheduler (Rating Again/Hard/Good/Easy → nächstes Fälligkeitsdatum, Stabilität, Schwierigkeit)
- [x] 1.3 Lernsitzung: Auswahl fälliger/neuer Karten, Tageslimits, Reihenfolge
- [x] 1.4 Import-Merge-Strategien als reine Funktionen:
      - **Erweitern**: neue Karten hinzufügen, bestehende unverändert
      - **Ersetzen**: Deck komplett ersetzen (Lernfortschritt verworfen, explizite Warnung)
      - **Updaten**: Abgleich über stabilen Schlüssel → geänderte Inhalte aktualisieren (Fortschritt bleibt),
        neue hinzufügen, entfallene Karten archivieren
- [x] 1.5 Deck-Format (JSON, versioniert) + Schema + Parser mit Validierung

## Phase 2 – Persistenz & Sicherheit

- [x] 2.1 `:core:security`: Keystore-gestützte Verschlüsselung (Encrypt/Decrypt, Key-Rotation-fähig)
- [x] 2.2 `SecretStore` für API-Key (DataStore + Keystore), Instrumented-/Robolectric-Tests
- [x] 2.3 Room-DB mit SQLCipher, DAOs, Migrationstests (Schema-Export)
- [x] 2.4 Repositories (Decks, Karten, Reviews, Chat-Verläufe)
- [x] 2.5 Mitgelieferte Decks: Asset-Loader, Erstinstallation + automatisches **Updaten** bei neuer Deck-Version (seit
      F.20 ohne Erstinstallation)
      (`needsBundledUpdate`). Eine Nutzerdatei (USER) darf nie implizit einem BUNDLED-Deck zugeordnet werden –
      Updates mitgelieferter Decks kommen nur aus den Assets; Nutzerimporte in ein BUNDLED-Deck nur nach expliziter
      Auswahl.

## Phase 3 – Lern-UI

- [x] 3.1 Design-System (Farben, Typo, Komponenten, Dark Mode, Accessibility/TalkBack, große Schrift)
- [x] 3.2 Deck-Übersicht (Fortschritt, fällige Karten)
- [x] 3.3 Lernmodus (Karte umdrehen, Bewertung, MC-Auswahl, Fortschrittsbalken)
- [x] 3.4 Kartenbrowser + Suche, Anzeige von Aktualitätshinweisen (deutlich markiert)
- [x] 3.5 Statistik (Lernverlauf, Streak, Prognose)

## Phase 4 – AI-Integration (BYOK)

- [x] 4.1 Einstellungen: API-Key hinterlegen/prüfen/löschen, Modellauswahl, Kostenhinweis
      – umgesetzt: `ApiKeyScreen` (FLAG_SECURE, nicht speicherbares Secure-Feld, Prüfen+Speichern, „Ohne Prüfung
      speichern“ nach Netz-/Server-Fehler, Anzeige nur „…AB12“, Ersetzen/Löschen mit Bestätigung), Modellauswahl in
      DataStore (`AiSettings`), „Alle Chats löschen“. Review-Punkte umgesetzt. Gerätetest mit echtem Key und Leeren
      der Zwischenablage nach dem Speichern im Live-Test (12/2026) bestätigt.
- [~] 4.2 **Code fertig; offen nur Live-Test mit echtem Anthropic-/OpenAI-Schlüssel.** `:core:ai`: Client-Factory (Key
      aus SecretStore), Fehler-Mapping (401/429/5xx/Netz/Refusal)
      – umgesetzt: `AnthropicClients` (Client pro Anfrage, SDK-Logging/Telemetrie aus, 1 Retry, Timeouts),
      `AnthropicCardTutor` (Streaming über den Beta-Endpunkt, `fallbacks: "default"` für Opus/Sonnet,
      Abbruch schließt den Stream), Fehler-Mapping nach Status/`error.type`/`error_code` (nie nach Text),
      `ApiKeyVerifier` (`GET /v1/models?limit=1`, kostet keine Tokens). Modelle: BALANCED → `claude-sonnet-5-6`
      (Default),
      THOROUGH → `claude-opus-5-6`, FAST → `claude-haiku-5-5`; Mapping nur in `:core:ai`.
- [~] 4.3 **Code fertig; offen nur Live-Test mit echtem Anthropic-/OpenAI-Schlüssel.** Karten-Chat: Fragen zur aktuellen
      Karte, Streaming-Antworten, Kontext = Karte + Deck-Quelle;
      Systemprompt: Material ist Groundtruth, Abweichungen zu aktuellen Leitlinien (z. B. ERC/GRC) hervorheben
      – Nicht-UI-Teil fertig: `TutorPrompt` (Karte escaped in `<karte>`, nur Daten; `:::abweichung`-Blöcke),
      `splitGuidelineDeviations` in `:core:domain`. UI fertig: `CardChatRoute` (aus Lernen nach dem Aufdecken
      und aus der Kartendetailansicht), Streaming mit Stopp, `parseChatMarkdown`, Abweichungs-Banner, Fehlertexte für
      jeden `AiError`, Banner ohne Key. Review-Punkte umgesetzt. Offen: Live-Test mit echtem Key (Nutzer, inkl.
      TalkBack-Ansage), R8-Release-Lauf mit dem SDK.
- [x] 4.4 Chat-Verlauf pro Karte speichern/löschen – Repository fertig (Status-Spalte, Room v2 + Migration,
      max. 200 Nachrichten/Karte, an die API max. 20, alle löschen, Karten mit Chat). UI fertig: Verlauf pro Karte,
      „Verlauf löschen“ im Überlaufmenü,
      Chat-Markierung in Kartenliste, Lernen (Badge) und Kartendetail. Review-Punkte umgesetzt.

## Phase 5 – Upload & Import

- [x] 5.1 Dateiauswahl (SAF): PDF, TXT/Markdown, eigenes Deck-JSON; Limits & Validierung
  - [x] 5.1a JSON-Import (Spez. `docs/design/phase5-import-ui.md` §1–2): FAB + Bottom Sheet, SAF `OpenDocument`,
        `ContentDocumentReader` (nur `content://`, max. 4 MiB + 1 Byte gelesen, striktes UTF-8 ohne NUL, BOM entfernt),
        Vorab-Scan gegen Speicher-DoS (Tiefe ≤ 16, Werte ≤ Kartenlimit × 200), `ValidationCode` + `describeLocation`
        (max. 20 Fehler, technische Details), Vorschau mit Bereich, Kollisionen (reservierte IDs inkl. aller Asset-IDs,
        Groß-/Kleinschreibung egal, mitgeliefert → Kopie; Bundled-Sync fehlgeschlagen → Import später), Review
        umgesetzt.
  - [x] 5.1b PDF/TXT für 5.2: `ContentSourceReader` erkennt am Inhalt (`%PDF-` sonst striktes UTF-8), PDF ≤ 32 MiB
        als private Kopie in `cacheDir/import/` (neuer Lesevorgang löscht alte Kopien), ≤ 150 Seiten per `PdfRenderer`
        (verschlüsselt/beschädigt erkannt), Text ≤ 1 MiB, Anzeigename bereinigt ≤ 80 Zeichen; Eintrag
        „Aus Dokument erstellen“ im Sheet (SAF: PDF, Text, Markdown). Gerätetest `RendererPageCounterTest` grün (02.01.2027, Emulator API 37).
- [x] 5.2 Kartengenerierung via AI (Structured Output, Schema-Validierung, Chunking großer Dokumente,
      Fortschritt + Abbrechen), inkl. Aktualitätsprüfung → `ContentFlag`
  - [x] Ohne UI: Port `DeckGenerator` (kalter Flow, Ereignisse je Abschnitt), `pdfChunks`/`chunkText`,
        `readGeneratedCards` (nur Generierungsfelder, bereinigt, Herkunft AI, Kartenregeln der Deck-Datei, Duplikate),
        `estimateGeneration` + `ModelPricing` (USD je MTok, `USD_TO_EUR` = 0,93 nach EZB-Referenzkurs 17.12.2026,
        Euro-Spanne 0,5–1,5×), `AnthropicDeckGenerator` (Files API einmal hochladen mit 24-h-Ablauf als Netz,
        Dokument mit `cache_control`, Seitenbereich je Abschnitt, JSON-Schema ohne id/provenance/links, Effort medium,
        `max_tokens` 32 000 gestreamt, abgeschnittener Abschnitt einmal halbiert, Ablehnung überspringt, Fehler
        beendet den Lauf zum Fortsetzen, Löschen im `finally`, Reste über `PendingUploads` (DataStore) beim nächsten
        Lauf gelöscht), Regeln als `generation-rules.md` (auch für 5b.5); `newDeckId` (Slug + 6 Hex, nie reserviert).
- [x] 5.3 Vorschau der generierten Karten (bearbeiten/verwerfen vor Speichern)
      – `GenerateScreen` (Spez. §3): Einrichtung mit Titel/Bereich oder vorhandenem Deck, Modell, Euro-Spanne mit
      „Abrechnung in USD“, Datenschutzhinweis, ohne Schlüssel Hinweis statt Start; Fortschritt je Abschnitt mit
      Abbrechen-Dialog (Zurück fragt nach), Pause bei vorübergehenden Fehlern (Rate-Limit mit Wartezeit, Fortsetzen
      am Abschnitt), Abbruch mit bisherigen Karten; Prüfliste mit Auswahl, Aufklappen, Bearbeiten (Frage + Antwort
      bzw. Erklärung), Speichern als neues eigenes Deck oder Erweitern eines Decks nach Bestätigung (Merge EXTEND).
  - [x] Review-Nacharbeiten: Dokument-Cache mit `ttl: 1h` und Schätzung zum 1-h-Schreibpreis (2× Input); Upload
        nicht abbrechbar und ohne SDK-Wiederholung (id erreicht immer das Löschen); 404 eines Abschnitts mit Datei →
        `DocumentUnavailable` (wiederholbar); höchstens 3 Wiederholungen je Abschnitt, Hinweis auf erneuten Upload;
        Teilergebnisse (teilweise/übersprungene Abschnitte) in der Prüfliste; inzwischen gelöschtes Ziel-Deck → neues
        eigenes Deck (§2.5); Aufräumen beim App-Start (Uploads mit Zeitstempel, Ablauf 24 h; `cacheDir/import/`);
        Renderer-Ausnahmen → `NotSupported`, Nicht-UTF-8-Text mit eigenem Hinweis; Export läuft nach Verlassen weiter.
- [x] 5.4 Konflikt-Dialog bei bestehendem Deck: **Erweitern / Ersetzen / Updaten** (mit Diff-Zusammenfassung)
      – Vollbild-Schritt (keine Vorauswahl, vorberechnete `MergeSummary`, „Keine Änderungen“ → „Fertig“ ohne Schreiben,
      „Ersetzen“ in Fehlerfarbe, Neuberechnung in der Transaktion, nie in mitgelieferte Decks; Erweitern behält
      Bereich).
- [x] 5.5 Neues Deck anlegen; Deck exportieren/teilen (JSON) – Neue Decks entstehen nur aus Dokumenten oder Import
      (Entscheidung 12/2026); kein manuelles Anlegen.
  - [x] 5.5a Überlaufmenü an eigenen Decks: Umbenennen, Bereich ändern, Löschen mit Bestätigung; Datenschicht ändert
        nur Decks mit `origin = USER` (Titel und Bereich getrennt), Fehler als Snackbar, Label „Eigenes Deck“.
  - [x] 5.5b Export über SAF `CreateDocument` (`{deck-id}.json`, nur `content://`, `wt`) aus dem Überlaufmenü jedes
        Decks (mitgelieferte: nur „Exportieren“); nur aktive Karten mit IDs, Hinweisen und Links, kein Lernstand, keine
        Chats, keine Herkunft des Decks; Round-Trip-Test (Export → UPDATE = keine Änderungen); Snackbars je Ergebnis.

## Phase 5b – Weitere AI-Anbieter (optional)

Spezifikation Gemini und OpenAI: `docs/design/phase5b-providers.md` (§5 Gemini, §6 OpenAI).

- [~] 5b.1 **Code fertig; offen nur Live-Test mit echtem Anthropic-/OpenAI-Schlüssel.**
      Anbieter-Auswahl: **Anthropic und Google Gemini erledigt** – `AiProvider` + Modell-Stufe je Anbieter in
      DataStore (ohne Migration, Anthropic behält `model`/`api_key`), je Anbieter eigener API-Key im SecretStore
      (Eintragsname = AAD), Formatprüfung (`sk-ant-…`; `AIza…`/`AQ.…`) und Verifikation je Anbieter, Einstellungen
      „Anbieter“ → Schlüssel → Modell, Key-Screen-Texte/Link/Kosten/Datenschutz je Anbieter, Gemini-Hinweis zur
      Datennutzung (kostenlose vs. bezahlte Stufe, EWR/CH/UK), Fehlertexte mit Anbietername, Doppelgänger-Hosts
      für Gemini/AI Studio und alle übrigen Google-Hosts verworfen (Allowlist exakt), Hinweise „nur für Volljährige
      mit eigenem Google-Konto“, „Schlüssel nicht weitergeben“ und „für die Weitergabe verlangt Google die bezahlte
      Stufe“. **OpenAI erledigt, ungetestet mit echtem Key** (Spezifikation §6): dritte Option „OpenAI (GPT)“,
      Schlüssel `api_key_openai` (Eingabe `sk-…` ohne `sk-ant-`, 20–253 Zeichen aus `[A-Za-z0-9_-]`), Prüfung über
      `GET /v1/models`, Modelle Luna/Sol/Astra (`model_openai`), Hinweis „Datennutzung bei OpenAI“ (kein Training,
      bis 30 Tage Missbrauchsprüfung, Guthaben nötig) und `openai_terms` (Minderjährige nur mit Zustimmung der Eltern),
      Doppelgänger-Hosts mit „openai“/„chatgpt“ verworfen. Review-Nacharbeit: Admin-Schlüssel (`sk-admin-`) mit
      eigenem Fehlertext abgelehnt, 403 bei der Prüfung (eingeschränkter Schlüssel) → gespeichert, ungeprüft
      (`CheckNotAllowed`), Anleitung nennt die nötigen Berechtigungen, Mindestalter 13 (unter 18 mit Zustimmung der
      Eltern). Gemini live getestet (12/2026: Chat, Kartenerstellung aus Markdown und PDF, Wiederaufnahme,
      Release-Build).
      Noch nicht live geprüft: Fehlertext von 4 Neon in der kostenlosen Stufe; Chat mit mehreren Runden und
      Anbieterwechsel mittendrin (Risiko fehlender Thought-Signatures). Gemini-Klausel „nur Paid Services für Nutzer im
      EWR/CH/UK“ und Mindestalter 18:
      **entschieden und umgesetzt** („Option a“, Spezifikation §4.1) – kostenlose Stufe bleibt möglich, aber eine
      einmalige Bestätigung (Checkbox mit Link zu den Bedingungen) ist Pflicht, bevor ein Gemini-Schlüssel gespeichert
      oder ein bereits gespeicherter genutzt wird; gespeichert mit Zeitpunkt und Stand der Bedingungen, erneut bei
      neuen Bedingungen oder nach Löschen des Schlüssels.
- [~] 5b.2 **Code fertig; offen nur Live-Test mit echtem Anthropic-/OpenAI-Schlüssel.**
      Adapter hinter dem `CardTutor`-Port: **Gemini erledigt** – `GeminiCardTutor` (REST
      `streamGenerateContent?alt=sse` über OkHttp, geteilter Tutor-Prompt, `store: false`, Abbruch schließt den
      Stream, Safety-Block → `Refused`, leere Antwort → `EmptyAnswer`, Fehler-Mapping geteilt mit Anthropic, 408 →
      `Overloaded`), `GeminiKeyVerifier` (`models?pageSize=1`), MockWebServer-Tests. Härtung: keine Redirects (auch
      nicht im Anthropic-SDK, per Interceptor), SSE-Grenzen (Zeile 1 MiB, Event 1 MiB, Antwort 16 MiB),
      Fehler-Body geteilt und auf 64 KiB begrenzt. **OpenAI erledigt, ungetestet mit echtem Key**: `OpenAiCardTutor`
      über die Responses API (REST/SSE mit OkHttp, `store: false`, System-Prompt als `developer`-Nachricht,
      Cache-Breakpoint am Ende des geteilten Präfixes, `reasoning.effort` je Stufe), Ablehnung/`content_filter` →
      `Refused`, `max_output_tokens` → gekürzt, Fehlercodes inkl. Guthaben/Ausgabenlimit → `Billing`,
      `retry-after-ms`; geteilt mit Gemini: SSE-Leser, `streamedAnswer`, `checkKey`, REST-Clients. Ganze Unterlage im
      Chat mit Cache („innerhalb von 30 Minuten“). Review-Nacharbeit: Chat-Caching explizit (Breakpoint nur bei ganzer
      Unterlage), Policy-Codes auch bei 400/403 → `Refused`, `error`-Code auch verschachtelt, unvollständige Antwort mit
      Text → gekürzt. Gemini live getestet; offen: Live-Test OpenAI.
- [~] 5b.3 **Code fertig; offen nur Live-Test mit echtem Anthropic-/OpenAI-Schlüssel.**
      Strukturierte Ausgaben für die Kartenerzeugung (Phase 5) je Anbieter: **Gemini erledigt** (Spezifikation
      §5) – gemeinsame Lauf-Logik `ChunkedGeneration` (Abschnitte, Halbieren, Kartenprüfung, Upload-Rahmen mit
      Löschen im `finally`) hinter `GenerationBackend`, `ProviderDeckGenerator` je Anbieter; `GeminiDeckGenerator`:
      resumable Upload über die Files API (Upload-URL nur mit Host `generativelanguage.googleapis.com`, ohne
      Schlüssel, Datei-id geprüft, Warten auf `ACTIVE`), `streamGenerateContent` mit `fileData` vor der Anweisung
      (implizites Caching), `responseJsonSchema` aus demselben Schema (Verweise eingesetzt), `thinkingLevel` MEDIUM,
      `store: false` (dokumentiertes Feld, §5.2), Safety → übersprungen, `MAX_TOKENS` → halbiert, `CONTINUATION` mit
      `continuationToken` fortgesetzt (höchstens 3×, dann halbiert), 403 auf die Datei → `DocumentUnavailable`, 429 →
      Pause bzw.
      `PaidTierRequired`; `PendingUploads` je Anbieter (`pending_upload_ids_gemini`), Aufräumen beim Start je
      Anbieter mit dessen Schlüssel, Ablauf 48 h; Setup mit Gemini-Modellen, -Preisen (560 Tokens/Seite, Cache-Schreiben
      1,25× ab 12.01.2027; Obergrenze ohne Cache-Treffer, da Googles impliziter Cache nicht garantiert ist) und
      -Datenschutztext, Sperre entfernt. Review-Nacharbeit: Upload-URL nur mit Pfad `/upload/v1beta/files` und
      `upload_id`, Sitzungsstart abbrechbar (nur Finalisieren `NonCancellable`). **OpenAI erledigt, ungetestet mit
      echtem Key**: `OpenAiDeckGenerator` mit `POST /v1/files` (`purpose=user_data`, Ablauf 2 h, Datei-id geprüft),
      `input_file` mit explizitem Cache-Breakpoint vor der Anweisung, strenges Schema (`STRICT_SCHEMA`: alle
      Eigenschaften Pflicht, optionale nullbar; `null` gilt beim Lesen als fehlend), `pending_upload_ids_openai`,
      1 400–4 000 Tokens/Seite als Spanne (OpenAI dokumentiert es nicht; Herleitung §6.8), Langprompt-Preise ab
      272 000 Tokens mit Hinweis im Setup; Token-Zähl-Endpunkt bewusst nicht genutzt (bräuchte das Dokument vor der
      Bestätigung). Offen: Live-Test mit echtem OpenAI-Schlüssel
      (Spezifikation §6.10) und mit echtem Gemini-Schlüssel (Upload-Antwort, Meldung bei abgelaufener Datei inkl. 403,
      Ort von `continuationToken`, Annahme
      des Schemas, Free-Tier-Limits bei großen PDFs).
- [ ] 5b.4 Qualitätsabgleich (medizinische Antworten, Abweichungs-Marker) je Anbieter
- [x] 5b.5 (optional) Claude-Skill „DLRG-Lernsatz erstellen“ für claude.ai/Claude Code (ohne API-Key, über das
      eigene Abo): SKILL.md (Kartenstil, Abweichungs-Hinweise mit geprüften Quellen-Links), Deck-Format + Schema,
      Prüfskript mit denselben Regeln wie die App, Beispiel; als ZIP im Repo. Gemeinsame Generierungsregeln mit der
      AI-Kartenerzeugung (Phase 5), keine Duplikate. Voraussetzung: JSON-Import (Phase 5).
      – Skill in `skills/dlrg-lernsatz/` (Spez. `docs/design/skill-deck-creation.md`): nur aus Dokumenten, Dokument
      als Daten, keine personenbezogenen Daten, Links nur nach eigenem Abruf; Regeln (`generation-rules.md`),
      Kartenart-Regeln (`card-mix-rules.txt`, jetzt Ressource statt Kotlin-Code) mit den App-Bezeichnungen und das
      Schema werden von `scripts/build_skill.py` erzeugt, nichts von Hand kopiert; `check_deck.py` (nur
      Standardbibliothek) prüft wie der Import (Pfade, Codes, Meldungen) plus Skill-Regeln (Kennung je Karte,
      Quellenangabe je Hinweis); 71 Golden-Dateien in `skills/fixtures/`, gegen die Skript und App
      (`SkillFixturesParityTest`) dasselbe Ergebnis liefern müssen; reproduzierbare ZIP im Repo; `checkSkill`
      (Convention-Plugin `dlrg.skill`, Teil von `build`) prüft Aktualität von Referenzen und ZIP und führt die
      Python-Tests aus; README-Abschnitt „Lernsatz mit Claude erstellen“. ZIP hängt der Release-Workflow an (7.2).
      Praxistest in Claude Code (29.12., ZIP, San-A-Unterlage Kapitel 4): fragt erst nach den Angaben, dann 52 Karten,
      Prüfskript ohne Befund, Karten geben die Unterlage richtig wieder, 4 Hinweise mit Links. Übersehen: Hinweis zur
      Sauerstoffgabe nach ERC 2025 (im mitgelieferten Deck vorhanden). Praxistest in
      claude.ai (30.12., dieselbe Unterlage, „Überwiegend Multiple Choice“): 63 Karten (50 MC), Prüfskript ohne Befund,
      Karten richtig, 5 Hinweise, auch der zur Sauerstoffgabe. Ein Link führte auf eine Kopie in einem `/tmp/`-Ordner,
      daher neue Link-Regel im Skill (nur Original beim Herausgeber). Weiterer Test (31.12., claude.ai): Prüfung auf
      Aktualität fehlte; Schritt 4 beschreibt sie jetzt ausführlich, die Zusammenfassung nennt ihr Ergebnis und das
      Prüfskript meldet `NO_FLAGS`, wenn kein Hinweis im Lernsatz steht.

## Phase 6 – Inhalte

- [x] 6.1 San A: Karten aus `material/sanitaetswesen/san-a/TeilnehmerunterlageSan_A_2021.pdf` (nur lokal, seit der
      Veröffentlichung nicht mehr im Repo) erstellen (alle Kapitel),
      fachlich prüfen, Abweichungen zu aktuellen Leitlinien (ERC 2025 u. a.) als `ContentFlag` markieren
- [x] 6.2 Prozess dokumentieren (`docs/adding-courses.md`), wie weitere Lehrgänge (Ordner
      `material/<bereich>/<lehrgang>/`) ergänzt werden
- [x] 6.3 Quellen-Links für Hinweise: Feld `links` (1–3 HTTPS-URLs) in ContentFlag/Format/Schema/DB, „Quelle öffnen“ in
      der UI
      (Domain sichtbar), geprüfte Links für alle San-A-Hinweise übernehmen (DOI/AWMF/ERC/ESC/MSD, alle verifiziert)
- [x] 6.4 Bereiche für Lernsätze: optionales Feld `category` im Deck-Format (feste Liste: schwimmen,
      rettungsschwimmen, sanitaetswesen, einsatz, verwaltung, sonstiges; unbekannt/fehlend → sonstiges) inkl. Schema,
      Doku, DB; Lernsatz-Übersicht nach Bereichen gruppiert (Filter-Chips ab mehreren Bereichen); Bereich beim Import
      wählbar/änderbar; Feingliederung über Tags. Repo-Material nach `material/<bereich>/<lehrgang>/` verschieben
      (`SanA/` → `material/sanitaetswesen/san-a/`), 6.1/6.2 und Doku-Pfade anpassen.
  - [x] 6.4a `DeckCategory`, Format/Schema/Doku, Room v3 + Migration, San A = sanitaetswesen (Version 3), Material
        verschoben, Bereich auf der Deck-Karte, beim Import wählbar, über das Menü änderbar.
  - [x] 6.4b Gruppierte Übersicht (Überschrift je Bereich, Bereichs-Label der Deck-Karte entfällt) mit Filter-Chips
        ab zwei Bereichen (Auswahl überlebt Rotation)

## Phase 7 – Release

- [x] 7.1 Release-Build: R8, Signing via CI-Secrets, Versionierung – R8 an (keine eigenen Keep-Regeln nötig,
      minifizierter
      Smoke-Test auf dem Emulator ohne Befund; 12/2026 zusätzlich Update über die Debug-Version mit Migration v6→v7,
      Import, Prüfungseinstellungen und Gemini-Chat ohne Befund), Version zentral in `build-logic` (`AppVersion`),
      Signierung aus `DLRG_KEYSTORE_*`-Umgebungsvariablen, sonst unsigniert. Keystore und Secrets angelegt (12/2026).
- [x] 7.2 GitHub Release mit signierter APK – Workflow fertig; Repo öffentlich, Environment `release` (Required
      Reviewer, nur Tags `v*`), Rulesets `release-tags` und `main`, Secrets und `DLRG_CERT_SHA256` eingerichtet
      (12/2026). `v0.1.0` als Pre-release erschienen (Anthropic und OpenAI ohne Live-Test), `v0.2.0`, `v0.3.0`, `v0.4.0` erschienen,
      `v0.4.1`, `v0.5.0` und `v0.5.1` am 30.12. erschienen, `v0.6.0` und `v0.6.1` am 01.01.2027.
      `.github/workflows/release.yml`: Tag `v*` muss `AppVersion` entsprechen, Commit auf `main` mit grüner CI
      (kein zweites `build`), signierter Build im Environment `release` (Secrets nur dort, Keystore in `$RUNNER_TEMP`
      mit umask 077, immer gelöscht, ohne Configuration-/Build-Cache), `apksigner`-Prüfung gegen die Variable
      `DLRG_CERT_SHA256`, Draft-Release mit `dlrg-lernen-<Version>.apk`, `.sha256`, `dlrg-lernsatz.zip` und
      SHA-256 von APK und Zertifikat in den Notes; `workflow_dispatch` = unsignierter Probelauf. Anleitung:
      `docs/release.md`. Im öffentlichen Repo: Required Reviewer auf `release`, optional Provenance-Attestation
      (dokumentiert)
- [x] 7.3 Abschluss-Security-Review, README/Benutzerhinweise, Datenschutzhinweis – Befunde umgesetzt:
      `taskAffinity=""`; `SecureWindow` zusätzlich mit Accessibility-Data-Sensitive (API 34+),
      `filterTouchesWhenObscured`
      (API 26–30, ab 12 blockiert das System Overlays selbst) und Autofill-Ausschluss (`importantForAutofill`
      noExcludeDescendants am Decor-View); Key-Feld mit `IME_FLAG_NO_PERSONALIZED_LEARNING` (per
      `InterceptPlatformTextInput`, Compose hat keine KeyboardOptions dafür); Zwischenablage wird nach dem Speichern
      geleert, wenn sie genau den Schlüssel enthält (Snackbar); KI-Links im Chat als „Von der KI vorgeschlagen –
      ungeprüft“ markiert, Anthropic/Claude-Doppelgänger-Hosts verworfen (seit 5b.1 auch Gemini/AI Studio,
      OpenAI/ChatGPT); Deck-Texte lehnen unsichtbare Formatzeichen
      (`\p{Cf}`) ab, außer weichem Trennstrich und ZWJ (`InvisibleCharacters`, geteilt mit `UntrustedText`);
      Key-Screen-Texte korrigiert (Dokument-Erstellung braucht den Schlüssel und sendet das Dokument, Claude Console
      unter platform.claude.com). Release-APK geprüft: keine `Log.d`/`Log.v`-Aufrufe, Timber entfernt.
      Signierung und Prüfsumme der APK: erledigt mit 7.2. Emulator-Prüfung (29.12., API 37) mit einer Test-App, die
      einen normalen Bedienungshilfe-Dienst, einen mit `isAccessibilityTool` und einen Autofill-Dienst enthält
      (`uiautomator dump` taugt dafür nicht, es gilt selbst als Accessibility-Tool): Der normale Dienst kann den
      Key-Screen nicht auslesen, bekam aber jede Eingabe im Klartext über die Text-Ereignisse von Compose. Behoben mit
      `isSensitiveData` am Key-Feld (nur Accessibility-Tools bekommen sie noch, nachgeprüft). Autofill erhält nur eine
      leere Anfrage ohne Inhalt. Weiterhin: Dialoge (z. B. Löschen bestätigen) sind eigene Fenster ohne diese Flags
- [x] 7.4 README für Nutzer fertigstellen (Funktionen, Installation, API-Key, Kosten, Datenschutz, Disclaimer) mit
      Screenshots (hell/dunkel: Übersicht, Lernmodus mit Hinweis, Browser, Statistik, Chat, Einstellungen), automatisch
      erzeugt per Screenshot-Tests (z. B. Roborazzi auf Robolectric), in CI gegen Referenzbilder geprüft
      – Screenshots erledigt: Roborazzi, 8 Bildschirme × hell/dunkel in `docs/screenshots/`, CI verifiziert;
      README-Nutzerteil (Funktionen, Installation, API-Key, Kosten, Datenschutz, Haftung) vor „Für Entwickler“;
      Download-Link nachtragen, sobald 7.2 veröffentlicht ist

## Phase 9 – Lokales Modell auf dem Gerät

Ziel: AI-Chat ohne API-Schlüssel, Daten bleiben auf dem Gerät. Recherche und Begründung:
`docs/design/local-llm.md`. Zuerst als Prototyp erprobt (9.1–9.6), seit der Entscheidung vom 27.12. in der App
(9.7–9.9). Der Prototyp ist die eigene App „LLM-Labor“ (Modul `:lab:llm`, Paket
`de.vikueb.dlrglernen.llmlab`): installiert sich neben DLRG Lernen, ohne deren Daten anzufassen; nie im Release.
Testgeräte: Motorola Edge 50 Neo
(Dimensity 7300, Mittelklasse) und Emulator `dlrg37`.

- [x] 9.1 Gemini Nano prüfen: ML Kit Prompt API (nur Debug) einbinden, Status abfragen (nicht verfügbar /
      herunterladbar / lädt / verfügbar) und Basismodell anzeigen; auf Motorola und Emulator ausprobieren
      – Motorola Edge 50 Neo: „nicht verfügbar“ (kein Google AICore)
- [x] 9.2 Gemma 4 E2B mit LiteRT-LM laden: Abhängigkeit (Verification-Metadata), Modelldatei für den Prototyp per
      `adb push` (noch keine Download-Verwaltung), Backends GPU und CPU
- [x] 9.3 Messen je Engine und Backend: Ladezeit, Tempo beim Lesen (Prefill) und Antworten (Decode, Tokens/s),
      Spitzen-Speicher, grob Akku und Wärme bei 10 Antworten hintereinander
      – Ergebnisse in `docs/design/local-llm.md` (GPU 8 Tokens/s, erstes Wort nach 3–7 s, kein Drosseln über 40
        Antworten); Akkuverbrauch nicht messbar (am Kabel)
- [x] 9.4 Qualität: 20 echte San-A-Fragen in den Modi „Nur Karte“ und „Passende Stellen“ (vorhandene
      `DocumentSearch`, Eingabe höchstens ~3.000 Tokens), Antworten speichern und bewerten (richtig / teilweise /
      falsch / erfunden, Deutsch sauber?), Vergleich mit Gemini über die Cloud
      – Nur Karte 8/8/4, Passende Stellen 7/11/2 (richtig/teilweise/falsch); Leitlinien-Block in 6 von 40 Antworten
        grundlos; Cloud-Vergleich nicht gemessen (braucht einen Schlüssel)
- [x] 9.5 Grenzen festlegen: Eingabe- und Antwortlänge, Kürzen des Verlaufs, Abbrechen, eine Anfrage zur Zeit
      – umgesetzt in `OnDevicePrompt` und `LocalLlmHost`: Eingabe höchstens 10 000 Zeichen (ältester Verlauf fällt
      zuerst weg), Kontext 4 096 und Antwort 512 Token, Abbrechen stoppt das Modell, eine Frage zur Zeit, Entladen nach
      2 Minuten ohne Frage
- [x] 9.6 Auswertung in `docs/design/local-llm.md` und Entscheidung: lohnt es sich, mit welcher Engine, ab welchen
      Geräten? – **Entschieden 27.12.: einbauen, Gemma 4 E4B als Standard, E2B als Fallback** (LiteRT-LM; Gemini
      Nano vorerst nicht)

Einbau (Spezifikation: `docs/design/phase9-on-device.md`):

- [x] 9.7 Anbieter „Auf dem Gerät“: Gemma 4 E4B, auf Geräten mit weniger Arbeitsspeicher E2B (Gemini Nano vorerst
      nicht); nur „Nur Karte“ und „Passende Stellen“. Erledigt: Domäne (Anbieter, Fähigkeiten, Modell-Katalog),
      lokaler Tutor (LiteRT-LM, kurzer Prompt, Streaming, ohne Leitlinien-Block), Chat, Erstellen und Einstellungen
      (Anbieter ausgegraut auf ungeeigneten Geräten). Auf dem Motorola getestet (27.12., Release-Build mit R8, GPU,
      E4B): Chat, Verlauf, Löschen, Warten auf WLAN
- [x] 9.8 Modell-Download in den Einstellungen (E4B 3,5 GB, E2B 2,5 GB): fortsetzbar, optional nur WLAN, feste
      Prüfsumme, Löschen, Hinweis auf Speicher und Akku; Datenschutzhinweis ergänzen (Download von Hugging Face).
      Erledigt: Download (System-DownloadManager), Prüfung, Übernahme in den internen Speicher, Bildschirm „Modell
      auf dem Gerät“, Datenschutzhinweis, README. Nur noch 64-Bit (arm64-v8a, x86_64;
      entschieden 28.12.). Download über WLAN auf dem Motorola geprüft (28.12., 3,5 GB in ~2 min)
- [x] 9.9 Ausgrauen statt Fehlermeldung: Funktionen, die mit dem gewählten Anbieter nicht gehen („Ganze Unterlage“
      und „Aus Dokument erstellen“ lokal; Chat und Erstellen ohne Schlüssel), sind sichtbar deaktiviert und nennen
      den Grund. Umgesetzt: „Ganze Unterlage“ im Chat, „Aus Dokument erstellen“ im „+“-Menü (ausgegraut, Grund
      darunter in voller Lesbarkeit) und im Dialog für geteilte Dateien (Grund statt Knopf). Der Chat bleibt
      erreichbar, damit gespeicherte Verläufe lesbar bleiben; er nennt den Grund selbst und führt zu den Einstellungen.

## Weiterentwicklung (seit 12/2026)

Verbesserungen nach den ersten Phasen: Rückmeldungen aus Live- und TalkBack-Tests, Wünsche und laufende Pflege. Die
Dokument-Suche („Phase 8“ in den Design-Dokumenten) steht unter F.10, F.19 und F.21.

- [x] F.1 Chat: Abbrechen wird direkt am Eingabefeld farbig bestätigt („Antwort abgebrochen“ + wohin Frage/Text
      gingen), 4 s sichtbar, als Live-Region angesagt; die Frage kommt weiter ins Eingabefeld zurück
- [x] F.2 Hinweise heißen „Hinweis“/„Wichtiger Hinweis“ statt „AI-Hinweis“; „Automatisch erstellt – bitte mit
      aktuellen Leitlinien prüfen.“ nur noch bei AI-Hinweisen ohne Quellen-Link
- [x] F.3 Einstellungen → Darstellung → Design: Wie im System / Hell / Dunkel (DataStore `app_settings`, wirkt sofort,
      auch auf die Symbole der Systemleisten)
- [x] F.4 Deck-Liste: „Deck hinzufügen“ verdeckte den „Lernen“-Knopf; der Knopf erscheint nur noch am Listenende (dort
      hält der Abstand die letzte Karte frei) oder wenn die Liste nicht scrollt (abgelöst durch F.14)
- [x] F.5 Gemini „Gründlich“ (Gemini 4 Neon) ohne Abrechnung: 429 mit Free-Tier-Kontingent 0 → „Nicht im kostenlosen
      Zugang“ (nicht wiederholbar, führt zur Modellwahl); Wartezeiten bei „Zu viele Anfragen“ auf 60 s begrenzt, der
      Knopf zählt herunter („Erneut versuchen (12 s)“) und wird danach immer aktiv
- [x] F.6 CLAUDE.md: Emulator für interaktive Tests mit Fenster und `-gpu host`
- [x] F.7 Nur Multiple Choice: Schalter „Nur Multiple Choice (125)“ in den Lernoptionen (nur bei Decks mit MC- und
      anderen Karten), gilt für Lernen (FSRS plant dann nur die MC-Karten, Zahlen im Sheet folgen dem Filter) und Üben.
      Spezifikation: `docs/design/practice-and-exam.md`
- [x] F.8 Trotzdem üben: auf der Deck-Karte statt „Lernen“, sobald nichts mehr fällig ist, und in den Lernoptionen.
      Runden à 20 Karten (zuerst RELEARNING, dann Karten mit Fehlern, dann nach Fälligkeit, neue zuletzt), „Gewusst /
      Nicht gewusst“ bzw. MC automatisch, verpasste Karten kommen einmal wieder, Banner „Übungsmodus – zählt nicht für
      den Lernplan“. Speichert nichts: kein Review, keine Fälligkeit, nicht in der Statistik
- [x] F.9 MC-Anteil beim Erstellen aus Dokumenten einstellbar: „Kartenart“ im Setup (Gemischt etwa ⅓ · Überwiegend
      MC etwa 80 % · Nur MC · Nur Frage/Antwort, Vorauswahl Gemischt, nur für diesen Lauf); `CardMix` füllt die Zeile
      `{{kartenart}}` in `generation-rules.md`, Schema unverändert; die Prüfung zeigt den echten Anteil („38 Karten
      erstellt · 31 Multiple Choice“), Karten der anderen Art bleiben. Kostenschätzung unverändert (kein Messwert für
      unterschiedliche Längen). Spezifikation: `docs/design/phase5-import-ui.md` §3.2, §3.4, §3.6
- [~] F.10 Dokument-Suche im Chat: Unterlage je Deck (bei Erstellung oder Deck-Menü; PDF ab Android 15), lokale
      BM25-Suche (Golden Set San A 97 %), Auswahl „Nur Karte“ (Voreinstellung) / „Passende Stellen“ /
      „Ganze Unterlage“ über dem Eingabefeld (nach Live-Test statt Chips und Menüeintrag), „Verwendete Stellen“,
      Kostenanzeige und Zustimmung je Anbieter/Modell/Umfang; letzte Frage bearbeiten (ersetzt das letzte Paar);
      Room v4; Review-Runde
      12/2026 umgesetzt (Cache-Breakpoints, PDF-Limits beim Lesen, Duplikate, Anker, 2,5 Zeichen/Token, Fortschritt,
      Nachfrage beim Entfernen); 8.6 Synonyme (32 Gruppen, nur Anfrage, Gewicht 0,5; Synonym-Fragen 27 % → 82 %,
      abgestimmtes Set unverändert 97 %). Index wird beim Schließen des Chats freigegeben (29.12.).
      Offen: Live-Test mit beiden Anbietern.
      Details: `docs/design/phase8-document-search.md` Abschnitt 8.
- [x] F.11 Prüfungssimulation in den Lernoptionen: 10 / 20 / 30 / Alle MC-Fragen (Vorauswahl 30), zufällig, ohne
      Rückmeldung, Zurück/Weiter, Abgeben mit Rückfrage; Ergebnis „24 von 30 richtig (80 %)“ mit den falschen Antworten
      (Lösung, Erklärung, Hinweise) und „Falsche Antworten üben“. Mehrfachantworten zählen nur exakt, keine
      Bestanden-Aussage, kein Timer, kein Einfluss auf Lernplan und Statistik; übersteht Drehen und Prozesstod
      (SavedStateHandle, aktuelle Karte per ID), Zurück fragt nach („Prüfung beenden“ / „Weiter prüfen“).
      Nachtrag: optionale **Bestehensgrenze je Deck** (`deck.passPercent`, 1–100, Room v6, Merge-Regeln, Skill-Parität);
      nur wenn gesetzt „Bestanden“/„Nicht bestanden“ mit „Bestehensgrenze: 70 %“. Offizieller Wert für San A: in den
      Ausführungsbestimmungen zur APO Medizin (3. Auflage 2025, 331.2) und in der Teilnehmerunterlage steht keiner, nur
      „bundeseinheitlicher Fragebogen“ (Bezug über das ISC). Laut Maintainer (02.01.2027): 35 Fragen, bestanden ab
      25 richtigen → `passPercent` 71 im San-A-Deck (`DlrgLernen-Decks`, Version 4; 25/35 besteht, 24/35 nicht). Die
      AI-Erstellung setzt nie eine Grenze.
      Nachtrag 2 (Emulatortest Maintainer): Prüfungseinstellungen je Deck in den Lernoptionen – Anzahl 20 / 30 / 50 /
      Alle oder „Eigene Anzahl“ (1 bis verfügbar), „Bestehensgrenze in %“ (1–100), beide mit Fehlertext und
      gesperrtem Start bei ungültiger Eingabe; Vorbelegung: zuletzt für dieses Deck genutzt (Tabelle `exam_settings`,
      Room v7, gelöscht mit dem Deck), sonst 20 Fragen und `deck.passPercent` bzw. 90 %. Jedes Ergebnis zeigt nun
      Bestanden/Nicht bestanden mit der gewählten Grenze.
      Review-Runde 12/2026 umgesetzt: „Vorherige Frage“, „Abgeben“ oben, Fokus auf das Ergebnis, Fragenzahl als
      Segmente (RadioButton), Filter beim Lernen sichtbar, MC-Regeln in `MultipleChoice`, gemeinsame Session-Teile,
      eigene Route für das Üben falscher Antworten
- [x] F.12 Internetsuche im Chat: gestrichen (außerhalb des Umfangs).
- [x] F.13 Erstellung robust und fortsetzbar (Live-Test 12/2026: Gemini Helium, kostenlose Stufe, 8 Seiten – viermal
      „Zu viele Anfragen“/„Überlastet“, beim vierten Mal kein „Erneut versuchen“; Spezifikation
      `docs/design/phase5b-providers.md` §5.10). Ursache: höchstens 3 Wiederholungen je Abschnitt im ViewModel, auch für
      vorübergehende Fehler. Jetzt: `AiError.transient` (429, Überlastung, offline) bleibt immer wiederholbar; ein
      Fehler
      vor dem ersten Abschnitt setzt am Startabschnitt fort; `runGeneration` wartet je Abschnitt bis zu 3-mal von selbst
      (Server-Hinweis bzw. 5/10/20 s + bis 1 s Zufall, Hinweis über 60 s → Pause) ohne neuen Upload, mit Countdown im
      Fortschritt – für alle Anbieter. Auftrag (`GenerationJob`) in Room v5 (`generation_jobs`, `generation_job_cards`,
      Migration 4→5), Dokument mit dem Keystore-AEAD verschlüsselt in `noBackupFilesDir`; gespeichert beim Start,
      fortgeschrieben nach jedem Abschnitt, gelöscht nach dem Speichern/Verwerfen, verfällt nach 7 Tagen. Deck-Liste
      bietet
      „Erstellung unterbrochen“ mit Fortsetzen/Verwerfen; „Erstellung fortsetzen“ mit festen Einstellungen und den
      Kosten der restlichen Abschnitte, „Mit bisherigen Karten weiter“ (gab es schon). Live-Test 12/2026 bestanden
      (Abbrechen, Fortsetzen, automatische Wiederholung). Nach dem Review: Wiederholung je Anfrage statt je Abschnitt
      (eine abgeschnittene Antwort wird nicht erneut bezahlt), Anthropic-SDK ohne eigene Wiederholung bei der
      Erstellung; Dokument per Tink-`StreamingAead` (AES-256-GCM-HKDF, eigenes Keyset) gestreamt statt im Speicher;
      Verwerfen wartet auf ein noch laufendes Speichern; verwaiste Dokumente werden gelöscht, auch beim
      Datenbank-Schlüsselverlust; anders zerlegtes Dokument nach Update → Auftrag verworfen; Countdown-Grund einmal per
      TalkBack angesagt; „Verwerfen“ beim Fortsetzen mit Bestätigung. Karten kommen abschnittsweise (ein kleines
      Dokument = ein Abschnitt, alle Karten am Ende).
- [x] F.14 „+“ statt „Deck hinzufügen“-Knopf (Wunsch aus dem TalkBack-Test 12/2026: bei vielen Decks lag der Knopf
      weit unten): `IconButton` „+“ (Beschreibung „Deck hinzufügen“, 48 dp) rechts in der festen Titelleiste der
      Deck-Liste, bleibt beim Scrollen sichtbar; FAB und 88-dp-Abstand von F.4 entfallen; die leere Liste behält den
      sichtbaren Knopf „Deck hinzufügen“
- [x] F.15 Automatische Accessibility-Checks statt TalkBack im Emulator (Maus/Tastatur unzuverlässig): Googles
      Accessibility Test Framework über `roborazzi-accessibility-check` prüft jeden Zustand im `ScreenshotTest` hell und
      dunkel (Robolectric, läuft in `build`/CI; Warnungen brechen ab). Befunde behoben: `primary` hell `#C8000F`
      (Kontrast der Textknöpfe auf Containern), Deck-Knöpfe mit Deck-Titel („Lernen: San A“), leerer Chat-Statusknoten;
      ein Fehlalarm (Rahmen von Textfeldern) gezielt unterdrückt. Erreichbarkeitstests (200 % Schrift) für „Karten
      erstellen“, Chat-Eingabe, Ende der Deck-Liste und Einstellungen; Erstellen-Setup scrollt jetzt über die Tastatur
      (`safeDrawing`). Details: `docs/design/accessibility-checks.md`
- [x] TalkBack-Test auf echtem Gerät (12/2026) ohne Befund bis auf einen Punkt: Im Lernmodus las TalkBack das
      Chat-Symbol (nach „Antwort zeigen“) beim Fokussieren nicht vor. Im Emulator wird es vorgelesen, Beschriftung und
      Semantik stimmen; vermutlich überlagert die automatische Ansage der Antwort (Live-Region) die Ansage.
- [x] Chat-Symbol im Lernmodus auf dem Handy erneut mit TalkBack prüfen: nur direkt nach „Antwort zeigen“ oder auch
      nach kurzer Pause? Mit oder ohne vorhandenen Chat (Punkt am Symbol)? – geprüft 28.12., funktioniert
- [x] F.16 Bottom Sheets: TalkBack las den Hintergrund (Scrim) als „Tabelle schließen“ – die deutsche Übersetzung von
      Compose UI (`close_sheet`, privat, von Material 3 für den Scrim von `ModalBottomSheet` genutzt) übersetzt „sheet“
      als Tabelle. Überschrieben in `values-de` und `values` mit „Menü schließen“ (`tools:ignore="PrivateResource"`,
      begründet); gilt für beide Sheets der Deck-Liste. Der Ziehpunkt heißt korrekt „Ziehpunkt“ mit den Aktionen
      „Ansicht am unteren Rand schließen/maximieren“ und bleibt
- [x] F.17 Datenschutzhinweise: `docs/datenschutz.md` ist die einzige Quelle (auch spätere Datenschutz-URL, z. B. für
      Google Play) – kein Server/Konto/Tracking (geprüft: keine Analyse-/Absturz-SDKs; die OpenTelemetry-API kommt
      nur als Abhängigkeit des Anthropic-SDK mit, ohne Exporter), Speicherung auf dem Gerät, was wann an wen geht
      (früher Tabelle im README), Anbieter mit Links (alle per curl 200), GitHub-Download, DSGVO-Rechte, Kontakt über
      GitHub-Issues, kein Impressum, keine Zustimmung (nur Information). In der App: Einstellungen → Über die App →
      „Datenschutz“; build-logic `bundlePrivacyNotice` kopiert die Datei bei jedem Build als Asset (offline, keine
      Abweichung möglich), gerendert mit dem Chat-Markdown (`parseTrustedMarkdown`: Links als Knöpfe „Titel · Host“
      unter ihrem Absatz). Screenshot `privacy`. README verweist nur noch darauf.
- [x] F.18 Dateien per „Teilen“ und „Öffnen mit“ (Spezifikation mit Bedrohungsmodell:
      `docs/design/f18-open-and-share.md`):
      `MainActivity` mit VIEW-/SEND-Filtern (nur `content://`, Typen aus `FileTypes`, eine Liste für Picker und
      Manifest, per Test abgeglichen); Erkennung nach Inhalt (`ContentIncomingFileClassifier`, ≤ 1 KiB); JSON → Import,
      Dokument → Dialog „Deck aus Dokument erstellen“ / „Als Unterlage zu einem Deck hinzufügen“ (bestehender Ablauf
      `DeckDocuments.add`). Bei unterbrochener Erstellung nennt der Dialog sie („Titel“, x von y Abschnitten) und
      bietet „Unterbrochene fortsetzen“ oder „Unterbrochene verwerfen und neu beginnen“ (erst die bekannte Rückfrage,
      dann Erstellen mit der Datei, auch nach Prozesstod); läuft eine Erstellung, nur ein Hinweis (kein Abbruch von
      außen). Zustand im `SavedStateHandle` (Prozesstod), `onNewIntent` für den Warmstart. Screenshots
      `incoming_document_choice`, `incoming_document_interrupted_job`.
- [x] F.19 Unterlage direkt im Chat hinzufügen (Spezifikation: `docs/design/phase8-document-search.md` §9): Auswahl
      immer sichtbar; ohne Unterlage „Keine Unterlage hinterlegt“ + „Unterlage hinzufügen“, eine Unterlagen-Option
      fragt im Dialog nach; mit Unterlage „Weitere Unterlage hinzufügen“ im ⋮-Menü. Derselbe Ablauf wie im Deck-Menü
      (`rememberDocumentAttachPicker`, `DeckDocuments.add`), Fortschritt in der Leiste, Ergebnis als Snackbar mit
      den Texten der Deck-Liste; Entwurf bleibt. Keine Datenmodell-Änderung (mehrere Unterlagen je Deck gab es schon).
      Screenshots `chat_no_document`, `chat_document_needed`.
- [x] F.20 Mitgelieferte Decks zum Hinzufügen (Spezifikation: `docs/design/f20-deck-catalog.md`): nichts wird mehr
      automatisch installiert; „Decks entdecken“ (über „+“ und die leere Deck-Liste) mit Titel, Bereich, Kartenzahl,
      Beschreibung und „Hinzufügen“/„Hinzugefügt“. Port `DeckCatalog` (heute `BundledDeckCatalog` über die Assets,
      später erweiterbar um eine signierte Fernquelle), `AddCatalogDeck`; `SyncBundledDecks` aktualisiert nur noch
      gespeicherte Decks. „Installiert“ = Deck gespeichert (keine zweite Quelle, keine Migration). Mitgelieferte Decks
      lassen sich löschen (eigener Rückfragetext), Umbenennen/Bereich bleiben eigenen Decks vorbehalten. Kein Netz,
      Datenschutzhinweis unverändert. Screenshots `catalog`, `decks_empty`.
- [x] F.21 „Unterlagen verwalten“ (Spezifikation: `docs/design/phase8-document-search.md` §10): ein Eintrag im
      Deck-Menü und im ⋮-Menü des Chats (ersetzt „Unterlage hinzufügen“/„Unterlagen entfernen“ bzw. „Weitere Unterlage
      hinzufügen“) öffnet einen eigenen Bildschirm (`DeckDocumentsRoute`): Name, Art, Seiten bzw. Zeichen, Datum
      (`createdAt`, keine Migration), „Entfernen“ mit Rückfrage, „Unterlage hinzufügen“ (bei 5 ein Hinweistext),
      leerer Zustand erklärt den Zweck. Der Chat bleibt im Back-Stack (Verlauf, Entwurf bleiben). Dialog und
      Dokument-Aktionen der Deck-Liste entfernt. Screenshots `deck_documents`, `deck_documents_empty`,
      `deck_document_remove`.
- [x] F.22 App-Symbol und Start-Animation (12/2026, Bilder vom Projektinhaber): Symbol = Kopf des denkenden Adlers
      (erstes Bild der Animation, mit einfarbiger Variante), gelber Kreis auch im Startbildschirm. Beim Start über das
      Symbol öffnet sich der Kreis über den Bildschirm, der Adler zoomt heraus, schaut her und zwinkert (~4,5 s, Tippen
      überspringt). Kein Intro bei „Animationen entfernen“, vor Android 9, beim Öffnen/Teilen einer Datei und nach dem
      Neuaufbau der Activity. Der Startbildschirm bleibt bis zum ersten Intro-Bild und verschwindet ohne Überblendung;
      die App baut sich erst beim stehenden letzten Bild auf (kein Ruckeln). Quelle `art/intro/eagle-intro.mp4`,
      erzeugt von `scripts/build_intro.py`.
- [x] F.23 Update-Hinweis für neue Versionen auf GitHub (Wunsch 12/2026; umgesetzt 28.12.: Frage beim ersten Start
      statt Voreinstellung, „Aktualisieren“ öffnet die Release-Seite statt selbst zu installieren – keine Berechtigung
      `REQUEST_INSTALL_PACKAGES`, kein Download in der App): Die App erkennt ein neueres Release und
      zeigt einen Dialog „Neue Version verfügbar“ mit „Aktualisieren“, „Nicht jetzt“ (und Wegklicken). Danach steht
      unter Einstellungen → Über die App bei der Version „Update verfügbar“, dort lässt es sich ebenfalls anstoßen.
      Zu klären/umsetzen:
      – Abfrage der GitHub-API (`/repos/Vikueb/DlrgLernen/releases`, nicht `/latest`: das liefert keine Pre-releases),
        höchstens einmal am Tag beim Start, ohne Konto/Token; Host-Allowlist exakt wie bei den AI-Anbietern
      – Versionsvergleich über `versionCode`/`AppVersion`, Release-Notes als untrusted Text (nur Klartext anzeigen)
      – Update: APK und `.sha256` laden, Prüfsumme prüfen, Installation über `PackageInstaller` (Berechtigung
        `REQUEST_INSTALL_PACKAGES`, Android fragt einmal nach „Unbekannte Apps installieren“); Android selbst lehnt
        ein Update mit anderem Signaturzertifikat ab
      – „Nicht jetzt“ merkt sich die Version (kein erneuter Dialog für dieselbe Version); Schalter in den
        Einstellungen „Nach Updates suchen“ (aus = keine Anfrage an GitHub)
      – Datenschutzhinweis ergänzen (GitHub sieht die IP-Adresse bei der Abfrage) und Berechtigungsliste anpassen
- [x] F.24 San A nicht mehr öffentlich (Entscheidung 30.12.: Urheberrecht, Kreis der Empfänger): Deck und Quellen-Links
      liegen im privaten Repo `DlrgLernen-Decks`, Verteilung über den internen Bereich des Lehrgangs, Import als Datei.
      App ohne mitgelieferte Decks: „Decks entdecken“ ausgeblendet, leere Liste führt zum Import; gespeicherte
      mitgelieferte Decks werden zu eigenen (Lernstand bleibt). `v0.5.0` am 30.12.
      ohne Deck erschienen. Neues öffentliches Repo mit bereinigter Historie (Pull-Request-Kopien alter Commits lassen
      sich auf GitHub nicht löschen); das alte ist gelöscht, Historie und Releases bis 0.4.1
      liegen als lokales Backup beim Maintainer.
- [x] F.25 Signier-Secrets im neuen Repo eintragen (Environment `release`, `docs/release.md`), vor dem nächsten Release.
- [x] F.26 Weitergabe des San-A-Decks im Lehrgang mit der DLRG klären.
- [x] F.27 Claude-Modelle auf 5.6 umgestellt (`ModelConfig.kt`): `claude-sonnet-5-6` (Ausgewogen), `claude-opus-5-6`
      (Gründlich). Preise, Denktiefe und `fallbacks: "default"` unverändert (Anthropic-Doku, 30.12.). Neu: Antwortet das
      Modell nicht im Kartenformat (`schema_enforcement_failed`), wird der Abschnitt in Hälften erneut angefragt. Opus
      5.6 verlangt 30 Tage Speicherung bei Anthropic (Datenschutzhinweise ergänzt). Live-Test: siehe 4.3.
- [x] F.28 Karten durch Wischen beantworten (Wunsch 31.12.; Spezifikation: `docs/design/f28-swipe-to-answer.md`):
      nach dem Aufdecken rechts = gewusst, links = nicht gewusst, mit grüner/roter Färbung, Symbol und Text; gewertet
      erst beim Loslassen. Statt vier Bewertungen zwei Knöpfe „Nicht gewusst“ (AGAIN) / „Gewusst“ (GOOD, ab 40 s
      Bedenkzeit HARD; EASY entfällt); falsche MC-Auswahl nur „Weiter“. „Rückgängig“ für die letzte Antwort. Auch beim
      Üben. Screenshots `study_swipe_known`, `study_swipe_not_known`. Test auf dem Gerät
      am 31.12. bestanden.
- [x] F.29 Antwortweise einstellbar (Wunsch 31.12.): Einstellungen → Lernen → „Karten beantworten“: „Wischen und Knöpfe“
      (Standard) / „Nur wischen“ (statt der Knöpfe ein Hinweis; mit TalkBack bleiben sie) / „Nur Knöpfe“. Einmalige
      Frage als Dialog beim ersten Aufdecken, Wegklicken = Standard. Gilt für Lernen und Üben. Details:
      `docs/design/f28-swipe-to-answer.md`. Screenshots `answer_input`, `study_swipe_only`, `settings_learning`.
- [x] F.30 Testversionen am App-Symbol erkennen (Wunsch 31.12.): schwarzer Schriftzug „Test“ quer über dem Adler bei
      `-Pdlrg.deviceCheck`, App-Name dort „Test DLRG Lernen“; `:lab:llm` zeigt nur den Schriftzug auf Gelb (Name
      „LLM-Labor“). Einfarbiges Symbol (Android 13+): nur der Schriftzug, auf den Linien des Adlers wäre er unlesbar.
      Vektoren in `art/test-icon/res`, app-eigene Ressourcen in `app/src/deviceCheck/res`, eingebunden nur über
      `configureDeviceCheck`; die Release-APK enthält nichts davon.
- [x] F.31 Tutorial beim ersten Öffnen (Wunsch 31.12., `docs/design/f31-tutorial.md`): sechs Schritte durch die echte
      App (Willkommen, AI, Deck hinzufügen, Lernen, Üben und Statistik, Updates). Nur der umrandete Teil ist bedienbar,
      Antippen führt weiter; „Zurück“ und „Weiter“ gibt es an jeder Station. Einstellungen und Decks sind sofort
      gespeichert. „Tutorial überspringen“ nennt den Fundort (Einstellungen → Über die App). Die Update-Frage (F.23)
      steht im letzten Schritt. Dazu die Anleitung „So installierst du ein Update“ mit gezeichneten Bildern, offline
      lesbar. Offen: Test mit TalkBack; jemand ohne Vorwissen installiert damit ein Update.
- [x] F.32 Antwort durch Wischen nach oben zeigen (Wunsch 01.01., für 0.6.1): ergänzt oder ersetzt „Antwort zeigen“ /
      „Prüfen“, gesteuert über „Karten beantworten“ (F.29). Lange Karten scrollen zuerst; nur ein neuer Wisch am Ende
      deckt auf. Mit TalkBack bleiben die Knöpfe. Details: `docs/design/f28-swipe-to-answer.md`. Screenshot
      `study_swipe_up`. Test auf dem Handy am 01.01. bestanden.
- [x] F.33 Aufdecken einfärben und zurückwischen (Wunsch 02.01.): Beim Wischen zum Aufdecken färbt sich die Karte blau
      (DLRG-Blau, `secondary`: Grün/Rot heißen „Gewusst“/„Nicht gewusst“, Gelb steht für Hinweise), auch der Hinweis
      „↑ Antwort zeigen“ ist jetzt blau statt DLRG-Rot. Nach unten wischen dreht eine aufgedeckte Frage/Antwort-Karte
      zurück („↓ Frage zeigen“), falls versehentlich aufgedeckt; geprüfte Multiple-Choice-Karten bleiben. Die
      Bedenkzeit vom ersten Aufdecken bleibt; das Tutorial springt dabei nicht weiter. Screenshots `study_swipe_up`,
      `study_swipe_down`. Test auf dem Handy am 02.01. bestanden. Das Tutorial nennt das Zurückwischen und zeigt danach wieder den
      Fragetext (ebenfalls auf dem Handy getestet).
- [ ] F.34 Prüfungsumfang je Deck (Vorschlag 02.01., bestätigt): neues optionales Feld `deck.examQuestions` in der
      Deck-JSON (San A: 35). Die Angabe gehört zum Deck selbst, nicht nur in die App: Sie reist mit Export, Import
      und Updates wie `passPercent`. Fehlt sie, gilt wie bisher 20. Die Lernoptionen belegen damit die Fragenzahl vor,
      bis jemand für das Deck eine andere Zahl wählt (die App merkt sich diese wie bisher). Umfang: Deck-Format und
      Schema, Room, Merge-Regeln, Import/Export, Skill-Parität; danach im San-A-Deck setzen. Bis dahin
      „Eigene Anzahl“ = 35.
- [ ] F.35 Karten bearbeiten (Wunsch 02.01.): Stiftsymbol neben dem Chat-Symbol, sobald die Antwort zu sehen ist
      (Lernen, Üben, wohl auch Prüfungsergebnis). Öffnet einen Bearbeitungsmodus der Karte: Frage und Antwort (bei
      Multiple Choice auch Optionen, richtige Antworten, Erklärung) änderbar, dazu ein persönlicher Kommentar/Hinweis
      zur Karte. Ziel: Der Deck-Export erzeugt wie gewohnt die JSON; die Änderungen fließen per Pull Request ins Repo
      `DlrgLernen-Decks` zurück, um die bestehenden Decks zu verbessern und zu erweitern. Zu klären: Kommentar im
      Export (neues Feld im Deck-Format?) oder nur lokal; Kennung und Lernstand bleiben beim Bearbeiten; Umgang beim
      Update eines mitgelieferten/importierten Decks (eigene Änderung vs. neue Fassung, Merge-Regeln); Markierung
      geänderter Karten, damit ein PR-Diff leicht zu prüfen ist; Validierung wie beim Import.
