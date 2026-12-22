# Phase 5b – Weitere AI-Anbieter: Google Gemini (5b.1, 5b.2)

Gilt für TODO 5b.1 (Anbieter-Auswahl, Schlüssel je Anbieter) und 5b.2 (Gemini-Adapter hinter `CardTutor`) – **nur
Chat**. Kartenerstellung mit Gemini (5b.3) folgt später; bis dahin erstellt nur Anthropic Karten. Ergänzt
`phase4-ai-ui.md` (Schlüssel-Screen, Chat, Fehlertexte); dessen Grundsätze (Schlüssel nie im UiState, `FLAG_SECURE`,
untrusted AI-Text) gelten unverändert für jeden Anbieter. OpenAI ist nicht Teil dieses Schnitts.

Quellen (abgerufen am 22.12.2026; `ai.google.dev/gemini-api/docs/*` leitet inzwischen per 301 auf
`aistudio.google.com/docs/*` weiter):

- Modelle: <https://aistudio.google.com/docs/models>, Modellwahl: <https://aistudio.google.com/docs/choosing-a-model>,
  Einzelseiten `…/docs/models/gemini-helium`, `…/gemini-4-neon`, `…/gemini-3.5-flash-lite`, `…/gemini-4-carbon`
- Preise und Datennutzung je Stufe: <https://aistudio.google.com/docs/pricing>
- API-Referenz (Übersicht, Authentifizierung, „Legacy (generateContent)“): <https://aistudio.google.com/docs/api-reference>
- `streamGenerateContent`: <https://aistudio.google.com/api-reference/generate-content/stream-generate-content>,
  Felder/Enums: <https://aistudio.google.com/docs/api-reference/generate-content>
- Interactions-API: <https://aistudio.google.com/api-reference/interactions-api>
- Fehler: <https://aistudio.google.com/docs/troubleshooting>, <https://aistudio.google.com/docs/api-errors>
- Denken: <https://aistudio.google.com/docs/thinking>
- Schlüssel: <https://aistudio.google.com/docs/api-key>
- Bedingungen: <https://aistudio.google.com/docs/terms> (gültig ab 23.03.2026), Logs: <https://aistudio.google.com/docs/logs-policy>

## 0. Reihenfolge (PM)

1. Spezifikation (dieses Dokument).
2. Domäne: `AiProvider`, `AiSelection`, `AiSettings` je Anbieter, `TutorRequest.selection` (Migration ohne Datenverlust).
3. Sicherheit: `SecretStore` und `ApiKey`-Format je Anbieter.
4. `:core:ai`: gemeinsamer Antwort-Puffer, `GeminiCardTutor` + `GeminiKeyVerifier` (REST), Verteiler je Anbieter.
5. UI: Anbieter-Auswahl, Schlüssel-Screen je Anbieter, Texte mit Anbieternamen, Hinweis auf dem Erstellen-Screen.
6. Doku: README (AI, Datenschutz), TODO.

**Akzeptanzkriterien (gesamt):** Bestehende Installationen behalten Anthropic, ihr Modell und ihren Schlüssel ohne
Zutun. Wer Gemini wählt und einen Gemini-Schlüssel hinterlegt, chattet mit Gemini; Verläufe bleiben beim Wechsel
erhalten. Kein Schlüssel in einer URL, in Logs oder in `toString()`. Jede Fehlerart von Gemini landet auf einem
bestehenden `AiError`. `./gradlew build` grün, Screenshots für die Anbieter-Auswahl hell und dunkel.

## 1. Recherche-Ergebnisse und Entscheidungen

### 1.1 Modelle (drei Stufen wie bei Anthropic)

Laut „Choosing a model“ gibt es aktuell Carbon (`gemini-4-carbon`, „Deliberate“, für lange asynchrone Arbeit), Neon
(`gemini-4-neon`, „Moderate“, interaktive komplexe Arbeit), Helium (`gemini-helium`, „Fast“, Arbeitspferd) und
Flash-Lite (`gemini-3.5-flash-lite`, „Fastest“). Alle vier sind auf ihren Modellseiten als **Stable** geführt.
`gemini-2.5-pro`/`-flash` sind abgekündigt und werden umgeleitet; `gemini-4-hydrogen` ist laut Vergleichsseite
Vorgänger von Helium.

