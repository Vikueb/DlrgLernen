"""Tests of the skill's check script and build (run: python3 -I -m unittest discover -s skills/tests).

The golden fixtures in skills/fixtures are also read by the app's reader (SkillFixturesParityTest in :core:domain),
so this script and the app must report the same errors for each of them.
"""
import importlib.util
import io
import json
import subprocess
import sys
import unittest
import zipfile
from contextlib import redirect_stdout
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SKILL = ROOT / "skills" / "dlrg-lernsatz"
FIXTURES = ROOT / "skills" / "fixtures"


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


check_deck = load("check_deck", SKILL / "scripts" / "check_deck.py")
build_skill = load("build_skill", ROOT / "scripts" / "build_skill.py")
RULES = check_deck.load_rules()


def deck(*cards, **meta):
    d = {"id": "fx", "title": "Fixture", "version": 1, "category": "sonstiges"}
    d.update(meta)
    return json.dumps({"formatVersion": 1, "deck": d, "cards": list(cards)}).encode("utf-8")


def qa(**kw):
    c = {"id": "fx.k01.001", "type": "qa", "question": "Was ist HLW?", "answer": "Herz-Lungen-Wiederbelebung", "provenance": "author"}
    c.update(kw)
    return c


def codes(notes):
    return [[path, code] for path, code, _ in notes]


class GoldenFixturesTest(unittest.TestCase):
    def test_every_fixture_has_the_expected_errors(self):
        manifest = json.loads((FIXTURES / "expected.json").read_text(encoding="utf-8"))
        listed = {case["file"] for case in manifest["cases"]}
        self.assertEqual(listed, {p.name for p in FIXTURES.glob("*.json")} - {"expected.json"})
        for case in manifest["cases"]:
            with self.subTest(case["file"]):
                errors, _ = check_deck.decode((FIXTURES / case["file"]).read_bytes(), RULES)
                self.assertEqual(codes(errors), case["errors"])

    def test_bundled_deck_and_example_are_valid(self):
        for path in (ROOT / "app/src/main/assets/decks").glob("*.json"):
            with self.subTest(path.name):
                self.assertEqual(check_deck.decode(path.read_bytes(), RULES)[0], [])
        report = check_deck.check((SKILL / "examples" / "beispiel-lernsatz.json").read_bytes(), RULES)
        self.assertEqual((report["errors"], report["skillErrors"], report["hints"]), ([], [], []))


class FileLimitsTest(unittest.TestCase):
    def test_rejects_files_over_the_size_limit(self):
        errors, _ = check_deck.decode(b" " * (check_deck.MAX_INPUT_BYTES + 1), RULES)
        self.assertEqual(codes(errors), [["$", "TOO_LARGE"]])

    def test_rejects_too_many_values_before_parsing(self):
        values = RULES.max_cards * check_deck.VALUES_PER_CARD + check_deck.VALUES_PER_FILE
        errors, _ = check_deck.decode(b"[" + b"0," * values + b"0]", RULES)
        self.assertEqual(codes(errors), [["$", "TOO_LARGE"]])

    def test_messages_do_not_echo_content(self):
        errors, _ = check_deck.decode(deck(qa(**{"<script>alert(1)</script>": 1})), RULES)
        self.assertEqual(errors[0][2], 'unknown field "\\u003cscript\\u003ealert\\u00281\\u0029\\u003c\\u002fscript\\u003e"')


class SkillRulesTest(unittest.TestCase):
    def report(self, data):
        report = check_deck.check(data, RULES)
        self.assertEqual(report["errors"], [])
        return codes(report["skillErrors"]), codes(report["hints"])

    def test_requires_card_ids_and_flag_references(self):
        card = qa(flags=[{"severity": "info", "note": "Neu", "provenance": "ai"}])
        del card["id"]
        errors, _ = self.report(deck(card))
        self.assertEqual(errors, [["$.cards[0].id", "MISSING_ID"], ["$.cards[0].flags[0].reference", "MISSING_REFERENCE"]])

    def test_hints(self):
        flag = {"severity": "info", "note": "Neu", "provenance": "author", "reference": "ERC-Leitlinien 2025"}
        cards = [
            qa(id="other.1", provenance="ai", answer="**fett** und <b>HTML</b>", flags=[flag]),
            qa(id="fx.k01.002", question="was ist HLW"),
        ]
        _, hints = self.report(deck(*cards))
        self.assertEqual(hints, [
            ["$.cards[0].id", "ID_PREFIX"],
            ["$.cards[0].provenance", "PROVENANCE"],
            ["$.cards[0].answer", "MARKUP"],
            ["$.cards[0].flags[0].provenance", "PROVENANCE"],
            ["$.cards[0].flags[0].links", "NO_LINK"],
            ["$.cards[1].question", "DUPLICATE_QUESTION"],
        ])

    def test_missing_category_is_a_hint(self):
        data = json.dumps({"formatVersion": 1, "deck": {"id": "fx", "title": "F", "version": 1}, "cards": [qa()]}).encode()
        self.assertIn(["$.deck.category", "MISSING_CATEGORY"], self.report(data)[1])

    def test_a_deck_without_any_flag_is_a_hint(self):
        flag = {"severity": "info", "note": "Neu", "provenance": "ai", "reference": "ERC-Leitlinien 2025", "links": ["https://www.erc.edu/"]}
        self.assertEqual(self.report(deck(qa(), qa(id="fx.k01.002", question="Was ist ein AED?"))), ([], [["$.cards", "NO_FLAGS"]]))
        self.assertEqual(self.report(deck(qa(flags=[]))), ([], [["$.cards", "NO_FLAGS"]]))
        self.assertEqual(self.report(deck(qa(flags=[flag]), qa(id="fx.k01.002", question="Was ist ein AED?"))), ([], []))


