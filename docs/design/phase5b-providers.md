# Phase 5b – Weitere AI-Anbieter: Google Gemini und OpenAI (5b.1, 5b.2, 5b.3)

Gilt für TODO 5b.1 (Anbieter-Auswahl, Schlüssel je Anbieter), 5b.2 (Gemini-Adapter hinter `CardTutor`, Chat) und
5b.3 (Kartenerstellung aus Dokumenten mit Gemini, §5). Ergänzt
`phase4-ai-ui.md` (Schlüssel-Screen, Chat, Fehlertexte); dessen Grundsätze (Schlüssel nie im UiState, `FLAG_SECURE`,
untrusted AI-Text) gelten unverändert für jeden Anbieter. OpenAI folgt in §6 denselben Entscheidungen.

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

~~Sperre mit Hinweis „Kartenerstellung derzeit nur mit Anthropic“~~ – seit 5b.3 entfallen; das Setup nutzt den
aktiven Anbieter (§5.6).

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
- 5b.3: Live-Test der Kartenerstellung mit echtem Gemini-Schlüssel (§5.9).
- Interactions-API, sobald `generateContent` ein Abschaltdatum bekommt.
- Rechtlich: Googles Satz „You may use only Paid Services when making API Clients available to users in the EEA“ –
  bei BYOK nutzt jede Person ihr eigenes Konto; ob die Verteilung der App darunter fällt, ist nicht geklärt.
  **Stand:** nur dokumentiert – im README (Abschnitt Datenschutz) und als ein Satz im Gemini-Hinweis der
  Einstellungen („Für die Weitergabe an andere verlangt Google die bezahlte Stufe.“), dazu „nur für Volljährige mit
  eigenem Google-Konto“ und „Schlüssel nicht weitergeben“ im Hinweis und auf dem Schlüssel-Screen. Keine rechtliche
  Bewertung in der App. ~~Entscheidung offen~~ **Entschieden (Maintainer, 12/2026, „Option a“):** die kostenlose
  Stufe bleibt möglich, aber nur nach einer einmaligen, aktiven Bestätigung durch die Nutzerin bzw. den Nutzer – §4.1.

### 4.1 Bestätigung der Gemini-Bedingungen

Quelle: [Gemini API Additional Terms of Service](https://aistudio.google.com/docs/terms) („Effective March 23,
2026“; `ai.google.dev/gemini-api/terms` leitet per 301 dorthin; abgerufen am 23.12.2026, HTTP 200). Maßgebliche
Stellen: „You must be 18 years of age or older to use the APIs“ (Age Requirements); „You may use only Paid Services
when making API Clients available to users in the European Economic Area, Switzerland, or the United Kingdom“; bei
Unpaid Services nutzt Google Inhalte „to provide, improve, and develop Google products and services and machine
learning technologies“ und „human reviewers may read, annotate, and process your API input and output“; für Nutzende
im EWR, in der Schweiz und im UK gelten die Datenregeln der Paid Services für alle Dienste.

**Text** (`gemini_consent`, Checkbox-Beschriftung):
„Ich bin mindestens 18 Jahre alt, nutze meinen eigenen Gemini-API-Schlüssel und habe die Nutzungsbedingungen der
Gemini API gelesen. Mir ist bekannt: Für Nutzende im EWR, in der Schweiz und im Vereinigten Königreich sieht Google nur
die kostenpflichtige Stufe vor. Anderswo kann Google in der kostenlosen Stufe meine Eingaben zur Verbesserung seiner
Dienste nutzen und von Menschen lesen lassen.“ Darunter der Link „Nutzungsbedingungen öffnen · aistudio.google.com“
(`GeminiTerms.URL`). Gegenüber dem Vorschlag präzisiert: Googles Datennutzung der kostenlosen Stufe gilt laut den
Bedingungen gerade *nicht* im EWR/CH/UK, deshalb „anderswo“.

**Speicherung:** `GeminiConsent` (`:core:domain`), `DataStoreGeminiConsent` in `ai_settings`:
`gemini_terms_version` (= `GeminiTerms.VERSION`, das Gültigkeitsdatum der Bedingungen, `2026-03-23`) und
`gemini_terms_confirmed_at` (Epoch-Millisekunden). Bestätigt ist nur der aktuelle Stand: Ändert sich
`GeminiTerms.VERSION`, wird erneut gefragt. **Löschen des Gemini-Schlüssels löscht die Bestätigung** (ein neuer
Schlüssel, evtl. einer anderen Person auf demselben Gerät, bestätigt neu); Löschen eines anderen Schlüssels lässt
sie stehen.

**Schlüssel-Screen (Gemini, nicht bestätigt):** unter dem Eingabefeld die Checkbox-Zeile (ganze Zeile `toggleable`,
Rolle Checkbox, min. 48 dp, Text als Beschriftung) und der Link (eigener Fokus). „Prüfen und speichern“, „Erneut
versuchen“ und „Ohne Prüfung speichern“ bleiben deaktiviert, bis angekreuzt ist; auch das ViewModel speichert ohne
Häkchen nichts. Erst ein erfolgreich gespeicherter Schlüssel speichert die Bestätigung (Ankreuzen allein nicht).
Ist bereits bestätigt (z. B. beim Ersetzen), erscheint keine Checkbox. Screenshot `api_key_gemini_terms`.

**Bestehende Schlüssel:** Wer vor dieser Version einen Gemini-Schlüssel gespeichert hat, sieht im Chat statt des
Eingabefelds (und ohne Vorschläge) bzw. beim Erstellen/Fortsetzen über dem Start-Knopf die Karte „Bedingungen von
Google einmal bestätigen“ mit derselben Checkbox und „Bestätigen“ (immer aktiv; ohne Häkchen erscheint „Bitte zuerst
das Kästchen ankreuzen.“ als Live-Region). Bis dahin senden Chat und Erstellung nichts an Google (geprüft in den
ViewModels, nicht nur in der Oberfläche). Im Chat nimmt die Karte höchstens 60 % des Fensters ein und scrollt.
Screenshot `chat_gemini_terms`. Ausgenommen: das Löschen liegengebliebener Uploads beim Start (nur Kennungen, keine
Inhalte) und „Prüfen“ des gespeicherten Schlüssels (nur der Schlüssel).

**Grenzen:** Die Bestätigung dokumentiert, worauf hingewiesen wurde; sie ist keine Rechtsberatung und keine Gewähr,
dass der Betreiber oder die Nutzung rechtlich abgesichert ist. Das Alter wird nicht geprüft.


## 5. Kartenerstellung aus Dokumenten mit Gemini (5b.3)

Ergänzt `phase5-import-ui.md` §3 (Ablauf, Prüfliste, Speichern bleiben gleich). Quellen (abgerufen am 22.12.2026):

- Files API (Upload-Protokoll, Grenzen, Ablauf): <https://aistudio.google.com/docs/files>, Ressource `File`
  (`name`, `state`, `expirationTime`): <https://aistudio.google.com/api-reference/files>
- Dokumente/PDF: <https://aistudio.google.com/docs/document-processing>
- `generateContent`-Felder (`responseMimeType`, `responseJsonSchema`, `fileData`, `FinishReason`, `BlockReason`,
  `thinkingConfig`, `store`): <https://aistudio.google.com/docs/api-reference/generate-content>,
  <https://aistudio.google.com/api-reference/generate-content/generate-content>
