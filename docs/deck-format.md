# Deck file format

Decks (imports, exports and, if any, those bundled in `app/src/main/assets/decks/`) are UTF-8 JSON files.
Schema: [`deck-format.schema.json`](deck-format.schema.json) (kept in sync with the code by `DeckFormatSchemaTest`).
Reader/encoder: `DeckFormat` in `:core:domain` (`de.vikueb.dlrglernen.domain.format`).

```json
{
  "formatVersion": 1,
  "deck": { "id": "san-a", "title": "Sanitätsausbildung A", "description": "…", "version": 3, "category": "sanitaetswesen" },
  "cards": [
    {
      "id": "san-a-hlw-001",
      "type": "qa",
      "question": "Wie tief wird bei der Herzdruckmassage gedrückt?",
      "answer": "4–5 cm",
      "provenance": "author",
      "source": "Teilnehmerunterlage San A 2021, Kap. 4, S. 32",
      "tags": ["HLW"],
      "flags": [
        {
          "severity": "warning", "note": "Aktuell 5–6 cm.", "provenance": "ai", "reference": "ERC-Leitlinien 2025",
          "links": ["https://doi.org/10.1016/j.resuscitation.2025.110771"]
        }
      ]
    },
    {
      "id": "san-a-notruf-001", "type": "mc", "question": "Europaweite Notrufnummer?",
      "options": ["110", "112", "116117"], "correct": [1], "explanation": "112 gilt EU-weit.", "provenance": "author"
    }
  ]
}
```

## Fields

| Field | Notes |
|---|---|
| `formatVersion` | Integer (not a string). Currently `1`. |
| `deck.id` | `[A-Za-z0-9._-]{1,64}`. |
| `deck.title`, `deck.description` | Title required and non-blank; description optional. |
| `deck.version` | Integer ≥ 1. Raise it whenever a bundled deck's content changes (triggers the automatic update). |
| `deck.category` | Optional DLRG field for grouping the deck list: `schwimmen`, `rettungsschwimmen`, `sanitaetswesen`, `einsatz`, `verwaltung` or `sonstiges`. Missing or unknown values (e.g. from a newer app) are read as `sonstiges`, not rejected; a non-string is an error. A bundled deck's category follows its asset on update, so changing it in an asset needs a `deck.version` bump like any other change; on import the user confirms or changes it ("Erweitern" keeps the stored one). Finer grouping uses card tags. |
| `deck.passPercent` | Optional default pass mark of the exam simulation: integer 1–100. The app prefills the editable pass mark in „Lernoptionen“ with it until the learner has started an exam of this deck with another value (that value is then remembered per deck); without it the app suggests 90 %. Passed means at least this share of the questions is answered correctly (compared exactly, `correct × 100 ≥ passPercent × questions`, not the rounded percentage shown); the result always says "Bestanden"/"Nicht bestanden" and names the mark used. Only set it when the official pass mark of the course is known – AI generation never sets it. Merging: "Ersetzen" and "Updaten" (also bundled-deck updates) take the file's value, also when the file has none; "Erweitern" keeps the stored value and takes the file's only if none is stored. |
| `cards[].id` | Optional, `[A-Za-z0-9._-]{1,100}`, unique within the deck. Strongly recommended: it keeps review progress when the question text is edited. If missing, the id is derived as `<deck id>.q-<hash of the normalized question>`, so cards without id need distinct questions. |
| `cards[].type` | `qa`: requires `answer`. `mc`: requires `options` (2–10) and `correct` (distinct zero-based indices into `options`), optional `explanation`. Fields of the other type are rejected. |
| `cards[].provenance`, `flags[].provenance` | Who wrote it: `author` (course material), `ai` or `user`. |
| `cards[].source` | Optional reference into the source material. |
| `cards[].flags` | Optional notes that the content may not match current knowledge (`info`/`warning`, `note`, optional `reference` and `links`). The source material stays ground truth; flags only annotate. |
| `flags[].links` | Optional, at most 3 links to the newer source (shown as "Quelle öffnen · <host>"). Each must be an absolute `https://` URL with a host, at most 500 characters of printable ASCII (no spaces, control, bidi or look-alike characters; international hosts in punycode) and without user information (`https://doi.org@evil.example/` is rejected). Prefer stable links (DOI, AWMF register). |

Unknown fields are rejected. Exports contain only active (non-archived) cards and always include card ids.

Cards are matched on re-import first by id, then by normalized question (Unicode NFKC, format characters removed,
punctuation treated as a word separator, whitespace collapsed, lowercased), so `1,5` and `15` stay different.

## Text rules and limits

Files may be user-uploaded and are untrusted. All text fields reject control characters except line feed and tab,
the line and paragraph separators (U+2028, U+2029) and invisible format characters (Unicode category Cf): bidi marks
and embedding/override/isolate characters (U+200E, U+200F, U+061C, U+202A–U+202E, U+2066–U+2069), zero-width space
and non-joiner, word joiner, byte order mark, tag characters and the like, which could hide text or disguise what is
shown. Two are allowed because authored text legitimately uses them: the soft hyphen (U+00AD) and the zero-width
joiner (U+200D, emoji sequences such as 👩‍⚕️). Such files are rejected with an error rather than silently cleaned, so
the author sees and fixes the text. (At the AI boundary the same characters are removed instead, since nobody can
fix a model's answer.) Lengths count UTF-16 code units (`String.length`, an emoji counts as 2):

| Field | Max length |
|---|---|
| title | 200 |
| question | 1000 |
| answer, explanation, description | 4000 |
| flag note | 2000 |
| option, source, flag reference | 300 |
| tag | 50 |

Per card at most 10 options, 20 tags and 10 flags; at most 5000 cards per file. These rules live in the domain
(`TextField`, `CardLimits`) and apply to every card, not only to files, so any stored deck can be exported again.

**Input size contract:** a file may be at most `DeckFormatLimits.maxInputBytes` (default 4 MiB, UTF-8). Callers
reading a file (e.g. via the Storage Access Framework) must stop reading once this many bytes are exceeded and
reject the file instead of loading it completely; `decode` checks the limit again. `encode` returns
`TooManyCards`/`TooLarge` instead of producing a file that could not be imported again.

`decode` never throws. It returns the deck or a list of `ValidationError(path, message)` (paths like
`$.cards[3].question`, at most 100 errors). Messages are fixed texts and never echo file content, except a short
(≤ 40 characters), escaped excerpt of unknown field names.

## Evolution

- `formatVersion` changes only for incompatible changes; adding optional fields also bumps it, because unknown
  fields are rejected. Exception: until the first release, version `1` is still open; `flags[].links` was added to
  it without a bump (no released reader exists that would reject it), and so were `deck.category` and
  `deck.passPercent`.
- The reader accepts every version from `1` to the current one. Each older version gets a pure upgrade function
  (`vN → vN+1`, applied on the parsed JSON before validation), so validation only exists for the current version.
- Newer versions than the app knows are rejected with an error at `$.formatVersion`.
- The encoder always writes the current version.
