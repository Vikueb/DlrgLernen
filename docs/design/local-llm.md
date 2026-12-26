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

(folgt mit 9.3–9.6)