- Strukturierte Ausgabe (Schema-Teilmenge): <https://aistudio.google.com/docs/structured-output>
- Caching: <https://aistudio.google.com/docs/caching>; Preise: <https://aistudio.google.com/docs/pricing>
- Rate-Limits: <https://aistudio.google.com/docs/rate-limits>; Modelle: <https://aistudio.google.com/docs/models>,
  <https://aistudio.google.com/docs/models/gemini-3.5-flash-lite>
- Interactions-API und `generateContent`: <https://aistudio.google.com/docs/migrate-to-interactions>

### 5.1 Recherche

| Thema | Befund |
|---|---|
| Upload | Resumable: `POST /upload/v1beta/files` mit `x-goog-api-key`, `X-Goog-Upload-Protocol: resumable`, `X-Goog-Upload-Command: start`, `X-Goog-Upload-Header-Content-Length`, `X-Goog-Upload-Header-Content-Type`, JSON `{"file":{"display_name":…}}`; die Upload-URL steht im Antwort-Header `x-goog-upload-url`. Dann an diese URL `X-Goog-Upload-Offset: 0`, `X-Goog-Upload-Command: upload, finalize` mit den Bytes; Antwort `{"file":{"name":"files/…","uri":…,"state":…}}`. Googles Beispiel sendet den Schlüssel nur beim Start. |
| Grenzen | PDF höchstens 50 MB und 1 000 Seiten; 20 GB je Projekt, 2 GB je Datei. Unsere Grenzen (32 MiB, 150 Seiten) liegen darunter. |
| Ablauf | „Files are automatically deleted after 48 hours.“ Löschen: `DELETE /v1beta/files/{id}`; Liste: `GET /v1beta/files`. Ids: `files/` + bis zu 40 Zeichen `[a-z0-9-]`. |
| Zustand | Neue Dateien sind zunächst `PROCESSING`; „Wait until the file state changes to `ACTIVE` before you reference it“; `FAILED` = Verarbeitung gescheitert. |
| PDF-Tokens | Gemini 3/4: etwa 560 Tokens je Seite bei der Standard-Auflösung `medium` (280 `low`, 1 120 `high`). |
| Strukturierte Ausgabe | `generationConfig.responseMimeType: "application/json"` + `responseJsonSchema` (`responseSchema` ist das ältere OpenAPI-Format). Dokumentierte Teilmenge: `type`, `properties`, `required`, `additionalProperties`, `enum`, `items`, `anyOf`, `minItems`/`maxItems`, …; `$ref` nur mit Beispielen für Rekursion (`"#"`), `$defs` mit benannten Verweisen und `const` sind nicht beschrieben; „Very large or deeply nested schemas may be rejected“ (400). |
| Abbruch-Gründe | `FinishReason` u. a. `STOP`, `MAX_TOKENS`, `CONTINUATION` (Grenze je Anfrage erreicht, Antwort unvollständig), Filter `SAFETY`, `RECITATION`, `LANGUAGE`, `BLOCKLIST`, `PROHIBITED_CONTENT`, `SPII`; `promptFeedback.blockReason` sperrt schon die Anfrage. |
| Ausgabe | Helium/Neon und Flash-Lite: 1 M Kontext, 64 K Ausgabe-Tokens; Denk-Tokens zählen zur Ausgabe. |
| Caching | Implizit, standardmäßig an („enabled by default on all Gemini 2.5 and newer models“), ab 4 096 Eingabe-Tokens, gemeinsamer Präfix am Anfang, Anfragen zeitnah, `system_instruction`/`thinking_level` gleich; gecachte Tokens kosten 95 % weniger (Gemini 4). Best effort, kein garantierter Treffer. **Explizites Caching (`cachedContents`) gibt es für diese Modelle nicht** („implicit only“). Ab **12.01.2027** kostet das Schreiben in den Cache bei Gemini-4-Modellen das 1,25-Fache des Eingabepreises. |
| Preise (USD je MTok, bezahlt) | Flash-Lite 0,30 Ein / 0,03 Cache / 2,50 Aus; Helium 1,50 / 0,075 / 7,50; Neon 3,00 / 0,15 / 15,00. Kostenlose Stufe: Flash-Lite und Helium ja, Neon „Not available“. |
| Rate-Limits | Je Projekt, nicht je Schlüssel; Werte je Modell nennt die Seite für diese Modelle nicht (in AI Studio einsehbar). Überschreitung: 429 `RESOURCE_EXHAUSTED` mit `RetryInfo`. |

### 5.2 Entscheidungen

- **Endpunkt** wie im Chat `streamGenerateContent?alt=sse` (§1.2). **Gestreamt** statt `generateContent`: ein
  Abschnitt mit bis zu 32 000 Ausgabe-Tokens dauert Minuten; ohne Strom stünde die Verbindung so lange still (lange
  Lese-Timeouts nötig), mit Strom gelten dieselben Grenzen und derselbe SSE-Leser wie im Chat (Zeile/Ereignis 1 MiB,
  Antwort 16 MiB), und ein abgebrochener Strom ist als solcher erkennbar (kein `finishReason` → `Offline`).
