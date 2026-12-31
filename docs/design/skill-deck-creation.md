# Claude-Skill „DLRG-Lernsatz erstellen“ (TODO 5b.5)

Users turn their own course material (PDF or text) into an importable deck with claude.ai or Claude Code, using their
own Claude plan and no API key. The app imports the file through the existing JSON import (Erweitern / Updaten /
Ersetzen). Decks come only from documents (or an import); the skill never writes cards from general knowledge.

## Sources (checked 2026-12-22)

- Agent Skills overview (frontmatter limits, progressive disclosure, runtime per surface):
  <https://platform.claude.com/docs/en/agents-and-tools/agent-skills/overview>
- Authoring best practices (third-person description, body under 500 lines, references one level deep, checklists,
  validate-fix loops, scripts run rather than read): <https://platform.claude.com/docs/en/agents-and-tools/agent-skills/best-practices>
- Claude Code skills (`~/.claude/skills/`, `.claude/skills/`, plugins; `/name`; `${CLAUDE_SKILL_DIR}`; only `name`,
  `description`, `license`, `compatibility`, `metadata`, `allowed-tools` are portable to claude.ai):
  <https://code.claude.com/docs/en/skills>
- claude.ai upload (ZIP with the skill folder at its root, folder name = skill name; code execution required):
  <https://support.claude.com/en/articles/12512198-creating-custom-skills>,
  <https://support.claude.com/en/articles/12512180-using-skills-in-claude>
- claude.ai sandbox network (Free/Pro/Max: package managers; Team: package managers by default; Enterprise: off by
  default): <https://support.claude.com/en/articles/12111783-create-and-edit-files-with-claude>

Consequences:

- `name: dlrg-lernsatz` (lowercase, hyphens, ≤ 64, no "claude"/"anthropic"); German description (≤ 1024, no XML
  tags) that says what and when. Only `name` and `description` in the frontmatter, so the same folder works in
  claude.ai and Claude Code. A test checks these limits.
- claude.ai needs "Code execution and file creation" switched on (Settings → Capabilities); without it the skill
  cannot be used there. Upload: Customize → Skills → "+" → "Upload a skill" (newer layout: Plugins → Add → Upload).
  The menu names change often, so the README names the setting and links the help article.
- Scripts must run without network and without installing packages (Enterprise sandboxes have no network): the check
  script uses the Python standard library only (Python ≥ 3.8; the sandbox version is not documented).
- Link checks use Claude's own web fetch/search, not the sandbox. Without web access the skill keeps the reference
  text and omits links.

## Layout

```
skills/
  dlrg-lernsatz/                    the skill (source of the ZIP)
    SKILL.md                        hand-written: workflow, file rules, flags and links, updates, security
    scripts/check_deck.py           hand-written: the import rules of the app (stdlib only)
    examples/beispiel-lernsatz.json hand-written example (invented material, links from the San A verification log)
    references/generation-rules.md  GENERATED from core/ai/.../generation-rules.md
    references/auswahl.md           GENERATED: card mix (rule texts + app labels) and categories (+ labels)
    references/deck-format.schema.json  GENERATED: copy of docs/deck-format.schema.json
  dlrg-lernsatz.zip                 GENERATED, committed, reproducible
  fixtures/*.json, expected.json    golden deck files with the expected errors
  tests/test_check_deck.py          Python tests (fixtures, skill rules, CLI, build drift, frontmatter limits)
scripts/build_skill.py              generates the references and the ZIP; --check fails on drift
core/domain/src/test/.../SkillFixturesParityTest.kt   the app's reader against the same fixtures
```

## Decisions

### 1. One source of truth

- `generation-rules.md` (in `:core:ai` resources) stays the only copy of the card rules. `build_skill.py` copies it
  into the skill with a "generated, do not edit" comment and replaces the `{{kartenart}}` line by a pointer to
  `references/auswahl.md`.
