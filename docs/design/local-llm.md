# Lokales Modell auf dem Gerät – Recherche und Prototyp

Stand der Recherche: 12/2026. Fortschritt: `docs/TODO.md`, Phase 9.

## Frage

Kann ein Sprachmodell auf dem Handy einzelne AI-Aufgaben übernehmen, sodass kein API-Schlüssel nötig ist?

## Wege

| | Gemini Nano (ML Kit Prompt API, AICore) | Gemma 4 E2B/E4B (LiteRT-LM) |
|---|---|---|
| Geräte | nur bestimmte neuere Oberklasse-Geräte (Pixel 9–11, Galaxy S25/S26, Fold7/8, OnePlus 13, Xiaomi 15 …); nicht mit entsperrtem Bootloader | grundsätzlich viele; brauchbar schnell nur mit guter GPU/NPU |
| Download durch die App | keiner (Systemmodell, ggf. lädt Android es nach) | E2B ~2,6 GB, E4B ~3,7 GB |
| Speicher | verwaltet das System | E2B: ~0,7 GB (GPU) bis 1,7–3,3 GB (CPU) auf einem S26 Ultra |
| Länge | Eingabe < 4.000 Tokens, Antwort ≤ 4.096; Kontingent je App | Kontext größer möglich, Benchmarks meist mit 4.096 |
| JSON-Ausgabe | begrenzt | per JSON-Schema ab LiteRT-LM 0.16 (Kotlin, teils experimentell) |
| Lizenz | Systemdienst | Apache 2.0 (Gemma 4) |

Tempo (Antworten): Flaggschiff mit NPU ~28 Tokens/s; Mittelklasse mit GPU grob 30–50 (unbelegt), nur CPU 4–5.
Für den Dimensity 7300 (Motorola Edge 50 Neo) gibt es keine Messungen – Schätzung 5–15 Tokens/s, deshalb 9.3.

Qualität: MMMLU (mehrsprachig) E2B 67 %, E4B 77 %. Keine deutschen Medizin-Benchmarks für diese Größen;
Erfahrungsberichte: kleine Modelle erfinden deutsche Fachbegriffe. Deshalb 9.4.

## Aufgaben

| Aufgabe | Lokal |
|---|---|
| Chat „Nur Karte“ | geeignet (kurz) |
| Chat „Passende Stellen“ | geeignet und am verlässlichsten (Antwort aus wenigen Abschnitten der Unterlage) |
| Chat „Ganze Unterlage“ | nein (Kontext zu kurz) |
| „Aus Dokument erstellen“ | nein (sehr langsam, schwächere Karten) |
| Aktueller medizinischer Stand | nein (kein aktuelles Wissen, keine Quellen) |

Die Stellensuche selbst ist lokal (`DocumentSearch`); die Grenze „PDF ab Android 15“ kommt vom Auslesen des
PDF-Texts, nicht von der Suche. Ein Embedding-Modell (EmbeddingGemma, ~300 Mio. Parameter) könnte die Suche später
verbessern, löst aber nicht die Android-15-Grenze.

## Kosten

Keine Kosten pro Token, kein Konto; Daten bleiben auf dem Gerät. Kosten sind Download, Speicher, Akku, Tempo und
Qualität. Grenzen (vorläufig): Eingabe ≤ ~3.000 Tokens, Antwort ≤ ~500 Tokens, eine Anfrage zur Zeit, abbrechbar.

## Verteilung

Die App kommt über GitHub, nicht über Play (Play Asset Delivery entfällt). Ein Gemma-Modell lädt die App bei
Bedarf selbst (Hugging Face, feste Prüfsumme) – neuer Netzzugriff, gehört in den Datenschutzhinweis.

## Quellen

- ML Kit GenAI: https://developers.google.com/ml-kit/genai
- Prompt API, Grenzen: https://developers.google.com/ml-kit/genai/prompt/android/get-started
- ML Kit Release Notes: https://developers.google.com/ml-kit/release-notes
- Gemma 4 auf LiteRT-LM: https://developers.google.com/edge/litert-lm/models/gemma-4
- Gemma 4 Model Card: https://ai.google.dev/gemma/docs/core/model_card_4
- LiteRT-LM JSON in Kotlin: https://github.com/google-ai-edge/LiteRT-LM/issues/1662
- MediaTek NPU und LiteRT: https://developers.googleblog.com/mediatek-npu-and-litert-powering-the-next-generation-of-on-device-ai/
- EmbeddingGemma: https://developers.google.com/edge/litert-lm/embedding_models
- Kleine Modelle und Deutsch: https://www.arxiv.org/pdf/2511.09748

## Ergebnisse des Prototyps

App „LLM-Labor“ (`:lab:llm`), Messung per `adb shell am start … --es run gpu|cpu|nano`; Ergebnisse in
`results.csv` und `answers.md` im App-Ordner (`/sdcard/Android/data/de.vikueb.dlrglernen.llmlab/files/`).

### Motorola Edge 50 Neo (Dimensity 7300, Mali-G615 MC2, 12 GB RAM, Android 16), 26.12.2026

- Gemini Nano: **nicht verfügbar** (kein Google AICore, nur Motorolas eigenes `com.motorola.aicore`).
- Gemma 4 E2B (`gemma-4-E2B-it.litertlm`, 2,48 GB), drei kurze Karten-Fragen (~110 Tokens Eingabe, ~70 Antwort):

| Backend | Laden | Erstes Token | Lesen (Prefill) | Antworten (Decode) | Spitzen-Speicher (RSS) |
|---|---|---|---|---|---|
| GPU, erster Start | 121 s (Shader werden übersetzt, danach im Cache) | 0,8–1,9 s | 64–159 Tokens/s | 7–8 Tokens/s | 2,2–2,3 GB |
| GPU, weitere Starts | 8,7 s | 0,5–0,6 s | 247–262 Tokens/s | 8–9 Tokens/s | 2,1–2,2 GB |
| CPU | 23 s | 3,6–4,1 s | 29–32 Tokens/s | ~5 Tokens/s | 1,5–1,7 GB |

Hochgerechnet: eine Antwort mit 300 Tokens dauert auf der GPU ~35 s, auf der CPU ~60 s. Ein „Passende Stellen“-Prompt
mit 3.000 Tokens braucht vor dem ersten Wort ~12 s (GPU) bzw. ~100 s (CPU) – noch zu messen (9.3).

Erster Eindruck der Antworten (9.4 folgt systematisch): Kernaussage meist richtig, Deutsch flüssig, aber mit
Fehlgriffen („Airway-weg“, „Atmungsieffizienz“, „Herz-Kreislauf-Ernährung“) und unscharfer Begründung (stabile
Seitenlage: Abfluss von Erbrochenem/Schutz vor Aspiration nicht klar benannt).

Weitere Beobachtungen:

- ML Kit GenAI bringt Googles Telemetrie-Bibliotheken mit (`datatransport`, `firebase-encoders`); vor einer
  Übernahme klären, was gesendet wird (Datenschutzhinweis). LiteRT-LM hat keine solche Abhängigkeit.
- LiteRT-LM liefert die Messwerte selbst (`ExperimentalFlags.enableBenchmark`, `Conversation.getBenchmarkInfo()`).
- Der GPU-Cache (`cacheDir`) macht den ersten Start einmalig langsam; die App müsste das als „Modell wird
  vorbereitet“ zeigen.
