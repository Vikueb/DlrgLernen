# Phase 9 – Anbieter „Auf dem Gerät“ (9.7–9.9)

Entscheidung (27.12.2026, nach dem Prototyp, `local-llm.md`): Gemma 4 **E4B als Standard, E2B als Fallback** für
Geräte mit weniger Arbeitsspeicher. Gemini Nano (ML Kit) vorerst nicht: auf dem Testgerät nicht verfügbar, bringt
Googles Telemetrie-Bibliotheken mit; später möglich, ohne dass sich die Bedienung ändert.

## 0. Reihenfolge (PM)

1. Domäne: `AiProvider.ON_DEVICE`, Fähigkeiten je Anbieter, Modell-Katalog und Geräte-Auswahl, Bereitschaft
   („Schlüssel fehlt“ / „Modell fehlt“ / „Gerät zu schwach“ / „bereit“).
2. `:core:ai`: `OnDeviceCardTutor` (LiteRT-LM, Streaming, Abbrechen), kurzer Prompt, Engine-Verwaltung.
3. Modell-Download und -Speicher (`:core:data`): System-`DownloadManager`, Prüfsumme, Übernahme in den internen
   Speicher, Löschen.
4. UI: Anbieter in den Einstellungen, Bildschirm „Modell auf dem Gerät“, Chat-Hinweise, ausgegraute Funktionen.
5. Ausgrauen auch für Cloud-Anbieter ohne Schlüssel (9.9).
6. Release: native Bibliotheken nur für `arm64-v8a`, R8-Regeln, Test auf dem Motorola; Datenschutz, README, TODO.

**Akzeptanzkriterien (gesamt):**

- Wer „Auf dem Gerät“ wählt, sieht, ob das Gerät geeignet ist, welches Modell passt (Name, Größe) und kann es
  herunterladen; erst danach ist der Chat nutzbar. Ohne Download geht keine Anfrage hinaus, auch nicht ans Modell.
- Der Chat beantwortet Fragen ohne Netz, Wort für Wort; Abbrechen stoppt die Rechnung.
- „Ganze Unterlage“ und „Aus Dokument erstellen“ sind beim lokalen Anbieter sichtbar deaktiviert und nennen den Grund.
- Solange „Auf dem Gerät“ aktiv ist, steht über dem Chat der Hinweis, dass ein lokales Modell sich öfter irrt (einmal,
  nicht unter jeder Antwort: gespeicherte Antworten kennen ihren Anbieter nicht).
- Keine Leitlinien-Hervorhebung aus lokalen Antworten.
- Bestehende Installationen ändern sich nicht (Anbieter, Schlüssel, Verläufe).
- `./gradlew build` grün; Screenshots hell/dunkel für die neuen Zustände.

## 1. Domäne

- `AiProvider.ON_DEVICE`, gespeichert wie die anderen über den Namen. `usesKey = false`: kein Eintrag im
  `SecretStore`, kein Schlüssel-Screen.
- `AiCapabilities` je Anbieter: `wholeDocument`, `deckGeneration` (Cloud: ja, lokal: nein). Die UI fragt nur diese
  Fähigkeiten ab, nicht den Anbieter.
- `OnDeviceModel` (Katalog, nur hier gepflegt): E4B und E2B mit Dateiname, Download-URL (Hugging Face,
  `litert-community`, **auf eine Revision festgelegt**), SHA-256, Größe in Bytes, Mindest-Arbeitsspeicher.

  | Modell | Datei | Bytes | SHA-256 | Revision |
  |---|---|---|---|---|
  | E4B | `gemma-4-E4B-it.litertlm` | 3 486 040 064 | `5fe10535…5bd1d` | `b36a4801…1734e` |
  | E2B | `gemma-4-E2B-it.litertlm` | 2 481 831 936 | `3bbd6af6…27415` | `c6a1202a…5c8b` |

- Auswahl nach gemeldetem Arbeitsspeicher (`ActivityManager.MemoryInfo.totalMem`, ein 8-GB-Gerät meldet ~7,3 GiB,
  ein 12-GB-Gerät ~11,2 GiB; gemessener Spitzenbedarf E4B 4,2 GB, E2B 3,2 GB):
  E4B ab 7 GiB, E2B ab 5 GiB, darunter „Gerät nicht geeignet“. Dazu nur 64-Bit-ARM (Release) – andere ABIs haben die
  Laufzeit nicht. Wer E4B bekommt, kann in den Einstellungen auf E2B wechseln („schneller, ungenauer“).
- `AiReadiness` (pro Anbieter ein Flow): `Ready`, `NeedsKey`, `NeedsModel(model)`, `Unsupported`. Chat und
  Erstellen nutzen das statt `SecretStore.hasApiKey`.

## 2. Antworten (`:core:ai`)

- Prompt: `OnDevicePrompt.SYSTEM` = der im Prototyp erprobte kurze Prompt (`LOCAL_SYSTEM`) plus eine Zeile zu den
  `<hinweise>` der Karte. Die Nutzernachricht bauen `TutorPrompt.cardBlock`/`documentBlock` wie in der App.
- Verlauf: als vorherige Nachrichten der Unterhaltung, älteste zuerst gekürzt, bis die Eingabe ≤ 3 000 Tokens schätzt
  (Zeichen/3,5); Kontext 4 096, Antwort ≤ 512 Tokens (gekürzt = `truncated`).
- Engine: einmal geladen (GPU, bei Fehler CPU), nach 2 min ohne Frage freigegeben; eine Frage zur Zeit; Abbrechen
  über `Conversation.cancelProcess()`.