class CommandLineTest(unittest.TestCase):
    def run_main(self, *args):
        out = io.StringIO()
        with redirect_stdout(out):
            code = check_deck.main(list(args))
        return code, out.getvalue()

    def test_exit_codes(self):
        self.assertEqual(self.run_main(str(SKILL / "examples" / "beispiel-lernsatz.json"))[0], 0)
        code, out = self.run_main(str(FIXTURES / "invalid-links.json"))
        self.assertEqual(code, 1)
        self.assertIn("REJECTED", out)
        self.assertEqual(check_deck.main([]), 2)

    def test_json_output(self):
        code, out = self.run_main(str(FIXTURES / "invalid-deck-id.json"), "--json")
        self.assertEqual(code, 1)
        self.assertEqual(json.loads(out)["errors"], [["$.deck.id", "INVALID_ID", "must match [A-Za-z0-9._-]{1,64}"]])

    def test_runs_isolated_as_a_script(self):
        result = subprocess.run(
            [sys.executable, "-I", str(SKILL / "scripts" / "check_deck.py"), str(SKILL / "examples" / "beispiel-lernsatz.json")],
            capture_output=True, text=True, check=False,
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertTrue(result.stdout.startswith("OK: 4 cards"))


class BuildTest(unittest.TestCase):
    def test_generated_files_and_zip_are_up_to_date(self):
        self.assertEqual(build_skill.main(["--check"]), 0, "run python3 scripts/build_skill.py")

    def test_zip_has_the_skill_folder_at_its_root(self):
        with zipfile.ZipFile(build_skill.ZIP_PATH) as archive:
            names = archive.namelist()
        self.assertIn("dlrg-lernsatz/SKILL.md", names)
        self.assertTrue(all(n.startswith("dlrg-lernsatz/") for n in names))
        self.assertFalse(any("__pycache__" in n for n in names))

    def test_zip_packs_only_files_tracked_by_git(self):
        backup = SKILL / "SKILL.md~"
        backup.write_text("editor backup", encoding="utf-8")
        try:
            names = [name for name, _, _ in build_skill.skill_files(build_skill.generated())]
        finally:
            backup.unlink()
        self.assertIn("dlrg-lernsatz/SKILL.md", names)
        self.assertNotIn("dlrg-lernsatz/SKILL.md~", names)

    def test_frontmatter_meets_the_skill_limits(self):
        text = (SKILL / "SKILL.md").read_text(encoding="utf-8")
        _, frontmatter, body = text.split("---\n", 2)
        fields = dict(line.split(": ", 1) for line in frontmatter.strip().splitlines())
        self.assertEqual(set(fields), {"name", "description"})
        self.assertRegex(fields["name"], r"^[a-z0-9-]{1,64}$")
        self.assertNotRegex(fields["name"], "anthropic|claude")
        self.assertLessEqual(len(fields["description"]), 1024)
        self.assertNotRegex(fields["description"], r"<[^>]+>")
        self.assertLess(len(body.splitlines()), 500)

    def test_rules_reference_keeps_the_source_and_fills_the_placeholder(self):
        source = build_skill.RULES.read_text(encoding="utf-8")
        generated = (SKILL / "references" / "generation-rules.md").read_text(encoding="utf-8")
        self.assertNotIn("{{kartenart}}", generated)
        for line in source.splitlines():
            if "{{kartenart}}" not in line:
                self.assertIn(line, generated)


if __name__ == "__main__":
    unittest.main()