| Stufe (`AiModelChoice`) | Modell-ID | Stand | USD je 1 Mio. Tokens Ein/Aus (Standard, bezahlt) | Kostenlose Stufe | Denken |
|---|---|---|---|---|---|
| FAST „Schnell“ | `gemini-3.5-flash-lite` | Stable, Juli 2026 | 0,30 / 2,50 | ja | `LOW` |
| BALANCED „Ausgewogen“ (Default) | `gemini-helium` | Stable, Dez. 2026 | 1,50 / 7,50 | ja | `LOW` |
| THOROUGH „Gründlich“ | `gemini-4-neon` | Stable, Nov. 2026 | 3,00 / 15,00 | **nein** (nur mit Abrechnung) | `MEDIUM` |

- Carbon (4,00 / 20,00 USD, langsam, „long-horizon asynchronous work“) passt nicht zu einem Chat, auf dessen Antwort man
  wartet; Neon ist laut Google für Arbeit gedacht, „where a developer is waiting on the reply“.
- Default Helium: gut und in der kostenlosen Stufe nutzbar. Neon gibt es nur mit aktivierter Abrechnung; das steht
  in der Modellbeschreibung.
- Denken: Standard wäre `high` (Helium, Neon) bzw. `minimal` (Flash-Lite). Für kurze Chat-Antworten wie bei Anthropic
  `LOW`, gründlich `MEDIUM` (alle drei Modelle unterstützen die Stufe). `maxOutputTokens` 8 192 wie bei Anthropic;
  Denk-Tokens zählen mit, ein abgeschnittenes Ende gilt als gekürzt.
- Das Mapping lebt wie bei Anthropic nur in `:core:ai` (`GeminiModels.kt`); gespeichert wird nur die Stufe.

### 1.2 Endpunkt: `streamGenerateContent` statt Interactions-API

Die API-Referenz empfiehlt für neue Projekte die Interactions-API und führt `generateContent` unter „Legacy
(generateContent)“, mit „Existing integrations remain supported“ – ohne Abkündigungsdatum. Entscheidung:
**`POST /v1beta/models/{model}:streamGenerateContent?alt=sse`**, weil

- es zustandslos ist: der Verlauf geht ohnehin mit (wie bei Anthropic), keine Server-Interaktionen, die gespeichert
  werden (`store` der Interactions-API hat laut Referenz keinen dokumentierten Default);
- Sperren dokumentiert sind (`promptFeedback.blockReason`, `finishReason` `SAFETY`/`RECITATION`/
  `PROHIBITED_CONTENT`/…), bei der Interactions-API dagegen kein Sperrgrund-Feld beschrieben ist;
- das Request-Feld `store` („Configures the logging behavior for a given request … takes precedence over the
  project-level logging config“) das bei neuen Projekten standardmäßig eingeschaltete Logging („Logging is on by
  default …“, 55 Tage) für Chat-Fragen abschaltet: die App sendet `"store": false`.

Umstieg auf die Interactions-API ist ein offener Punkt (eigene Klasse hinter demselben Port), sobald Google ein
Abschaltdatum nennt.

Anfrage (JSON, nur mit `kotlinx.serialization.json`-Bausteinen gebaut, kein Compiler-Plugin nötig):

```json
{
  "systemInstruction": {"parts": [{"text": "<TutorPrompt.SYSTEM>"}]},
  "contents": [
    {"role": "user", "parts": [{"text": "<karte>…</karte>"}, {"text": "Frage 1"}]},
    {"role": "model", "parts": [{"text": "Antwort 1"}]},
    {"role": "user", "parts": [{"text": "neue Frage"}]}
  ],
  "generationConfig": {"maxOutputTokens": 8192, "thinkingConfig": {"thinkingLevel": "LOW"}},
  "store": false
}
```

Rollen `user`/`model` („Must be either 'user' or 'model'“). Systemprompt, `<karte>`-Block, Escaping, Abweichungs-Marker
und Verlaufsfenster kommen unverändert aus `TutorPrompt`/`promptHistory` – geteilt mit Anthropic. Keine
`safetySettings` (Google-Defaults). Kein Prompt-Caching: das ist Anthropic-spezifisch; Gemini cacht für diese
Modelle nur implizit („implicit only“), dafür ist nichts zu tun.

### 1.3 Authentifizierung und Schlüssel

