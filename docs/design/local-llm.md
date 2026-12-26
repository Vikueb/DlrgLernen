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

Erster Eindruck mit diesem kurzen Prompt: Kernaussage meist richtig, Deutsch flüssig, aber mit Fehlgriffen
(„Airway-weg“, „Atmungsieffizienz“, „Herz-Kreislauf-Ernährung“).

### Realistischer Chat und Dauerlast (9.3), GPU

`--es run quality`: 20 Karten des San-A-Stapels, je eine Rückfrage, jeweils „Nur Karte“ und „Passende Stellen“ –
mit dem echten Chat-Prompt der App (`TutorPrompt`) und der echten Stellensuche (`selectPassages` über den Text der
Teilnehmerunterlage, per `pdftotext` ausgelesen und nur per adb aufs Gerät kopiert). 40 Antworten am Stück, ~22 min,
Kontext 8.192 Tokens.

| Modus | Eingabe | Erstes Wort nach | Antworten | Antwortlänge (Median) |
|---|---|---|---|---|
| Nur Karte | 580–900 Tokens | ~3 s | 8,2 Tokens/s | ~120 Tokens → ~15 s |
| Passende Stellen | 1.600–2.400 Tokens | ~7 s | 8,2 Tokens/s | ~170 Tokens → ~20 s |

- Kein Drosseln über die 40 Antworten (Decode konstant 8,2 Tokens/s). CPU 39 °C, Akku 25 → 29 °C (am USB-Kabel,
  Akkuverbrauch daher nicht messbar).
- Spitzen-Speicher wächst von 2,7 auf 3,4 GB (8.192er Kontext); auf Geräten mit 6 GB RAM knapp.
- Der Bildschirm muss an sein: Bei gesperrtem Gerät steht die GPU-Ausführung still (die App müsste den Chat dann
  pausieren oder abbrechen).

### Qualität (9.4)

Bewertung durch Claude gegen Karte und Unterlage (kein Vergleich mit einem Cloud-Modell gemessen):

| Modus | richtig | teilweise | falsch |
|---|---|---|---|
| Nur Karte | 8 | 8 | 4 |
| Passende Stellen | 7 | 11 | 2 |

- **Passende Stellen hilft deutlich bei Fakten aus der Unterlage:** „Wie lange Atmung prüfen?“ – nur Karte
  ausweichend, mit Stellen richtig (höchstens 10 s, Sehen/Hören/Fühlen, S. 10); Guedeltubus-Größe – mit Stellen
  richtig (Mundwinkel bis Ohrläppchen, S. 22); TIA – nur Karte **gefährlich falsch** („Notruf erst, wenn die
  Symptome wiederkommen“), mit Stellen richtig (sofort 112). Seitenangaben stimmen meist.
- **Typische Fehler:** Frage nicht beantwortet, nur die Karte wiederholt (Warum ist die Haut blass? Warum
  Eigenschutz zuerst?); erfundene Begründungen (Rautekgriff „bei Schulterverletzungen“; Verrenkung als „Zerrung der
  Bänder“); widersprüchliche Sätze (Rautek: „nur, wenn es eine andere Transportmöglichkeit gibt“); verdrehte Sätze
  (Zecken: „damit man als Zecke besser wahrgenommen wird“); einmal ein Stück Prompt-Markup in der Antwort.
- **Der Leitlinien-Block wird missbraucht:** 6 von 40 Antworten enthalten einen `:::abweichung`-Block ohne echte
  Abweichung, teils mit falscher Behauptung (Sofort-Kältekompresse „muss vorgekühlt werden“). In der App würde das
  als „Weicht von aktuellen Leitlinien ab“ hervorgehoben – das wäre irreführend. Bei der Karte mit echtem Hinweis
  (Hyperventilation/Rückatmung) wurde er richtig wiedergegeben.
- Deutsch flüssig, vereinzelt Grammatik- und Wortfehler.

### E2B gegen E4B und kurzer lokaler Prompt (27.12.2026)

Gemma 4 E4B (`gemma-4-E4B-it.litertlm`, 3,49 GB) und ein kurzer Prompt für lokale Modelle (`LOCAL_SYSTEM`, ohne
Leitlinien-Block, ~500 Tokens weniger), je 20 Fragen im Modus „Passende Stellen“ (`--es prompt local --ez
passagesOnly true`):

