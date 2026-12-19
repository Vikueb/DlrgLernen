# Deck file format

Decks (bundled in `app/src/main/assets/decks/` and user imports/exports) are UTF-8 JSON files.
Schema: [`deck-format.schema.json`](deck-format.schema.json). Parser/encoder: `DeckFormat` in `:core:domain`
(`de.vikueb.dlrglernen.domain.format`).

```json
{
  "formatVersion": 1,
  "deck": { "id": "san-a", "title": "Sanitätsausbildung A", "description": "…", "version": 3 },
  "cards": [
    {
      "id": "san-a-hlw-001",
      "type": "qa",
      "question": "Wie tief wird bei der Herzdruckmassage gedrückt?",
      "answer": "4–5 cm",
      "source": "Teilnehmerunterlage San A 2021, Kap. 4, S. 32",
      "tags": ["HLW"],
      "flags": [{ "severity": "warning", "note": "Aktuell 5–6 cm.", "reference": "ERC-Leitlinien 2025" }]
    },
    { "id": "san-a-notruf-001", "type": "mc", "question": "Europaweite Notrufnummer?",
      "options": ["110", "112", "116117"], "correct": [1], "explanation": "112 gilt EU-weit." }
  ]
}
```

## Fields

| Field | Notes |
|---|---|
| `formatVersion` | Must be `1`. Bumped on incompatible changes; other versions are rejected. |
| `deck.id`, `deck.title` | Required, non-blank. |
| `deck.version` | Integer ≥ 1. Increase it whenever a bundled deck's content changes (triggers an automatic update). |
| `cards[].id` | Optional but recommended: a stable key, unique within the deck. Without it, cards are matched on re-import by their normalized question (case, whitespace and punctuation ignored), so editing a question then creates a new card. |
| `cards[].type` | `qa` (needs `answer`) or `mc` (needs ≥ 2 `options` and ≥ 1 valid zero-based index in `correct`; optional `explanation`). |
| `cards[].source` | Optional reference into the source material. |
| `cards[].flags` | Optional notes that the content may not match current knowledge (`info`/`warning`, `note`, optional `reference`). The source material stays ground truth; flags only annotate. |

Unknown fields are rejected. Archived cards are not exported.

## Limits (untrusted input)

Files may be user-uploaded, so `DeckFormat.decode` never throws and returns either the deck or a list of
`ValidationError(path, message)` (paths like `$.cards[3].question`, at most 100 errors). Defaults
(`DeckFormatLimits`): 8 000 000 characters per file, 5000 cards, question 1000 characters, answer/explanation/
description/flag note 4000, ids/title/source/options/tags/references 300, ≤ 10 options, ≤ 20 tags, ≤ 10 flags.