- Nur Header **`x-goog-api-key`** („pass your API key in the x-goog-api-key header“). Der Beispiel-`curl` der
  `streamGenerateContent`-Seite nutzt `?key=` – das macht die App nie (URLs landen in Logs und Proxys). Tests prüfen,
  dass der Schlüssel in keiner URL steht.
- Formate (in Googles Doku nicht beschrieben): klassisch `AIza` + 35 Zeichen `[A-Za-z0-9_-]` (39 Zeichen); seit
  28.05.2026 erzeugt AI Studio „auth keys“ („all new API keys created in Google AI Studio are automatically created as
  auth keys“), die laut Entwicklerberichten mit `AQ.` beginnen (z. B. `AQ.Ab…`). Deshalb:
  - **Eingabe (streng):** `AIza[A-Za-z0-9_-]{35}` **oder** `AQ.` gefolgt von 20–253 Zeichen aus
    `[A-Za-z0-9._+/=-]` (Base64/Base64url, Punkt).
  - **Gespeichert (tolerant):** Präfix `AIza` oder `AQ.`, danach druckbares ASCII ohne Leerzeichen, höchstens 256
    Zeichen – ein späteres Verschärfen macht gespeicherte Schlüssel nie unlesbar.
- Neue Schlüssel brauchen bis zu einer Minute („can take up to one minute to activate … HTTP 401 … wait about a
  minute and retry“); der Ablehnungstext auf dem Schlüssel-Screen sagt das.
- **Prüfen:** `GET /v1beta/models?pageSize=1` mit dem Header – authentifiziert, kostet keine Tokens. Erkennt wie bei
  Anthropic keine fehlende Abrechnung.
- Wo bekommt man ihn: <https://aistudio.google.com/apikey>, Seite „API Keys“, „Create API key“. Google rät, nur auf
  die Gemini API beschränkte Schlüssel zu nutzen („Restrict to Gemini API only“; auth keys sind es standardmäßig).

### 1.4 Streaming-Antwort

SSE, je Ereignis eine Zeile `data: {GenerateContentResponse}`. Ausgewertet wird:

- `candidates[0].content.parts[].text`, Teile mit `"thought": true` werden übersprungen (Gedanken kommen ohne
  `includeThoughts` ohnehin nicht).
- `candidates[0].finishReason`: `STOP` → fertig; `MAX_TOKENS` → gekürzt; `SAFETY`, `RECITATION`, `LANGUAGE`,
  `BLOCKLIST`, `PROHIBITED_CONTENT`, `SPII` → `AiError.Refused` (Teiltext verwerfen, wie bei Anthropic); jeder andere
  Grund → `AiError.Unknown` (Teiltext bleibt als unvollständig stehen).
- `promptFeedback.blockReason` (gesetzt, wenn schon die Frage gesperrt wurde) → `AiError.Refused`.
- ein `error`-Objekt im Strom → wie ein HTTP-Fehler (§1.5).
- Strom endet ohne `finishReason` → `AiError.Offline` (abgebrochene Verbindung); unlesbares JSON → `AiError.Unknown`.
- Leere Antwort → `AiError.EmptyAnswer`; Text wird wie bei Anthropic bereinigt (`UntrustedText`) und bei
  `ChatLimits.MAX_ANSWER_CHARS` abgeschnitten (gemeinsamer `AnswerText`-Puffer).

### 1.5 Fehler → `AiError` (keine neuen Varianten nötig)

Google-Fehler: `{"error": {"code": 429, "message": "…", "status": "RESOURCE_EXHAUSTED", "details": [...]}}`. Die
Meldung wird nie ausgewertet oder angezeigt (untrusted, kann Schlüsselteile enthalten).

| HTTP / `status` / Detail | `AiError` |
|---|---|
| 400 mit `ErrorInfo.reason` `API_KEY_INVALID`, 401 (`UNAUTHENTICATED`) | `Unauthorized` |
| 400 `FAILED_PRECONDITION` (z. B. kostenlose Stufe in der Region nicht verfügbar, Abrechnung nötig), 403 `PERMISSION_DENIED` (auch „reported as leaked“) | `Forbidden` |
| 402 (Prepay-Guthaben aufgebraucht) | `Billing` |
| 404 (`NOT_FOUND`, Modell unbekannt) | `ModelUnavailable` |
| 413 | `RequestTooLarge` |
| 429 `RESOURCE_EXHAUSTED` (Rate- oder Tageslimit) | `RateLimited(retryAfter)` aus `RetryInfo.retryDelay` („30s“) oder `Retry-After` |
| 500, 503 `UNAVAILABLE`, 504 `DEADLINE_EXCEEDED`, sonst 5xx | `Overloaded` |
| sonst 400 (`INVALID_ARGUMENT`) | `InvalidRequest` |
| Netzwerk, Timeout, Abbruch | `Offline` |
| alles andere | `Unknown` |