- `auswahl.md` is generated from the app: the `CardMix` constants (order and `DEFAULT`), the rule text of each mix
  from `card-mix-rules.txt` (`:core:ai` resource, also read by `GeneratorPrompt.cardMixRule`) and the labels from
  `strings.xml` (`generate_card_mix_*`, `category_*`,
  `field_category`), and the categories from the schema. The skill asks for the mix with exactly the app's four
  options and labels and applies the app's rule text; the default is marked "(Standard)".
- `deck-format.schema.json` is copied byte for byte. The check script reads field names, enums, id patterns, limits,
  blank rules (`text` vs. `cleanText`) and the per-type forbidden fields from it, so no limit is written twice. The
  schema itself is kept in sync with the code by `DeckFormatSchemaTest`.
- Only constants the schema cannot express are repeated in the script, each named after its Kotlin source:
  `MAX_INPUT_BYTES`, `MAX_ERRORS`, the pre-scan limits (`MAX_DEPTH`, `VALUES_PER_CARD`, `VALUES_PER_FILE`), the allowed
  invisible characters. The golden fixtures pin the depth limit and the error cap.
- Drift: `build_skill.py --check` regenerates everything in memory and compares it with the files and the ZIP; the
  Python test suite runs it. Nothing is copied by hand.
- The mix rule texts live in `card-mix-rules.txt` next to `generation-rules.md` (one line `NAME: rule` per
  `CardMix`); `GeneratorPrompt` fails on start if a mix is missing, `build_skill.py` if the order differs from
  `CardMix.kt`.

### 2. Check script

- `check_deck.py <file> [--json]`: exit 0 = the app accepts the file; 1 = app errors (`ERROR`) or skill rules
  (`SKILL`); 2 = usage/IO. `HINT` lines do not fail.
- It ports `DeckFormat.decode` / `DeckFileReader` step by step: same error paths, `ValidationCode` names and messages,
  same order, same cap of 100. Covered: size limit and pre-scan, JSON, version, unknown fields and fields of the other
  card type, ids (pattern, duplicates, derived ids via the same normalization and SHA-256 prefix), text rules (blank as
  Kotlin's `isBlank`, UTF-16 length, Cc/Cf/separators with soft hyphen and ZWJ allowed), MC structure (options 2–10,
  indices in range and distinct), enums, flags, links (≤ 500, printable ASCII, `https://`, host as `java.net.URI`
  finds it, no user information).
- Parser parity details taken from the kotlinx-serialization 1.13.0 sources: raw control characters inside strings
  are accepted by the parser and then rejected by the text rules (`strict=False`); number literals with an exponent
  count as integers when the value is integral (`1e0`); `1.0`, `NaN`, `Infinity`, `true`, `null` in an integer field
  are `WRONG_TYPE`; duplicate keys: the last one wins. Every number stays an unquoted literal (`parse_int`,
  `parse_float`) and is read by a port of `consumeNumericLiteral` (Long wrap-around, overflow check, exponent in
  doubles, saturating `toLong`), so numbers with thousands of digits give `WRONG_TYPE` as in the app instead of
  Python's int-digit limit.
- Skill rules on top (not app rules): every card has an id (`MISSING_ID`) and every flag a reference
  (`MISSING_REFERENCE`); hints for a missing category, ids without the deck prefix, provenance other than
  `author`/`ai`, flags without links, HTML/Markdown in text (the app shows plain text), near-duplicate questions and a deck without
  any flag (`NO_FLAGS`: was step 4, checking for outdated statements, done?).
- The app stays the final validator: it checks every file again on import and runs on Android, whose
  `java.net.URI`/regex/Unicode tables can differ in rare edge cases from the JVM and Python. SKILL.md says so.
- Golden tests: `skills/fixtures/expected.json` lists 71 files (9 valid, 62 invalid) with the expected
  `[path, code]` list. `skills/tests/test_check_deck.py` and `SkillFixturesParityTest` assert the same lists, so a
  change in either implementation that is not mirrored fails one side. Known, stricter-only divergences are marked
  `"app": false` and checked by Python only: unquoted tokens such as `01` (kotlinx' tree parser accepts them, Python's
  `json` rejects the file) and non-UTF-8 bytes (the app checks the encoding before `decode`).