- **Anfrage** je Abschnitt: `systemInstruction` = `GeneratorPrompt.system(mix)` (gleiche Regeln samt Kartenart wie bei
  Anthropic), Nutzer-Inhalt = PDF als `fileData {mimeType: application/pdf, fileUri}` **vor** der
  Abschnittsanweisung (gemeinsamer Präfix für das implizite Caching) bzw. der escapte `<dokument>`-Block;
  `generationConfig`: `maxOutputTokens` 32 000, `responseMimeType` `application/json`, `responseJsonSchema`,
  `thinkingConfig.thinkingLevel` `MEDIUM` (wie Effort medium bei Anthropic, in allen Anfragen eines Laufs gleich);
  `"store": false`; keine `safetySettings`. `store` ist ein Feld von `generateContent` (Referenz: „Optional.
  Configures the logging behavior for a given request. If set, it takes precedence over the project-level logging
  config.“, <https://aistudio.google.com/api-reference/generate-content/generate-content>); geprüft 12/2026.
- **Schema**: eine Quelle (`GeneratorPrompt`). Für Gemini wird daraus eine Variante **abgeleitet**, in der `$ref` auf
  `#/$defs/flag` eingesetzt und `$defs` entfernt ist – nur dokumentierte Schlüsselwörter. `enum` mit einem Wert statt
  `const` gilt schon heute für beide; `anyOf` steht ohne Geschwister-`type`.
- **Caching**: nur implizit (anders geht es nicht). Für mehrere Abschnitte einer PDF heißt das: Systemprompt +
  Dokument vorn, Abschnitte nacheinander ohne Pause. Kein `cachedContents` (für diese Modelle nicht verfügbar).
- **Upload**: einmal je Lauf, Bytes aus der privaten Kopie gestreamt, Anzeigename = deren Zufallsname (nie der
  Dateiname der Nutzerin bzw. des Nutzers). Die Upload-URL aus `x-goog-upload-url` wird nur verwendet, wenn sie
  **HTTPS mit Host `generativelanguage.googleapis.com`** ist (genau Schema, Host und Port der Basis-URL), den Pfad
  `/upload/v1beta/files` und ein nicht leeres `upload_id` hat; sonst
  Abbruch (`Unknown`), nichts wird gesendet. An die Upload-URL geht **kein** Schlüssel (wie Googles Beispiel; die
  Sitzung steckt in der URL). Die Datei-id muss `files/[a-z0-9-]{1,40}` sein, sonst Abbruch; `fileUri` baut die App
  selbst aus der Produktions-URL und der id (keine Server-URL wird weitergereicht). Danach wird `GET
  /v1beta/files/{id}` alle 2 s abgefragt, bis `ACTIVE` (höchstens 2 min → `Overloaded`, wiederholbar; `FAILED` →
  `InvalidRequest`). Ist die Antwort des Finalisierens unlesbar, kennt die App keine id: die Datei bleibt bis zu
  Googles automatischem Löschen nach 48 h liegen.
- **Fehler/Ende eines Abschnitts**: HTTP-Fehler und `error`-Objekte im Strom über die geteilte `geminiError`
  (inkl. `PaidTierRequired` für Neon ohne Abrechnung, `RateLimited` mit `RetryInfo`), `STOP` → JSON,
  `MAX_TOKENS` (oder Text über 1 Mio. Zeichen) → gekürzt → einmal halbieren (gemeinsame Logik). `CONTINUATION`
  (Grenze je Anfrage erreicht) mit `continuationToken` im Kandidaten → dieselbe Anfrage mit dem Token auf oberster
  Ebene erneut, gleiche `contents` und gleiches `maxOutputTokens` (zählt über alle Teilanfragen), der JSON-Text wird
  angehängt; höchstens 3 Fortsetzungen, dann wie `MAX_TOKENS` halbieren; ohne Token ebenso. Referenz: Anfragefeld
  `continuationToken` („resume generation from a previous … response that stopped with `finish_reason` set to
  `CONTINUATION`“; „`contents` … must identically replicate the prompt“; „`max_output_tokens` is cumulative across
  continuation hops“) und Antwortfeld `continuationToken` („returned when `finish_reason` is `CONTINUATION`“),
  <https://aistudio.google.com/api-reference/generate-content/generate-content>. Ob das Antwortfeld am Kandidaten
  oder an der Antwort hängt, sagt die Seite nicht eindeutig; die App liest es am Kandidaten (im Live-Test prüfen).
  Filter-Gründe und `promptFeedback.blockReason` → abgelehnt (Abschnitt übersprungen), sonst `Unknown`.
- **Gemeinsame Lauf-Logik** (`ChunkedGeneration`): Abschnitte, Halbieren, Kartenprüfung (`readGeneratedCards`),
  Kartenlimit, 404 mit Datei → `DocumentUnavailable`, Upload-Rahmen (Start der Sitzung abbrechbar, Finalisieren nicht abbrechbar, vermerken, Löschen im
  `finally` mit `NonCancellable`) – vorher in `AnthropicDeckGenerator`, jetzt anbieterneutral; die Adapter liefern nur
  Upload, Anfrage und Löschen. `ProviderDeckGenerator` verteilt nach `GenerationRequest.selection.provider`
  (wie `ProviderCardTutor`).
- **HTTP**: eigener OkHttp-Client für die Erstellung (Verbinden 15 s, Schreiben 60 s, Lesen 120 s, gesamt 20 min wie
  `AnthropicClients.forGeneration`), keine Redirects, keine Retries, kein Logging; Abbruch der Collection bricht den
  laufenden `Call` ab.

### 5.3 Lebenszyklus der Datei

1. Hochgeladen wird erst nach „Karten erstellen“ (Schätzung lokal, §5.7).
2. Der Start der Upload-Sitzung ist abbrechbar (er legt noch keine Datei an); das Finalisieren läuft `NonCancellable`
   und ohne Wiederholung: seine id erreicht immer das Löschen.
3. Direkt danach wird die id in `PendingUploads` **mit Anbieter** vermerkt (DataStore: Anthropic wie bisher
   `pending_upload_ids`, Gemini `pending_upload_ids_gemini`, je `id@epochSekunden`).
4. Löschen im `finally` (Erfolg, Fehler, Abbruch) mit `NonCancellable`; 200 oder 404 → id vergessen, sonst bleibt sie.
5. Reste löscht `StartupCleanup` beim nächsten App-Start (und jeder Lauf vorher) **je Anbieter mit dessen
   Schlüssel** (`ProviderUploadCleaner`); ohne Schlüssel bleibt die id. Ids älter als der Ablauf (Anthropic 24 h,
   Gemini 48 h) werden nur vergessen. Gespeicherte ids, die nicht dem Format entsprechen, werden vergessen und nie in
   eine URL gesetzt.
6. Netz: Googles automatisches Löschen nach 48 h.

### 5.4 Datenschutz-Texte

- Setup (Gemini): „Das Dokument wird zur Erstellung an Google gesendet; hochgeladene PDFs werden danach gelöscht,
  spätestens nach 48 Stunden automatisch. In der kostenlosen Stufe darf Google Dokument und Karten zur Verbesserung
  seiner Produkte nutzen und von Menschen lesen lassen – außer im EWR, in der Schweiz und im Vereinigten Königreich.
  Lade nur Material hoch, das du weitergeben darfst, und keine personenbezogenen Daten.“ Darunter `gemini_terms`
  (volljährig, eigener Schlüssel).
- Setup (Anthropic): unverändert.
- Schlüssel-Screen Gemini (`api_key_privacy_body_gemini`): ergänzt „bei „Aus Dokument erstellen“ das gewählte
  Dokument – erst wenn du die Erstellung startest“.
- Einstellungen: der Satz „Karten aus Dokumenten erstellen geht derzeit nur mit Anthropic.“ entfällt.

### 5.5 Rate-Limits

Ein 429 in Abschnitt i beendet den Lauf mit `ChunkFailed(i, RateLimited(retryDelay))` → `Paused` mit Countdown
(höchstens 60 s, F.5), „Erneut versuchen“ setzt bei Abschnitt i fort (vorherige Karten bleiben; eine PDF wird erneut
hochgeladen, Hinweis wie bisher), höchstens 3 Wiederholungen je Abschnitt. Ein 429 mit Free-Tier-Kontingent 0
(Neon ohne Abrechnung) → `PaidTierRequired` → `Failed` mit Weg zur Modellwahl. Der Kosten-Hinweis sagt, dass die
Limits der kostenlosen Stufe einen Lauf unterbrechen können.

### 5.6 UI

- Setup nutzt den **aktiven Anbieter**: Modell-Stufen mit Gemini-Namen und -Beschreibungen, vorbelegt mit der Stufe des
  Anbieters; Schlüssel des Anbieters (sonst Hinweis „Hinterlege deinen {Google}-API-Schlüssel …“); Kostenschätzung mit
  Gemini-Preisen („über dein Google-Konto“, Hinweis: Preise aus US-Dollar umgerechnet, kostenlose Stufe kostet nichts,
  ihre Limits können den Lauf unterbrechen); Datenschutz §5.4.
- Fehlertexte in Pause/Fehlschlag nennen den Anbieter des Laufs („bei Google nicht mehr vorhanden“).
- Die Sperre aus §3.3 und ihre Texte entfallen.

### 5.7 Kostenschätzung

`estimateGeneration(size, pdfPageTokens)`: PDF-Seite bei Gemini **560** Tokens (Anthropic weiter 4 500), sonst gleiche
Formel (erste Anfrage schreibt das Dokument in den Cache, weitere lesen es). Preise `ModelPricing.geminiPrice`:
Cache-Lesen 0,1× (Gemini 4: 95 % Rabatt; für Flash-Lite laut Preisseite 0,03 = 0,1×), Cache-Schreiben bei Helium/Neon
1,25× Eingabe (gilt ab 12.01.2027; vorsichtig schon jetzt eingerechnet), bei Flash-Lite 1×. Text: jeder Abschnitt
einmal. Die kostenlose Stufe wird nicht gesondert angezeigt (die App kennt die Stufe nicht). Beispiel 82 Seiten mit
Helium: Dokument ≈ 46 000 Tokens, 5 Abschnitte → ≈ 0,9 USD erwartet. Googles impliziter Cache ist nicht garantiert
(„no guaranteed retention window or cost savings“, docs/caching): die **Obergrenze** rechnet deshalb damit, dass
jede Anfrage ihn verfehlt und das Dokument neu schreibt (Cache-Lesen zum Schreibpreis), die Untergrenze mit Treffern.
150 Seiten mit Helium: erwartet ≈ 1,6 USD, ohne Treffer ≈ 2,65 USD → Anzeige 0,80–3,70 €.

### 5.8 Tests (MockWebServer)

Upload Start + Finalisieren (Header, kein Schlüssel an die Upload-URL), fremder Host/HTTP in `x-goog-upload-url` →
nichts gesendet, Warten auf `ACTIVE`; Anfrage-Body (Schema ohne `$ref`, Kartenart-Zeile, `fileData`, `store: false`,
`thinkingLevel`, Präfix gleich); Strom-Auswertung (JSON über viele Ereignisse, Gedanken ausgelassen, Fehler mitten im
Strom); Safety-Block → übersprungen; `MAX_TOKENS` → Halbieren; `CONTINUATION` mit Token (Fortsetzung, mehr als 3 →
Halbieren, ohne Token → Halbieren); 403 auf die Datei → `DocumentUnavailable`, 403 mit `API_KEY_*` bzw. ohne Datei →
`Forbidden`; Upload-URL nur mit Pfad und `upload_id`; 429 frei vs. nur bezahlt; 5xx; Abbruch → Löschen (auch während
Upload und Warten auf `ACTIVE`), Abbruch beim Sitzungsstart sendet nichts; Reste je Anbieter beim Start; Redirects.

### 5.9 Offen

- Live-Test mit echtem Schlüssel (kostenlose und bezahlte Stufe): Upload-Antwort (Zustand gleich `ACTIVE`?), wie
  Google eine abgelaufene/gelöschte Datei in einer Anfrage meldet (404 → `DocumentUnavailable`; ein 403
  `PERMISSION_DENIED` ohne `API_KEY_*`-Grund in einer Anfrage mit Datei gilt ebenfalls als `DocumentUnavailable` –
  **im Live-Test bestätigen**; 400 würde als `InvalidRequest` enden), ob `responseJsonSchema` das abgeleitete Schema
  ohne Änderung annimmt, wo `continuationToken` in der Antwort steht, Free-Tier-Limits bei 150 Seiten.
- Interactions-API (§1.2), sobald `generateContent` ein Abschaltdatum bekommt.

### 5.10 Robuste Läufe und Fortsetzen (F.13, alle Anbieter)

**Live-Test 12/2026** (Gemini Helium, kostenlose Stufe, PDF mit 8 Seiten, Gemischt): der Lauf hielt viermal mit „Zu
viele Anfragen“/„Überlastet“; beim vierten Mal gab es kein „Erneut versuchen“ mehr, alles (Setup, Modell, Kartenart,
PDF) musste neu gewählt werden. Ein neuer Lauf ergab 28 Karten (9 MC), Seitenangaben in der Kartendetailansicht.

**Ursache**: `GenerateViewModel` erlaubte je Abschnitt höchstens 3 Wiederholungen (`MAX_RETRIES`, gedacht gegen
wiederholte Upload-Kosten); der vierte wiederholbare Fehler desselben Abschnitts wurde zu `Failed` ohne „Erneut
versuchen“. Auch ein Fehler vor dem ersten Abschnitt (Upload) zählte gegen Abschnitt 1. Die Karten waren nur im Speicher.

**Akzeptanzkriterien**

1. *Vorübergehende Fehler bleiben wiederholbar*: `AiError.transient` = `RateLimited`, `Overloaded`, `Offline`. Sie
   führen immer zu „Pausiert“ mit „Erneut versuchen“, ohne Obergrenze. Die Obergrenze 3 gilt nur noch für
   `EmptyAnswer` und `DocumentUnavailable` (Schutz vor Endlosschleifen bei Kosten je Versuch). Endgültig (ohne
   Wiederholen) bleiben Schlüssel- und Kontofehler, `PaidTierRequired`, `Refused`, `InvalidRequest`, `RequestTooLarge`,
   `Unknown`.
2. *Automatisch warten, bevor pausiert wird* (gemeinsam in `ChunkedGeneration`, gilt für Anthropic, Gemini, OpenAI):
   eine Anfrage mit vorübergehendem Fehler wird bis zu **3-mal** im selben Lauf wiederholt – ohne neuen Upload,
   die Datei bleibt bestehen. Wiederholt wird **nur diese Anfrage** (z. B. eine Hälfte nach einer abgeschnittenen
   Antwort), nicht die schon bezahlten Antworten davor; auch eine unterbrochene Antwort (`Offline`) wird wiederholt,
   ihre Tokens sind ohnehin bezahlt. Das Anthropic-SDK wiederholt Generierungsanfragen nicht zusätzlich
   (`maxRetries` 0; der Chat behält 1, die Schlüsselprüfung 0). Wartezeit: der Hinweis des Servers (`Retry-After`/`RetryInfo`), sonst 5 s, 10 s, 20 s;
   dazu bis zu 1 s Zufall (nicht alle Geräte gleichzeitig). Ist der Hinweis länger als **60 s**, wird nicht automatisch
   gewartet, sondern pausiert (Countdown wie bisher). Höchstens also ≈ 3 min Warten je Anfrage; Abbrechen beendet
   das Warten sofort. Ein neues Ereignis `GenerationEvent.ChunkRetrying(index, error, wait)` zeigt im Fortschritt
   den Grund („Dienst ausgelastet – es geht gleich weiter“, `liveRegion` höflich, einmal angesagt) und darunter
   „Neuer Versuch in X s“ (Countdown, nicht angesagt: TalkBack würde sonst jede Sekunde unterbrechen). Upload und Warten auf `ACTIVE` werden
   nicht automatisch wiederholt (seltener; ein Fehler dort pausiert wie bisher).
3. *Fortsetzen nach Abbruch, Fehler oder Beenden der App*: ein **Auftrag** (`GenerationJob`) wird beim Start
   gespeichert und nach jedem Abschnitt fortgeschrieben:
   - Einstellungen: Titel, Kategorie, Ziel (neues Deck mit seiner id oder vorhandenes Deck mit id und Titel), Anbieter,
     Modell, Kartenart; Dokumentname, Seiten bzw. Zeichen, Zahl der Abschnitte;
   - Fortschritt: nächster Abschnitt, bisherige Karten (eigene Tabelle wie `cards`), verworfene/doppelte Karten,
     übersprungene Seiten/Abschnitte, unvollständige Abschnitte; Zeitpunkt des Anlegens;
   - Speicherung in der **SQLCipher-Datenbank** (Room v5, Tabellen `generation_jobs`, höchstens eine Zeile, und
     `generation_job_cards`, Migration 4→5 mit exportiertem Schema und Migrationstest);
   - das **Dokument** (PDF-Bytes bzw. Text als UTF-8) liegt verschlüsselt in `noBackupFilesDir/generation/document.bin`
     (`AtomicFile`): als Strom von der PDF-Kopie in die Datei und zurück, nie ganz im Speicher, mit Tink-`StreamingAead`
     (AES-256-GCM-HKDF, 1-MB-Segmente, eigenes Keyset unter eigenem Keystore-Schlüssel, Associated Data
     `generation-job-document`); kein Klartext außerhalb des Caches der laufenden Sitzung. Höchstens 32 MiB (Grenze der
     Auswahl). Ein Dokument ohne Auftrag (Absturz dazwischen) wird beim nächsten Lesen gelöscht, der Ordner auch beim
     Schlüsselverlust der Datenbank.
   - Höchstens **ein** Auftrag: ein neuer Start ersetzt den alten. „Verwerfen“ löscht Zeilen und Datei. Nach
     **7 Tagen** verfällt ein Auftrag (beim nächsten Lesen gelöscht). Nach dem Speichern der Karten wird er gelöscht.
   - Ist die Entschlüsselung unmöglich (Schlüsselverlust), wird der Auftrag verworfen; ebenso, wenn das Dokument
     nach einem App-Update in eine andere Zahl von Abschnitten zerfällt (der Fortschritt zeigte sonst auf andere
     Seiten). Scheitert das Lesen nur gerade (z. B. kein Platz für die PDF-Kopie), bleibt der Auftrag erhalten und
     der Hinweis sagt das.
4. *Angebot*: die Deck-Liste zeigt oben eine Karte „Erstellung unterbrochen – ‚Titel‘ · x von y Abschnitten ·
   n Karten“ mit **Fortsetzen** und **Verwerfen** (Verwerfen mit Bestätigung). Fortsetzen öffnet „Aus Dokument
   erstellen“ im Zustand *Fortsetzen*: Dokument, Ziel, Modell und Kartenart (fest, wie gestartet), Kostenschätzung
   **nur für die restlichen Abschnitte** (PDF: das Dokument wird erneut hochgeladen und gecacht, die Ausgabe nur für die
   restlichen Seiten), Datenschutzhinweis des Anbieters; Knöpfe „Fortsetzen“, „Bisherige Karten ansehen“ (wenn
   vorhanden), „Verwerfen“ (mit derselben Bestätigung). Fehlt der Schlüssel des Anbieters, erscheint der bekannte
   Hinweis. Sind alle Abschnitte erledigt (App während der Durchsicht beendet), geht es direkt zur Durchsicht.
5. *Bisherige Karten übernehmen*: gibt es schon („Mit bisherigen Karten weiter“ in Pause und Fehler); bleibt so.

**Nicht-Ziele**: Bearbeitungen und Auswahl in der Durchsicht werden nicht gespeichert; mehrere Aufträge; Fortsetzen
mit anderem Modell.

**Tests**: VM: vorübergehender Fehler nach 3 Wiederholungen weiter pausiert, `EmptyAnswer` nach 3 endgültig;
`runGeneration`: automatische Wiederholung mit Server-Hinweis, Backoff, zu langer Hinweis → sofort pausiert, nach 3
Versuchen pausiert, Abbrechen während des Wartens; Daten: Migration 4→5, Auftrag speichern/fortschreiben/laden/
verwerfen, Ablauf nach 7 Tagen, Datei verschlüsselt (kein Klartext auf der Platte), Schlüsselverlust → verworfen;
VM: Auftrag beim Start, nach jedem Abschnitt, Löschen nach dem Speichern und Verwerfen, Fortsetzen ab dem Abschnitt
mit den bisherigen Karten, Kosten nur der restlichen Abschnitte; UI: Screenshot des Angebots in der Deck-Liste und des
Zustands *Fortsetzen*.

## 6. OpenAI (5b.1–5b.3)

Dritter Anbieter, gleiche Ports und Lauf-Logik wie Gemini. **Ungetestet mit echtem Schlüssel**: Der Maintainer hat
keinen OpenAI-Schlüssel; alles ist nur gegen MockWebServer geprüft (§6.10).

Quellen (abgerufen am 23.12.2026; `platform.openai.com/docs/*` leitet per 301 auf `developers.openai.com/api/docs/*`
weiter, an jede Seite lässt sich `.md` anhängen):

- Modelle: <https://developers.openai.com/api/docs/models>, Einzelseiten
  <https://developers.openai.com/api/docs/models/gpt-6-luna>, `…/gpt-6.2-sol`, `…/gpt-6.3-astra`
- Preise: <https://developers.openai.com/api/docs/pricing>
- Responses-API (`POST /v1/responses`): <https://developers.openai.com/api/reference/resources/responses/methods/create>,
  Stream-Ereignisse: <https://developers.openai.com/api/reference/resources/responses/streaming-events>,
  <https://developers.openai.com/api/docs/guides/streaming-responses>
- Responses statt Chat Completions: <https://developers.openai.com/api/docs/guides/migrate-to-responses>
- Strukturierte Ausgabe: <https://developers.openai.com/api/docs/guides/structured-outputs> (Abschnitt „Supported schemas“)
- PDFs: <https://developers.openai.com/api/docs/guides/pdf-files>, Bild-Tokens:
  <https://developers.openai.com/api/docs/guides/images-vision>
- Files API: <https://developers.openai.com/api/reference/resources/files/methods/create>,
  `…/files/methods/delete`
- Prompt-Caching: <https://developers.openai.com/api/docs/guides/prompt-caching>
- Denken: <https://developers.openai.com/api/docs/guides/reasoning>
- Fehler: <https://developers.openai.com/api/docs/guides/error-codes>, Rate-Limits und Header:
  <https://developers.openai.com/api/docs/guides/rate-limits>
- Datennutzung: <https://developers.openai.com/api/docs/guides/your-data>
- Bedingungen: <https://openai.com/policies/services-agreement/> (API für „businesses and developers“),
  <https://openai.com/policies/row-terms-of-use/>
- Schlüssel: <https://platform.openai.com/api-keys>, Guthaben:
  <https://platform.openai.com/settings/organization/billing/overview>

### 6.1 Endpunkt: Responses-API, REST mit OkHttp

- „While Chat Completions remains supported, Responses is recommended for all new projects.“ (Migrationsleitfaden);
  die Modellseite nennt nur die Responses-API. Entscheidung: **`POST https://api.openai.com/v1/responses`** mit
  `"stream": true`, zustandslos (der Verlauf geht ohnehin mit), **`"store": false`** (Default ist `true`: „response
  data will be stored for at least 30 days“).
- **Kein `openai-java`-SDK**: wie bei Gemini (§1.6) reicht ein Endpunkt plus Files und Prüfaufruf; OkHttp und
  kotlinx-serialization sind schon im Build, keine neue Verification-Metadata. Clients aus `RestClients`
  (geteilt mit Gemini): keine Redirects, kein Logging, keine Retries, gleiche Timeouts.
- Systemprompt als **`developer`-Nachricht am Anfang von `input`**, nicht als `instructions`: ab GPT-6.2 hängt die API
  `instructions` hinter `input` an, außerhalb jedes Cache-Präfixes, und rechnet sie bei jeder Anfrage ungecacht ab
  (Prompt-Caching-Leitfaden).
- Keine Header `OpenAI-Organization`/`OpenAI-Project`: ein Projekt-Schlüssel gehört zu genau einem Projekt.

Anfrage Chat (nur mit `kotlinx.serialization.json`-Bausteinen gebaut):

```json
{
  "model": "gpt-6.2-sol",
  "input": [
    {"role": "developer", "content": [{"type": "input_text", "text": "<TutorPrompt.system>"}]},
    {"role": "user", "content": [{"type": "input_text", "text": "<karte>…</karte>"}, {"type": "input_text", "text": "Frage 1"}]},
    {"role": "assistant", "content": "Antwort 1"},
    {"role": "user", "content": [{"type": "input_text", "text": "neue Frage"}]}
  ],
  "max_output_tokens": 8192,
  "reasoning": {"effort": "low"},
  "store": false,
  "stream": true
}
```

Karte, Escaping, Abweichungs-Marker, Verlaufsfenster, Stellen und ganze Unterlage kommen unverändert aus
`TutorPrompt`. Frühere Antworten gehen als Text der Rolle `assistant` mit (kein `encrypted_content`, keine Reasoning-Items:
die App speichert nur Text, wie bei Gemini).

### 6.2 Modelle, Denken, Preise

Laut Modellseite („Flagship models“, alle „Latest“, Responses/Chat Completions/Batch, Streaming, Structured Outputs,
Prompt-Caching, Bild-Eingabe):

| Stufe | Modell-ID | OpenAI-Beschreibung | USD je MTok Ein / Cache-Lesen / Cache-Schreiben 30 min / Aus (≤ 272 K) | > 272 K Eingabe-Tokens | `reasoning.effort` |
|---|---|---|---|---|---|
| FAST „Schnell“ | `gpt-6-luna` | „most efficient model for focused, high-volume tasks“ | 0,10 / 0,01 / 0,125 / 0,50 | 0,20 / 0,02 / 0,25 / 0,75 | `low` |
| BALANCED „Ausgewogen“ | `gpt-6.2-sol` | „go-to model for everyday work“ | 2,00 / 0,10 / 2,50 / 10,00 | 4,00 / 0,20 / 5,00 / 15,00 | `low` |
| THOROUGH „Gründlich“ | `gpt-6.3-astra` | „flagship model for your hardest projects“ | 8,00 / 0,40 / 10,00 / 40,00 | 16,00 / 0,80 / 20,00 / 60,00 | `medium` |

- `gpt-6.1-terra` (1/5 USD) bleibt ungenutzt: Luna kostet so viel wie Haiku (Stufe „Schnell“ = geringste Kosten), Sol
  so viel wie Sonnet. Astra ist doppelt so teuer wie Opus; das steht in der Modellbeschreibung.
- Denken: Sol lehnt `none` ab, Astra kennt erst ab `low`; Luna kennt `none`…`max` (Default `medium`). Wie bei den
  anderen Anbietern Chat `low`, gründlich `medium`, Erstellung immer `medium`. `max_output_tokens` (sichtbar + Denken)
  8 192 im Chat, 32 000 je Abschnitt.
- Lange Prompts: „requests with up to 272,000 input tokens, including cached input, use Short rates. Above that, Long
  rates apply to all input and output tokens“. Die Schätzung nimmt die Preise nach `largestPromptTokens` (wie Haikus
  Langprompt-Preis).
- Regionale Verarbeitung (+10 %) und andere Stufen (Flex, Batch, Priority) nutzt die App nicht.
- Mapping nur in `:core:ai` (`OpenAiModels.kt`), gespeichert wird nur die Stufe (`model_openai`).

### 6.3 Schlüssel

- Nur Header **`Authorization: Bearer <key>`**, nie in einer URL; Tests prüfen es.
- Format (von OpenAI nicht dokumentiert; Projekt-Schlüssel `sk-proj-…` mit ~130–160 Zeichen, ältere `sk-…`,
  Dienstkonten `sk-svcacct-…`; Zeichen `[A-Za-z0-9_-]`):
  - **Eingabe (streng):** `sk-` + 20–253 Zeichen `[A-Za-z0-9_-]`, aber **nicht `sk-ant-`** (ein Anthropic-Schlüssel
    im OpenAI-Feld bekommt den Formatfehler statt einer Ablehnung durch OpenAI) und **nicht `sk-admin-`**: ein
    Admin-Schlüssel verwaltet die ganze Organisation (Nutzer, Projekte, andere Schlüssel), weit mehr als die App
    braucht; eigener Fehlertext „Admin-Schlüssel nicht verwenden – bitte einen Projekt-Schlüssel anlegen.“
    (`ApiKey.isAdminKey`). `sk-proj-`, `sk-svcacct-` und ältere `sk-`-Schlüssel bleiben erlaubt.
  - **Gespeichert (tolerant):** `sk-` + druckbares ASCII, höchstens 256 Zeichen.
  - Eintrag `api_key_openai` (Name = Associated Data, §2).
- **Prüfen:** `GET /v1/models` (authentifiziert, ohne Tokens, Body wird nicht gelesen). Erkennt kein fehlendes
  Guthaben: das zeigt erst eine Anfrage (429 `insufficient_quota` → `Billing`). Ein eingeschränkter Schlüssel
  („Restricted“, help.openai.com/en/articles/8867743) ohne Leserecht auf die Modelle bekommt hier 403, kann aber
  trotzdem fragen: Ein 403 bei der Prüfung (außer `unsupported_country_region_territory`) ist `CheckNotAllowed`, der
  Schlüssel wird „gespeichert, noch nicht geprüft“ mit Hinweis. Die Anleitung empfiehlt „All“ bzw. mindestens Lesen
  für die Modelle und Schreiben für Responses (und Files zum Erstellen); die genauen Namen der Berechtigungen sind
  ungeprüft (Live-Test).
- Wo: <https://platform.openai.com/api-keys> („Create new secret key“). Ohne Guthaben (Vorauszahlung unter „Billing“)
  lehnt die API ab; es gibt keine kostenlose Stufe.

### 6.4 Strom (SSE) → `AiEvent`

Ereignisse mit `event:`- und `data:`-Zeile, das JSON trägt `type`. Gelesen mit dem geteilten `SseEvents`
(Zeile/Ereignis 1 MiB, Antwort 16 MiB). Ausgewertet:

| `type` | Wirkung |
|---|---|
| `response.output_text.delta` | `delta` an den Text (bereinigt, `AnswerText`-Grenze); `obfuscation`-Felder werden ignoriert |
| `response.refusal.delta` | Ablehnung: Antwort endet `Refused` (Teiltext verworfen) |
| `response.completed` | fertig (`status` `completed`); leer → `EmptyAnswer` |
| `response.incomplete` | `incomplete_details.reason` `max_output_tokens` → gekürzt; `content_filter` → `Refused`; sonst `Unknown` |
| `response.failed` | `response.error.code` → §6.5 |
| `error` | `code` → §6.5 |
| alles andere (`created`, `in_progress`, `output_item.*`, `content_part.*`, Reasoning-Zusammenfassungen …) | ignoriert |

Strom endet ohne `completed`/`incomplete`/`failed` → `Offline`; unlesbares JSON → `Unknown`. „Keep streamed text
provisional until you receive `response.completed`“ (Streaming-Leitfaden): genau so wertet die App aus.

### 6.5 Fehler → `AiError`

Format `{"error": {"message", "type", "param", "code"}}`; die Meldung wird nie ausgewertet oder angezeigt.

| HTTP / `code` / `type` | `AiError` |
|---|---|
| `code` oder `type` ein Policy-Code (`bio_policy`, `misalignment_policy_violation`, `image_content_policy_violation`, `invalid_prompt` = „flagged as potentially violating our usage policy“), egal welcher Status (auch 400/403) | `Refused` – nicht `Forbidden`, das als Schlüsselproblem erschiene |
| `code` oder `type` `insufficient_quota`, `credit_balance_exhausted`, `organization_spend_limit_exceeded`, `project_spend_limit_exceeded`, `api_key_spend_limit_exceeded`, `organization_usage_limit_exceeded` (alle 429) | `Billing` („Retrying billing, spend, or quota errors won't restore API access“) |
| 401 (`invalid_api_key`, IP nicht freigegeben, keine Organisation) | `Unauthorized` |
| 403 (u. a. „Country, region, or territory not supported“) | `Forbidden`; bei der Schlüsselprüfung außer für das Land `CheckNotAllowed` (§6.3) |
| 404 (`model_not_found`) | `ModelUnavailable`; mit hochgeladener Datei → `DocumentUnavailable` (geteilte Lauf-Logik) |
| 400 `context_length_exceeded`, 413 | `RequestTooLarge` |
| 429 `rate_limit_exceeded`/`slow_down` | `RateLimited` aus `retry-after-ms` (aufgerundet) oder `Retry-After` (Sekunden) |
| 500, 503 `server_is_overloaded`, sonst 5xx, 408 | `Overloaded` |
| sonst 400 (`invalid_request_error`, `invalid_json_schema`, …) | `InvalidRequest` |
| Im Strom (`response.failed`/`error`, beim `error`-Ereignis `code` oben oder verschachtelt in `error`): `server_error` → `Overloaded`, `rate_limit_exceeded` → `RateLimited(null)`, Billing-Codes → `Billing`, Policy-Codes → `Refused`, `invalid_image*`/`image_*`/`empty_image_file`/`unsupported_image_media_type`/`failed_to_download_image` → `InvalidRequest` | |
| sonst | `Unknown` |

`PaidTierRequired` passt nicht (OpenAI hat keine kostenlose Stufe); fehlendes Guthaben ist `Billing` und hat in Chat
und Erstellung schon einen eigenen Text („Guthaben aufgebraucht …“ mit Anbietername).

### 6.6 Kartenerstellung

- **Anfrage je Abschnitt**: `developer`-Nachricht `GeneratorPrompt.system(mix)`; Nutzer-Nachricht = PDF als
  `{"type": "input_file", "file_id": …}` **vor** der Abschnittsanweisung bzw. der escapte `<dokument>`-Block und
  `TEXT_INSTRUCTION`; `max_output_tokens` 32 000, `reasoning.effort` `medium`, `store: false`, `stream: true`,
  `text.format` = `{"type": "json_schema", "name": "lernkarten", "strict": true, "schema": …}`.
- **Schema**: eine Quelle (`GeneratorPrompt`). Strict mode verlangt `additionalProperties: false` in jedem Objekt
  (schon so) und **jede Eigenschaft in `required`** („To represent an optional value, keep the key in required and allow
  null as a value“). Abgeleitet wird `OPENAI_SCHEMA`: jede bisher optionale Eigenschaft (`source`, `tags`, `flags`,
  `explanation`, `reference`) wird Pflicht mit `"type": [<typ>, "null"]`. `$defs`/`$ref` („Definitions are
  supported“), `anyOf` unterhalb der Wurzel und `enum` sind erlaubt, die Wurzel ist ein Objekt. Die Kartenprüfung
  (`readGeneratedCards`) behandelt `null` in optionalen Feldern wie ein fehlendes Feld.
- **Ende**: `completed` → JSON; `incomplete` `max_output_tokens` oder Text über 1 Mio. Zeichen → gekürzt → einmal
  halbieren (geteilt); `refusal`/`content_filter`/Policy-Codes → Abschnitt übersprungen; Fehler → §6.5.
- **Caching**: automatisch ab 1 024 Tokens Präfix, Schreiben 1,25× Eingabe (30 min), Lesen 0,05× (Sol, Astra) bzw.
  0,1× (Luna). Ein Treffer braucht einen **Breakpoint**, den auch die neue Anfrage hat; der implizite liegt am Ende der
  letzten Nutzer-Nachricht, also hinter der wechselnden Anweisung. Deshalb `"prompt_cache_options": {"mode":
  "explicit"}` und `"prompt_cache_breakpoint": {"mode": "explicit"}` am `input_file` (das Dokument ist der gemeinsame
  Präfix aller Abschnitte; die Anweisung dahinter wird nicht geschrieben). Bei Text ohne Breakpoint (jeder Abschnitt
  anders). Kein `prompt_cache_key` (für GPT-5.6+ nur zur Trennung der Abrechnung).
- **Chat-Caching**: ebenfalls `"prompt_cache_options": {"mode": "explicit"}`; ein Breakpoint nur bei „Ganze
  Unterlage“, direkt nach der Unterlage (`PromptTurn.breakpoint`). Kurze Chats schreiben nichts in den Cache und zahlen
  so keinen Aufschlag von 1,25×; im impliziten Modus würde jede Anfrage ab 1 024 Tokens geschrieben. Folgefragen zur
  ganzen Unterlage lesen sie aus dem Cache (30 min) – genau so rechnet die bestätigte Schätzung
  (`WholeDocument.estimate`: erste Frage schreibt den Präfix, weitere lesen). Breakpoints gehen nur an
  Eingabeteile, nie an frühere Antworten.
- **Unvollständige Chat-Antwort**: `incomplete` mit schon empfangenem Text (`max_output_tokens`,
  `reasoning_deadline_exceeded`, `max_messages`, …) endet als gekürzte Antwort; ohne Text `EmptyAnswer`;
  `content_filter` → `Refused`.

### 6.7 Lebenszyklus der Datei

1. Erst nach „Karten erstellen“: `POST /v1/files` (multipart) mit `purpose=user_data` („use `user_data` for files
   you plan to pass as model inputs“), `expires_after[anchor]=created_at`, `expires_after[seconds]=7200`, Dateiname =
   Zufallsname der privaten Kopie. Ohne `expires_after` bliebe eine Datei „until manually deleted“.
2. Upload `NonCancellable` (geteilter Rahmen), Antwort-`id` muss `file-[A-Za-z0-9_-]{1,64}` sein, sonst Abbruch
   (`Unknown`); die id kommt nur in den Pfad `DELETE /v1/files/{id}` und in `file_id`. Kein Warten auf einen Zustand
   (`status` ist „Deprecated“).
3. Vermerkt in `PendingUploads` mit Anbieter (`pending_upload_ids_openai`).
4. Löschen im `finally` (Erfolg, Fehler, Abbruch) mit `NonCancellable`; 200 oder 404 → vergessen, sonst bleibt die id.
5. Reste beim App-Start/vor jedem Lauf mit dem OpenAI-Schlüssel (`ProviderUploadCleaner`); ids älter als 2 h nur
   vergessen (dann hat OpenAI sie selbst gelöscht).
6. Netz: `expires_after` 2 h – ein Lauf dauert deutlich kürzer, ein fortgesetzter Lauf lädt neu hoch.

Grenzen: Datei < 50 MB je Anfrage (unsere 32 MiB liegen darunter), 512 MB je Datei.

### 6.8 Kostenschätzung

Tokens je PDF-Seite: **1 400–4 000** (`pdfPageTokenRange`), weil OpenAI nicht angibt, in welcher Auflösung Seiten
gerendert werden. Gesendet werden Text und Seitenbild (docs/guides/file-inputs); `detail` `auto` ist für GPT-5.6+
`high`.

- **Obergrenze 4 000**: Bild an der `high`-Grenze von 2 500 Patches × 1,2 = 3 000 Tokens (docs/guides/images-vision),
  dazu bis zu 1 000 Tokens Text.
- **Untergrenze 1 400**: Seite in der PDF-eigenen Auflösung 72 dpi (A4 595 × 842 px = 19 × 27 Patches × 1,2 ≈ 620
  Tokens), dazu ≈ 800 Tokens Text einer dichten Skriptseite.

Das untere Ende der Spanne rechnet mit 1 400, das obere mit 4 000, jeweils mit dem Preis nach Länge des größten
Prompts. Gleiche Formel wie bisher (erste Anfrage schreibt den Cache, weitere lesen). Caching ist nicht garantiert
(„Keys don't guarantee a hit“): die Obergrenze rechnet wie bei Gemini ohne Treffer. Beispiele mit Sol: 40 Seiten
0,64–0,91 USD erwartet, angezeigt 0,30–1,90 €; 100 Seiten 0,80–16,60 €. Mit 4 000 Tokens je Seite gilt ab ~68 Seiten
der doppelte Langprompt-Preis: große PDFs kosten überproportional mehr, das sagt auch der Kostenhinweis im Setup.

Der Endpunkt `POST /v1/responses/input_tokens` (docs/guides/token-counting, „returns the exact count the model will
receive“) ist dokumentiert, wird aber **nicht** genutzt: Er bräuchte das Dokument (hochgeladen oder inline), bevor
„Karten erstellen“ bestätigt ist, und die Schätzung ist genau die Grundlage dieser Bestätigung. Nach der
Bestätigung käme die echte Zahl zu spät.

Ganze Unterlage im Chat: wie Anthropic mit Cache (erste Frage schreibt, weitere lesen), Text „innerhalb von
30 Minuten“; Obergrenze ohne Treffer.

### 6.9 Datenschutz und Texte

Laut „Your data“ und Services Agreement:

- API-Daten werden nicht zum Training genutzt („unless you explicitly opt in“).
- `/v1/responses`: mit `store: false` kein Anwendungszustand; **Missbrauchs-Logs bis zu 30 Tage** (Eingaben und
  Antworten), länger nur bei gesetzlicher Pflicht. Zero Data Retention gibt es nur nach Freigabe für Organisationen.
- `/v1/files`: gespeichert bis gelöscht (die App löscht sofort, Sicherheitsnetz 2 h); Dateien werden auf CSAM
  geprüft.
- Prompt-Cache: verschlüsselte KV-Tensoren höchstens 24 h.
- Vertragspartner im EWR und der Schweiz: OpenAI Ireland Ltd.; die API ist für „businesses and developers“;
  Minderjährige nur mit Zustimmung der Eltern („allow minors to use OpenAI Services without consent from their parent
  or guardian“ ist untersagt). Laut Terms of Use (openai.com/policies/terms-of-use/, gleich in den EU Terms of Use):
  „You must be at least 13 years old or the minimum age required in your country … If you are under 18, you must
  have your parent or legal guardian’s permission“. Kein Mindestalter 18 wie bei Google.

Texte: Schlüssel-Screen (wie Anthropic, ergänzt um 30 Tage Missbrauchsprüfung und kein Training), Setup („…an OpenAI
gesendet; hochgeladene PDFs werden danach gelöscht, spätestens nach 2 Stunden automatisch …“), Einstellungen: Hinweis
„Datennutzung bei OpenAI“ (kein Training, bis 30 Tage Missbrauchsprüfung, Guthaben nötig) und `openai_terms` („Nutzung
mit eigenem OpenAI-Konto ab 13 Jahren (oder dem Mindestalter deines Landes); unter 18 nur mit Zustimmung der Eltern.
Gib deinen Schlüssel nicht weiter.“). Die
Zeile „An OpenAI gesendet: …“ im Chat kommt aus `ProviderText.organization`. Neue Gegenstelle `api.anthropic.com`,
`generativelanguage.googleapis.com` und **`api.openai.com`** (nur wenn gewählt). Links in AI-Antworten, die sich als
OpenAI ausgeben (Host enthält „openai“ oder „chatgpt“, aber nicht genau `openai.com`, `platform.openai.com`,
`developers.openai.com`), werden verworfen.

### 6.10 Tests (MockWebServer) und offene Punkte

Tests: Schlüssel nur im `Authorization`-Header und in keiner URL (Chat, Upload, Löschen, Prüfung); Redirects nicht
gefolgt; Anfrage-Body (`developer` zuerst, Rollen, `store: false`, `stream`, `reasoning.effort` je Stufe, Schema
strict, `input_file` vor der Anweisung mit Breakpoint, `expires_after`, `purpose`); Strom (geteilte Ereignisse über
mehrere Lesevorgänge, Ablehnung, `incomplete`, `failed`, `error`, Abbruch ohne Ende-Ereignis, Grenzen); jede
Fehlerzeile §6.5; Upload/Löschen/Aufräumen inkl. Abbruch; Schätzung.

Offen (Live-Test mit echtem Schlüssel, **bisher keiner vorhanden**):

- ob die Modelle das abgeleitete strikte Schema ohne Änderung annehmen;
- ob `prompt_cache_breakpoint` an `input_file` angenommen wird und Folgeabschnitte Cache-Treffer haben
  (`usage.input_tokens_details.cached_tokens`);
- wie OpenAI eine gelöschte/abgelaufene Datei in einer Anfrage meldet (erwartet 404 → `DocumentUnavailable`; ein 400
  endete als `InvalidRequest`);
- welches Ende-Ereignis eine Ablehnung trägt (`refusal`-Teil in `completed` oder `incomplete` `content_filter`);
- echte Tokenzahl je PDF-Seite (Spanne 1 400–4 000, `usage.input_tokens` einer 20-Seiten-Anfrage) und Dauer eines
  150-Seiten-Laufs;
- ob der Chat mit `prompt_cache_options` `explicit` angenommen wird, ohne Breakpoint nichts schreibt und Folgefragen
  zur ganzen Unterlage Treffer haben (`cached_tokens`);
- Antwort von `GET /v1/models` für einen eingeschränkten Schlüssel (erwartet 403 → „gespeichert, noch nicht
  geprüft“) und die genauen Namen der Berechtigungen für die Anleitung;
- Antwort eines neuen Kontos ohne Guthaben (erwartet 429 `insufficient_quota`).