| | E2B, App-Prompt | E2B, kurzer Prompt | E4B, kurzer Prompt |
|---|---|---|---|
| richtig / teilweise / falsch | 7 / 11 / 2 | 9 / 9 / 2 | **14 / 5 / 1** |
| grundlose Leitlinien-Blöcke | 4 (+2 bei „Nur Karte“) | 0 | 0 |
| Eingabe (Median) | ~1.950 Tokens | ~1.470 Tokens | ~1.470 Tokens |
| erstes Wort nach | ~7 s | ~6 s | ~13 s |
| Antworten | 8,2 Tokens/s | 8,2 Tokens/s | 4,0 Tokens/s |
| Antwortlänge (Median) | ~170 Tokens | ~80 Tokens | ~80 Tokens |
| ganze Antwort | ~25–30 s | ~16 s | ~33 s |
| Spitzen-Speicher | 3,4 GB | 3,2 GB | 4,2 GB |
| Chip-Temperatur am Ende | 39 °C | – | 63 °C |

- **Der kurze Prompt** beseitigt die grundlosen Leitlinien-Blöcke, halbiert die Antwortlänge (schneller fertig)
  und hebt E2B leicht. Er erklärt die `<hinweise>` der Karte nicht – der echte Hinweis zur Rückatmung fiel dadurch
  weg; in die nächste Fassung gehört eine Zeile dazu.
- **E4B ist klar besser:** begründet die Warum-Fragen meist aus der Unterlage (Kreislaufzentralisation, Zecken
  leichter erkennen, Hirnhautreizung beim Sonnenstich), sagt ehrlich, wenn etwas nicht in der Unterlage steht.
  Kosten: doppelte Antwortzeit, 1 GB mehr Speicher, deutlich wärmer.
- **Beide** antworteten auf „Muss ich den Notruf wählen, wenn die Ausfälle schon wieder weg sind?“ mit dem kurzen
  Prompt gefährlich falsch („Nein“), obwohl die Karte „sehr ernst“ sagt. Lokale Antworten brauchen deshalb in jedem
  Fall den Warnhinweis; medizinische Handlungsfragen bleiben ein Risiko.
- Mit dem App-Prompt war E4B bei den ersten 7 Karten in beiden Modi besser als E2B (auch „Nur Karte“: z. B. die
  10 s für die Atemprüfung ohne Unterlage), setzte den Leitlinien-Block aber weiter grundlos. Dieser Lauf blieb
  nach 15 Antworten stehen; die Ursache ist nicht belegt (das Protokoll ging beim Neustart verloren).

### Folgerungen (Vorschlag für 9.5/9.6)

- Lokal nur **„Passende Stellen“** anbieten (oder als Standard), weil die Unterlage die Fakten liefert;
  „Nur Karte“ höchstens mit deutlichem Hinweis.
- Für lokale Modelle der **kurze Prompt** (`LOCAL_SYSTEM`, plus eine Zeile zu den `<hinweise>`); Abweichungs-
  Markierungen aus lokalen Antworten nicht als Leitlinien-Hinweis anzeigen.
- Modell: **E4B als Standard, wo Speicher und Tempo reichen** (Qualität deutlich besser), E2B als schnellere,
  kleinere Wahl für schwächere Geräte – oder nur eines anbieten, um die App einfach zu halten (Entscheidung 9.6).
- Sichtbarer Hinweis „Lokales Modell – kann sich irren, prüfe mit der Unterlage“ an jeder Antwort.
- Grenzen: Eingabe ≤ 3.000 Tokens (Stellen-Budget wie heute, ~1.600 Tokens), Antwort ≤ 512 Tokens, Kontext 4.096
  statt 8.192 (spart Speicher), eine Anfrage zur Zeit, Abbrechen, Pausieren bei gesperrtem Bildschirm, Antwort
  Wort für Wort anzeigen (das erste Wort nach 3–7 s statt der ganzen Antwort nach 20–30 s).

Weitere Beobachtungen:

- ML Kit GenAI bringt Googles Telemetrie-Bibliotheken mit (`datatransport`, `firebase-encoders`); vor einer
  Übernahme klären, was gesendet wird (Datenschutzhinweis). LiteRT-LM hat keine solche Abhängigkeit.
- LiteRT-LM liefert die Messwerte selbst (`ExperimentalFlags.enableBenchmark`, `Conversation.getBenchmarkInfo()`).
- Der GPU-Cache (`cacheDir`) macht den ersten Start einmalig langsam; die App müsste das als „Modell wird
  vorbereitet“ zeigen.