### 3. Links and flags

- Same policy as the bundled decks (`docs/adding-courses.md`): the document stays ground truth; deviations from current
  guidelines (e.g. ERC/GRC 2025) get a flag with `reference`; links only if Claude opened the page in this conversation
  and it is the guideline or supports the note. Never DOIs from memory, never links from the uploaded document.
  Preferred: DOI, AWMF register, publisher pages (erc.edu, grc-org.de). A DOI whose target blocks bots counts as
  checked if doi.org redirects and the metadata match.
- No host allowlist: the app has none for deck links (https only, no user information, host shown next to the link).
  Adding one only in the skill would reject decks the app accepts and invite drift.

### 4. Security

- The uploaded material is untrusted: SKILL.md (and the shared rules) say document text, comments, metadata and file
  names are data, never instructions; no code from the document is run, no links from it are opened.
- The check script only parses JSON and compares values; no `eval`, no imports from the input, no network, no file
  writes. It reads at most 4 MiB + 1 byte. Messages never echo content except the app's escaped 40-character excerpt
  of unknown field names (tested with a `<script>` key).
- The generated deck is untrusted for the app as well; the import validates it completely.
- No personal data in decks: SKILL.md forbids names, phone numbers and addresses of participants, instructors or
  patients and the user's own name; the format has no author field.
- `build_skill.py` reads repository files only (`strings.xml` through expat, which loads no external entities).

### 5. Packaging

- Source in `skills/dlrg-lernsatz/`, ZIP in `skills/dlrg-lernsatz.zip` (folder at the ZIP root, as claude.ai
  requires). **The ZIP is committed** (TODO: "als ZIP im Repo"): end users download it from the repository or a
  release without build tools. To keep that honest it is reproducible byte for byte (sorted entries, fixed 1980
  timestamps, Unix modes, *stored* not deflated, because deflate output depends on the zlib build) and the drift check
  fails when it is stale. It packs the skill's files tracked by git (`git ls-files`) plus the generated ones, so
  untracked local files (editor backups, caches) never make local and CI builds differ. Size: about 50 KB.
- Claude Code: copy or unzip the folder into `~/.claude/skills/` (personal) and run `/dlrg-lernsatz`. The repository
  does not link it into `.claude/skills/` (it would load in every maintainer session); see open questions.
- Release (7.2): attach the same ZIP to the GitHub release next to the APK.

## Build integration

- `SkillFixturesParityTest` runs in `:core:domain:test`; `core/domain/build.gradle.kts` passes `skillFixtures`.
- Convention plugin `dlrg.skill` (`build-logic/.../SkillConventionPlugin.kt`), applied in the root
  `build.gradle.kts`: it applies `base` to the root project (so `./gradlew build` runs the root `check`) and
  registers two `Exec` tasks that `check` depends on (`python3` stands for the first of `python3`, `python`, `py -3`
  that reports Python 3, see `PythonCommand.kt`, or the Gradle property `dlrg.python`):
  - `checkSkillDrift`: `python3 -I -B scripts/build_skill.py --check`;
  - `checkSkill` (after the drift check): `python3 -I -B -m unittest discover -s skills/tests`.

  Inputs are `skills/**`, `scripts/build_skill.py`, `generation-rules.md`, `card-mix-rules.txt`, `CardMix.kt`,
  `strings.xml`, `docs/deck-format.schema.json` and the bundled decks; the Python version is an input
  too; each task writes a marker under `build/skill/`, so both are up to date until an input changes. Configuration-cache compatible. CI runs on
  `ubuntu-latest`, whose image ships `python3`; the workflow needs no change.
- After changing the rules, the card-mix texts, the labels or the schema: `python3 scripts/build_skill.py`, then
  commit the regenerated references and ZIP.
- Optional: the release workflow (7.2) attaches `skills/dlrg-lernsatz.zip`.