- Zeilen, die mit `:::` beginnen, werden aus lokalen Antworten entfernt (keine Leitlinien-Hervorhebung).
- Fehler: Modell fehlt/beschädigt → `AiError.ModelUnavailable`; Laden scheitert (Speicher) → `AiError.Unknown` mit
  Hinweis im Modell-Bildschirm, auf E2B zu wechseln.

## 3. Download und Speicher

- System-`DownloadManager` (fortsetzbar, überlebt das Schließen der App, Benachrichtigung mit Fortschritt; „nur WLAN“
  per Schalter, Standard an) in den app-eigenen externen Ordner; danach SHA-256 prüfen, dabei in
  `noBackupFilesDir/models/` kopieren und die heruntergeladene Datei löschen. Nur die geprüfte interne Datei wird
  geladen; andere Apps kommen nicht an sie heran.
- Vorher freien Speicher prüfen (Modell + 10 %, beim Kopieren noch einmal).
- Löschen entfernt Datei und laufenden Download. Ein Wechsel E4B ↔ E2B löscht das andere Modell erst nach Bestätigung.
- Der Download geht an `huggingface.co` und dessen CDN (Weiterleitung); außer der IP-Adresse und der Datei-URL wird
  nichts übertragen → Datenschutzhinweis.

## 4. UI (Designer)

- Einstellungen → Anbieter: vierter Eintrag „Auf dem Gerät (experimentell)“, Untertitel „Gemma 4 E4B geladen“ /
  „Modell nicht geladen“ / „Auf diesem Gerät nicht verfügbar“. Ist er aktiv, ersetzt der Eintrag „Modell auf dem Gerät“
  Schlüssel und Modellstufe.
- Bildschirm „Modell auf dem Gerät“: Was es ist (läuft ohne Internet, kostenlos, langsamer und ungenauer als die
  Cloud, ~30 s je Antwort), passendes Modell mit Größe und Lizenz (Gemma 4, Apache 2.0), Zustände: nicht geeignet
  (Grund) · nicht geladen (Knopf „Herunterladen (3,5 GB)“, Schalter „Nur über WLAN“) · lädt (Fortschritt, Abbrechen) ·
  wird geprüft · bereit (Löschen, ggf. „Kleineres Modell verwenden“) · Fehler (erneut versuchen).
- Chat mit lokalem Anbieter: Hinweis oben im Chat („… irrt sich öfter als die Cloud-Anbieter: Prüfe sie mit Karte und
  Unterlage. Mit ‚Passende Stellen‘ antwortet es verlässlicher.“); „Ganze Unterlage“ sichtbar, aber deaktiviert, der
  Hinweis unter der Auswahl sagt „geht nur mit einem Cloud-Anbieter“; eine vorher erteilte Zustimmung zur ganzen
  Unterlage fällt auf „Passende Stellen“ zurück. Statt „An … gesendet“: „Bleibt auf deinem Gerät, nichts wird gesendet.“
- Fehlt das Modell oder ist das Gerät ungeeignet, ersetzt ein Banner („Modell nicht geladen“ / „Auf diesem Gerät nicht
  verfügbar“) das Eingabefeld, mit „Zu den Einstellungen“ – wie heute ohne Schlüssel.
- „Aus Dokument erstellen“ mit lokalem Anbieter: statt Modellwahl und Kosten ein Banner „Nicht mit dem Modell auf dem
  Gerät“ mit dem Weg zu den Einstellungen (auch für geteilte Dateien, die direkt dort landen).
- Ausgrauen (9.9): Ist der gewählte Anbieter nicht bereit oder kann eine Funktion nicht, erscheinen Chat-Symbol und
  „Aus Dokument erstellen“ abgeschwächt; ein Tipp erklärt den Grund und führt zu den Einstellungen (statt gesperrt
  zu sein: so bleibt der Weg zur Lösung erreichbar, auch mit TalkBack, das den Grund vorliest).

## 5. Release

- LiteRT-LM bringt ~23 MB native Bibliotheken je 64-Bit-ABI (`armeabi-v7a` nur LiteRT ohne LM, nutzlos); die APK
  wächst auf ~83 MB mit allen ABIs. Entschieden 28.12.: nur `arm64-v8a` und `x86_64` (Emulator), per `abiFilters` im
  Convention Plugin; 32-Bit-Geräte können die App ab 0.4.0 nicht mehr installieren.
- R8: LiteRT-LM bringt keine eigenen Regeln mit, seine native Bibliothek sucht aber Klassen und Felder per Namen
  (`LiteRtLmJniException`, `BenchmarkInfo`, …): `-keep class com.google.ai.edge.litertlm.** { *; }` in
  `core/ai/consumer-rules.pro` (LiteRT selbst hat eigene Regeln). Geprüft am 27.12. mit einem Release-Build auf dem
  Motorola (GPU, E4B: erste Antwort mit Einrichtung ~75 s, danach ~40 s).
- GPU-Zwischenspeicher: LiteRT-LM legt beim ersten Start kompilierte Shader und umgewandelte Gewichte ab (E4B
  ~2,2 GB) und verlangt dafür einen vorhandenen Ordner. Er liegt neben der Modelldatei: Löschen des Modells entfernt
  ihn mit, und der Ordner existiert immer, wenn das Modell da ist.
- OpenCL: `<uses-native-library android:name="libOpenCL.so" android:required="false"/>` im Manifest von `:core:ai`
  (ab Android 12 nötig, sonst nur CPU).
- Gerätetest neben der installierten Release-App: `-Pdlrg.deviceCheck` baut das Release (R8) mit Paket `.check`,
  Debug-Signatur und `debuggable` (für `run-as`); siehe CLAUDE.md.