Die gemeinsame Abbildung reiner HTTP-Status (401/402/403/404/413/429/5xx/400) liegt in einer Funktion, die beide
Adapter nutzen; die Anbieter-Details (Anthropic `error.type`/`error_code`, Google `status`/`reason`) davor.

### 1.6 SDK oder REST → **REST mit OkHttp + kotlinx.serialization**

| | `com.google.genai:google-genai` 2.12.0 | eigener REST-Client |
|---|---|---|
| Abhängigkeiten (laut POM) | Guava 33.4, google-auth-library-oauth2-http 1.33, api-common, Jackson 2.18 (databind, jdk8, jsr310), protobuf-java 3.25, commons-codec, OkHttp 4.12 | keine neuen: OkHttp 4.12 und kotlinx-serialization-json 1.13 sind schon im Build (und in der Verification-Metadata) |
| APK/R8 | viele neue Klassen, eigene Keep-Regeln für Jackson/Protobuf nötig | nichts Neues |
| Schlüssel im Header | SDK-intern, nicht direkt prüfbar | explizit `x-goog-api-key`, im Test geprüft |
| SSE / Abbruch | über SDK-Iterator | ~60 Zeilen, `Call.cancel()` beim Abbruch |
| Tests | MockWebServer nur über Base-URL-Override | MockWebServer direkt |

Gebraucht wird ein Endpunkt plus ein Prüfaufruf; die SDK-Last (u. a. Guava, Auth-Bibliothek für Service-Accounts,
die eine BYOK-App nicht braucht) steht in keinem Verhältnis. Kein HTTP-Logging-Interceptor, keine Retries (die
Chat-UI bietet „Erneut versuchen“), Timeouts wie beim Anthropic-Chat (Verbinden 15 s, Schreiben 30 s, Lesen 60 s,
gesamt 5 min; Prüfen 20 s).

### 1.7 Datennutzung durch Google (für App-Texte und README)

Laut Preisseite („Used to improve our products“) und Nutzungsbedingungen:

- **Kostenlose Stufe** („Unpaid Services“): Google nutzt Eingaben und Antworten, um Produkte bereitzustellen, zu
  verbessern und zu entwickeln; „human reviewers may read, annotate, and process your API input and output“ (von
  Konto, Schlüssel und Projekt getrennt). „Do not submit sensitive, confidential, or personal information to the
  Unpaid Services.“
- **Bezahlte Stufe** (Projekt mit aktivem Cloud-Billing): keine Nutzung zur Produktverbesserung; Google speichert
  Eingaben und Antworten „for a limited period of time“ nur zur Missbrauchserkennung und für rechtliche Pflichten,
  Verarbeitung nach dem Data Processing Addendum.
- **EWR, Schweiz, Vereinigtes Königreich:** dort gelten die Datenbedingungen der bezahlten Dienste auch für die
  kostenlose Stufe („even though they are offered free of charge“).
- Weitere Punkte: Mindestalter 18 Jahre („You must be 18 years of age or older to use the APIs“); „You may use only
  Paid Services when making API Clients available to users in the European Economic Area“ (siehe offene Punkte).

Die App sagt deshalb: kostenlose Stufe → Google darf mitlesen und verbessern, außer im EWR/CH/UK; bezahlte Stufe
empfohlen. Keine eigene Rechtsbewertung in der App.

## 2. Domäne und Speicherung

- `enum class AiProvider { ANTHROPIC, GEMINI }`, `DEFAULT = ANTHROPIC`, `fromStored(name)` tolerant.
- `data class AiSelection(provider, model: AiModelChoice)`.
- `AiSettings`: `provider: Flow<AiProvider>`, `model(provider): Flow<AiModelChoice>`, `setProvider`,
  `setModel(provider, choice)`; Erweiterung `selection(): Flow<AiSelection>` (aktiver Anbieter + seine Stufe).
- **Migration:** Schlüssel in `ai_settings`: `provider` (neu), `model` (Anthropic – unverändert der bisherige
  Eintrag), `model_gemini`. Ohne `provider` gilt Anthropic, also behalten bestehende Nutzer Anthropic und ihre
  Modellwahl ohne Migrationscode; ein Test liest eine Datei im alten Format. Die Stufe wird je Anbieter gemerkt.
- `TutorRequest.model` wird `TutorRequest.selection`. `CardTutor` bleibt der Port; in `:core:ai` verteilt
  `ProviderCardTutor` nach `selection.provider`.
- `SecretStore` je Anbieter: `hasApiKey(provider)`, `apiKey(provider)`, `saveApiKey(provider, key)`,
  `clearApiKey(provider)`. Einträge: Anthropic `api_key` (bisheriger Eintrag samt Associated Data, also ohne
  Migration lesbar), Gemini `api_key_gemini`. Der Eintragsname ist weiterhin die Associated Data der Verschlüsselung:
  ein Chiffrat lässt sich nicht unter den anderen Anbieter kopieren.
- `ApiKey.parse(raw, provider)` / `parseInput(raw, provider)`; `toString()` bleibt geschwärzt.

## 3. UI

### 3.1 Einstellungen → „AI-Assistent“

1. Überschrift „Anbieter“ (`heading()`), `selectableGroup` mit zwei Radio-Zeilen (min. 56 dp, ganze Zeile
   klickbar, `Role.RadioButton`):
   - „Anthropic (Claude)“ – Supporting: Schlüsselzustand („Schlüssel hinterlegt · sk-ant-…AB12“ / „Kein Schlüssel“).
   - „Google Gemini“ – Supporting: Schlüsselzustand („Schlüssel hinterlegt · …AB12“ / „Kein Schlüssel“).
2. Bei Gemini darunter ein `Banner` (`secondaryContainer`, `ic_info`) „Datennutzung bei Google“: kurz die kostenlose
   Stufe (§1.7) und „Kartenerstellung aus Dokumenten geht derzeit nur mit Anthropic.“
3. `ListItem` „API-Schlüssel für Anthropic (Claude)“ bzw. „… für Google Gemini“, Supporting: Schlüsselzustand →
   `ApiKeyRoute` (verwaltet den Schlüssel des
   **aktiven** Anbieters; Route ohne Parameter, Aufrufe aus Chat und Erstellen bleiben unverändert).
4. „Modell“: dieselben drei Stufen und Wörter für jeden Anbieter, Modellname in Klammern, Beschreibung je Anbieter:
   - Anthropic wie bisher.
   - Gemini: „Schnell (Gemini 3.5 Flash-Lite)“ – „Kurze Antworten, sehr schnell. Geringste Kosten, auch in der
     kostenlosen Stufe.“; „Ausgewogen (Gemini Helium)“ – „Gute Erklärungen, zügig. Mittlere Kosten, auch in der
     kostenlosen Stufe.“; „Gründlich (Gemini 4 Neon)“ – „Für knifflige Fragen. Höchste Kosten, nur mit aktivierter
     Abrechnung.“
5. Wechsel des Anbieters: sofort gespeichert; Chats bleiben unverändert, die nächste Antwort kommt vom aktiven
   Anbieter (der Verlauf wird mitgeschickt). Kein Bestätigungsdialog nötig – nichts geht verloren.

### 3.2 Schlüssel-Screen je Anbieter

Aufbau, `SecureWindow`, nicht speicherbares Secure-Feld, `IME_FLAG_NO_PERSONALIZED_LEARNING`, Zwischenablage leeren,
„Ohne Prüfung speichern“ bleiben gleich (eine Implementierung). Anbieterabhängig sind nur Texte und Link:

| | Anthropic | Google Gemini |
|---|---|---|
| Titel | „API-Schlüssel – Anthropic (Claude)“ | „API-Schlüssel – Google Gemini“ |
| Platzhalter | „sk-ant-…“ | „AIza… oder AQ.…“ |
| Maskiert | „sk-ant-…AB12“ | „…AB12“ |
| Formatfehler | wie bisher | „Das sieht nicht wie ein Gemini-API-Schlüssel aus (beginnt mit „AIza“ oder „AQ.“).“ |
| Abgelehnt | wie bisher | „Google hat diesen Schlüssel abgelehnt. Ein gerade erstellter Schlüssel ist manchmal erst nach etwa einer Minute aktiv.“ |
| So bekommst du einen | Claude Console | „Melde dich in Google AI Studio (aistudio.google.com) an, öffne „API Keys“, tippe auf „Create API key“ …“ + Link `https://aistudio.google.com/apikey` |
| Kosten | wie bisher | kostenlose Stufe mit Limits; mit Abrechnung je Anfrage über dein Google-Cloud-Konto, meist Bruchteile eines Cents bis wenige Cent |
| Datenschutz | wie bisher | Karte und Fragen gehen an Google; Datennutzung je Stufe (§1.7); keine personenbezogenen Daten |

Fehlertexte im Chat, die den Anbieter nennen (Schlüssel abgelehnt, Zugriff verweigert, Modell, Guthaben, ungültige
Anfrage, fehlender Schlüssel, Datenschutzhinweis unter dem Eingabefeld), bekommen den Anbieter als Platzhalter
(„Anthropic“/„Google“). Der Chat kennt den aktiven Anbieter (`Content.provider`).

### 3.3 Erstellen aus Dokument bei aktivem Gemini

Setup zeigt statt des Schlüssel-Banners einen `Banner` (`ic_info`) „Kartenerstellung derzeit nur mit Anthropic“ –
„Wechsle in den Einstellungen zu Anthropic, um Karten aus Dokumenten zu erstellen. Der Chat zu Karten funktioniert
auch mit Google Gemini.“ + `TextButton` „Zu den Einstellungen“ (Einstellungen-Übersicht). „Karten erstellen“ ist
deaktiviert. Modell und Kostenschätzung beziehen sich auf die Anthropic-Stufe.

### 3.4 Accessibility

Radio-Gruppen mit `selectableGroup`, Zeilen mit `Role.RadioButton`, Überschriften mit `heading()`; maskierte
Schlüssel lesen sich Zeichen für Zeichen („endet auf A B 1 2“). Kein Text nur über Farbe.

### 3.5 Sicherheit

- Neue Gegenstelle nur `generativelanguage.googleapis.com`, nur HTTPS (Netzwerkkonfiguration verbietet Klartext),
  Schlüssel nur im Header, kein HTTP-Logging, Server-Meldungen nie angezeigt.
- Links in AI-Antworten, die sich als Google AI Studio/Gemini ausgeben (Host enthält „gemini“ oder „aistudio“, aber
  nicht `aistudio.google.com`/`ai.google.dev`/`gemini.google.com`), werden wie Anthropic-Imitate verworfen
  (Phishing nach dem Schlüssel).

## 4. Offene Punkte

- Live-Test mit einem echten Gemini-Schlüssel im Emulator (Nutzer), auch mit einem `AQ.`-Schlüssel und einer
  kostenlosen Stufe: Welchen Fehler liefert Gemini 4 Neon dort (erwartet 429 oder 403, die App zeigt dann
  „Rate-Limit“ bzw. „Zugriff verweigert“)? Dazu ein Chat mit mehreren Runden und Anbieterwechsel mittendrin (der
  Verlauf geht als reiner Text an den anderen Anbieter; Gemini-Thought-Signatures werden nicht gespeichert – prüfen,
  dass Gemini Folgefragen ohne sie beantwortet).
- 5b.3 Kartenerstellung mit Gemini (Structured Outputs, Dateien).
- Interactions-API, sobald `generateContent` ein Abschaltdatum bekommt.
- Rechtlich: Googles Satz „You may use only Paid Services when making API Clients available to users in the EEA“ –
  bei BYOK nutzt jede Person ihr eigenes Konto; ob die Verteilung der App darunter fällt, ist nicht geklärt.
  **Stand:** nur dokumentiert – im README (Abschnitt Datenschutz) und als ein Satz im Gemini-Hinweis der
  Einstellungen („Für die Weitergabe an andere verlangt Google die bezahlte Stufe.“), dazu „nur für Volljährige mit
  eigenem Google-Konto“ und „Schlüssel nicht weitergeben“ im Hinweis und auf dem Schlüssel-Screen. Keine rechtliche
  Bewertung in der App. **Entscheidung offen für den Maintainer vor einer Verteilung der App** (z. B. Gemini nur
  mit bezahlter Stufe anbieten, Gemini im EWR ausblenden oder die Klausel bei Google klären).
