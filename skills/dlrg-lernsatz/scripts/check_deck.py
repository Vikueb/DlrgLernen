#!/usr/bin/env python3
"""Checks a DLRG Lernen deck file with the rules of the app's import.

Usage: python3 check_deck.py <deck.json> [--json]

Exit code 0: the app will accept the file (notes may still suggest improvements).
Exit code 1: errors (the app would reject the file) or skill rules not met.
Exit code 2: usage error or the file cannot be read.

The checks mirror the deck reader of the app (`DeckFileReader`, `TextField`, `SourceLink`, `CardId` in
`:core:domain`): the same paths, codes and messages. Field names, enums, id patterns and limits are read from
`../references/deck-format.schema.json`, which the app's tests keep in sync with the code. Golden fixtures in the
repository are checked by this script and by the app, so both must agree. The app stays the final validator: it
checks every file again on import.

The file is untrusted data: it is only parsed as JSON and compared with the rules, never executed. Messages never
echo file content, apart from a short, escaped excerpt of unknown field names (as in the app).

Standard library only, Python 3.8 or newer.
"""
from __future__ import annotations

import hashlib
import ipaddress
import json
import math
import re
import sys
import unicodedata
from pathlib import Path
from typing import Any, Callable, Dict, List, NamedTuple, Optional, Tuple

SCHEMA_PATH = Path(__file__).resolve().parent.parent / "references" / "deck-format.schema.json"

# Limits of DeckFormatLimits and JsonPreScan in the app that the schema cannot express.
MAX_INPUT_BYTES = 4 * 1024 * 1024
MAX_ERRORS = 100
MAX_DEPTH = 16
VALUES_PER_CARD = 200
VALUES_PER_FILE = 50

# TextField: line and paragraph separators are rejected; soft hyphen and zero-width joiner are the only allowed
# format characters (Unicode category Cf).
SEPARATORS = "\u2028\u2029"
ALLOWED_INVISIBLE = "\u00ad\u200d"
# Kotlin's Char.isWhitespace: Java's isWhitespace or isSpaceChar.
JAVA_CONTROL_WHITESPACE = "\t\n\u000b\u000c\r\u001c\u001d\u001e\u001f"
# java.util.regex \s without UNICODE_CHARACTER_CLASS (used by the question normalization).
JAVA_REGEX_SPACE = re.compile("[ \t\n\u000b\u000c\r]+")
PLACEHOLDER_DECK = "deck"
MAX_QUOTED = 40
HASH_BYTES = 6

MISSING = object()

Error = Tuple[str, str, str]
Note = Tuple[str, str, str]


class Rules:
    """Field names, enums, patterns and limits from the deck format schema."""

    def __init__(self, schema: Dict[str, Any]) -> None:
        props = schema["properties"]
        defs = schema["$defs"]
        deck = props["deck"]["properties"]
        card = defs["card"]["properties"]
        flag = defs["contentFlag"]["properties"]
        self.root_fields = list(props)
        self.deck_fields = list(deck)
        self.card_fields = list(card)
        self.flag_fields = list(flag)
        self.max_format_version = props["formatVersion"]["maximum"]
        self.pass_percent = (deck["passPercent"]["minimum"], deck["passPercent"]["maximum"])
        self.max_cards = props["cards"]["maxItems"]
        self.deck_id = _pattern(deck["id"])
        self.card_id = _pattern(card["id"])
        self.card_types = card["type"]["enum"]
        self.provenances = defs["provenance"]["enum"]
        self.severities = flag["severity"]["enum"]
        self.min_options = card["options"]["minItems"]
        self.max_options = card["options"]["maxItems"]
        self.max_correct = card["correct"]["maxItems"]
        self.max_tags = card["tags"]["maxItems"]
        self.max_flags = card["flags"]["maxItems"]
        self.max_links = flag["links"]["maxItems"]
        self.max_link_length = flag["links"]["items"]["maxLength"]
        self.text = {
            "title": _text_rule(deck["title"]),
            "description": _text_rule(deck["description"]),
            "question": _text_rule(card["question"]),
            "answer": _text_rule(card["answer"]),
            "option": _text_rule(card["options"]["items"]),
            "explanation": _text_rule(card["explanation"]),
            "source": _text_rule(card["source"]),
            "tag": _text_rule(card["tags"]["items"]),
            "note": _text_rule(flag["note"]),
            "reference": _text_rule(flag["reference"]),
        }
        self.forbidden = _forbidden_by_type(defs["card"]["allOf"])

    def allowed_card_fields(self, card_type: Optional[str]) -> List[str]:
        forbidden = self.forbidden.get(card_type, set()) if card_type else set()
        return [f for f in self.card_fields if f not in forbidden]


def _pattern(node: Dict[str, Any]) -> "re.Pattern[str]":
    pattern = node["pattern"]
    if not (pattern.startswith("^") and pattern.endswith("$")):
        raise ValueError("id patterns must be anchored")
    return re.compile(pattern[1:-1])


def _text_rule(node: Dict[str, Any]) -> Tuple[int, bool]:
    """(max length, blank allowed): "text" requires a non-blank value, "cleanText" does not."""
    ref = node["$ref"]
    if ref not in ("#/$defs/text", "#/$defs/cleanText"):
        raise ValueError("unknown text rule " + ref)
    return node["maxLength"], ref == "#/$defs/cleanText"


def _forbidden_by_type(all_of: List[Dict[str, Any]]) -> Dict[str, set]:
    result: Dict[str, set] = {}
    for rule in all_of:
        card_type = rule["if"]["properties"]["type"]["const"]
        negated = rule["then"]["not"]
        branches = negated.get("anyOf", [negated])
        result[card_type] = {field for branch in branches for field in branch["required"]}
    return result


def load_rules(path: Path = SCHEMA_PATH) -> Rules:
    with open(path, encoding="utf-8") as f:
        return Rules(json.load(f))


# --- Text rules (TextField, InvisibleCharacters) ---------------------------------------------------------------


def utf16_length(value: str) -> int:
    """Kotlin String.length: UTF-16 code units, an emoji counts as 2."""
    return sum(2 if ord(c) > 0xFFFF else 1 for c in value)


def is_kotlin_whitespace(char: str) -> bool:
    return char in JAVA_CONTROL_WHITESPACE or unicodedata.category(char) in ("Zs", "Zl", "Zp")


def is_blank(value: str) -> bool:
    return all(is_kotlin_whitespace(c) for c in value)


def has_forbidden_character(value: str) -> bool:
    for char in value:
        if char in SEPARATORS:
            return True
        category = unicodedata.category(char)
        if category == "Cc" and char not in "\n\t":
            return True
        if category == "Cf" and char not in ALLOWED_INVISIBLE:
            return True
    return False


def text_violation(rule: Tuple[int, bool], value: str) -> Optional[Tuple[str, str]]:
    max_length, allow_blank = rule
    if not allow_blank and is_blank(value):
        return "BLANK", "must not be blank"
    if utf16_length(value) > max_length:
        return "TOO_LONG", "must be at most %d characters" % max_length
    if has_forbidden_character(value):
        return "INVALID_CHARACTERS", "must not contain control or invisible formatting characters"
    return None


# --- Links (SourceLink, as java.net.URI parses them) -----------------------------------------------------------

_ALNUM = set("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789")
_UNRESERVED = _ALNUM | set("-_.!~*'()")
_URIC = _UNRESERVED | set(";/?:@&=+$,[]")
_PATH = _UNRESERVED | set(":@&=+$,;/")
_USER_INFO = _UNRESERVED | set(";:&=+$,")
_HEX = set("0123456789abcdefABCDEF")
_LABEL = r"[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?"
_HOSTNAME = re.compile(r"(?:%s\.)*(%s)\.?" % (_LABEL, _LABEL))
_IPV4 = re.compile(r"(\d+)\.(\d+)\.(\d+)\.(\d+)")
_MAX_INT = 2**31 - 1


def _uri_chars_ok(part: str, allowed: set) -> bool:
    """java.net.URI's checkChars: allowed characters, '%' only as an escape pair."""
    i = 0
    while i < len(part):
        char = part[i]
        if char == "%":
            if i + 2 >= len(part) or part[i + 1] not in _HEX or part[i + 2] not in _HEX:
                return False
            i += 3
            continue
        if char not in allowed:
            return False
        i += 1
    return True


def _valid_host(host: str) -> bool:
    if host.startswith("["):
        if not host.endswith("]"):
            return False
        try:
            ipaddress.IPv6Address(host[1:-1])
        except ValueError:
            return False
        return True
    ipv4 = _IPV4.fullmatch(host)
    if ipv4:
        return all(int(part) <= 255 for part in ipv4.groups())
    match = _HOSTNAME.fullmatch(host)
    if not match:
        return False
    # java.net.URI: in a name with several labels, the last one starts with a letter.
    single_label = match.start(1) == 0
    return single_label or host[match.start(1)].isalpha()


def uri_parts(url: str) -> Tuple[Optional[str], bool]:
    """(host, has user information) as java.net.URI parses an https URL; host None if it finds none."""
    rest = url[len("https://"):]
    if "#" in rest:
        rest, fragment = rest.split("#", 1)
        if not _uri_chars_ok(fragment, _URIC):
            return None, False
    if "?" in rest:
        rest, query = rest.split("?", 1)
        if not _uri_chars_ok(query, _URIC):
            return None, False
    authority, slash, path = rest.partition("/")
    if not _uri_chars_ok(slash + path, _PATH):
        return None, False
    user_info = None
    if "@" in authority:
        user_info, authority = authority.split("@", 1)
        if not _uri_chars_ok(user_info, _USER_INFO):
            return None, False
    # '%' never forms a server name: java.net.URI then reads a registry-based authority without a host.
    if not authority or "%" in authority:
        return None, False
    if authority.startswith("["):
        end = authority.find("]")
        if end < 0:
            return None, False
        host, after = authority[: end + 1], authority[end + 1 :]
        if after and not after.startswith(":"):
            return None, False
        port = after[1:]
    else:
        host, _, port = authority.partition(":")
    if port and (not port.isdigit() or int(port) > _MAX_INT):
        return None, False
    if not host or not _valid_host(host):
        return None, False
    return host.lower(), user_info is not None


def link_violation(url: str, max_length: int) -> Optional[Tuple[str, str]]:
    if utf16_length(url) > max_length:
        return "TOO_LONG", "must be at most %d characters" % max_length
    if any(not ("!" <= c <= "~") for c in url):
        return "INVALID_LINK", "must only contain printable ASCII characters (no spaces)"
    host, user_info = uri_parts(url) if url.startswith("https://") else (None, False)
    if not host:
        return "INVALID_LINK", "must be an absolute https URL with a host"
    if user_info:
        return "INVALID_LINK", "must not contain user information"
    return None


# --- Card ids (CardId.derive, normalizeForSearch) --------------------------------------------------------------


def normalize_question(text: str) -> str:
    """NFKC, format characters removed, punctuation as word separator, whitespace collapsed, lowercased."""
    text = unicodedata.normalize("NFKC", text)
    text = "".join(c for c in text if unicodedata.category(c) != "Cf")
    out = []
    in_punctuation = False
    for char in text:
        if unicodedata.category(char).startswith("P"):
            if not in_punctuation:
                out.append(" ")
            in_punctuation = True
        else:
            out.append(char)
            in_punctuation = False
    text = JAVA_REGEX_SPACE.sub(" ", "".join(out))
    start, end = 0, len(text)
    while start < end and is_kotlin_whitespace(text[start]):
        start += 1
    while end > start and is_kotlin_whitespace(text[end - 1]):
        end -= 1
    return text[start:end].lower()


def derive_card_id(deck_id: str, question: str) -> str:
    digest = hashlib.sha256(normalize_question(question).encode("utf-8", "replace")).hexdigest()
    return "%s.q-%s" % (deck_id, digest[: HASH_BYTES * 2])


# --- Reader (DeckFileReader) -----------------------------------------------------------------------------------


def _quoted(value: str) -> str:
    """A short, escaped excerpt of untrusted text, as the app writes it into error messages."""
    units = value.encode("utf-16-le", "surrogatepass")
    chars = [chr(int.from_bytes(units[i : i + 2], "little")) for i in range(0, len(units), 2)]
    excerpt = "".join(
        c if (c in " ._-" or (not 0xD800 <= ord(c) <= 0xDFFF and unicodedata.category(c) in ("Lu", "Ll", "Lt", "Lm", "Lo", "Nd"))) else "\\u%04x" % ord(c)
        for c in chars[:MAX_QUOTED]
    )
    return '"%s%s"' % (excerpt, "…" if len(chars) > MAX_QUOTED else "")


class DeckReader:
    def __init__(self, rules: Rules) -> None:
        self.rules = rules
        self.errors: List[Error] = []

    # Result: the cards as (id, card object) or None if the file is invalid.
    def read(self, root: Any) -> Optional[Tuple[str, List[Tuple[str, Dict[str, Any]]]]]:
        file = self._object("$", root)
        if file is None or not self._supported_version(file.get("formatVersion", MISSING)):
            return None
        self._check_fields("$", file, self.rules.root_fields)
        meta = self._object("$.deck", file.get("deck", MISSING))
        deck_id = title = version = None
        if meta is not None:
            self._check_fields("$.deck", meta, self.rules.deck_fields)
            deck_id = self._id("$.deck.id", meta.get("id", MISSING), self.rules.deck_id)
            title = self._text("$.deck.title", meta.get("title", MISSING), "title")
            if "description" in meta:
                self._text("$.deck.description", meta["description"], "description")
            version = self._int("$.deck.version", meta.get("version", MISSING))
            if version is not None and not self._check(version >= 1, "$.deck.version", "NOT_ONE_OF", "must be at least 1"):
                version = None
            if "category" in meta:
                self._string("$.deck.category", meta["category"])
            if "passPercent" in meta:
                low, high = self.rules.pass_percent
                percent = self._int("$.deck.passPercent", meta["passPercent"])
                if percent is not None:
                    self._check(low <= percent <= high, "$.deck.passPercent", "NOT_ONE_OF", "must be between %d and %d" % (low, high))
        cards = self._cards(file.get("cards", MISSING), deck_id or PLACEHOLDER_DECK)
        if self.errors or deck_id is None or title is None or version is None or cards is None:
            return None
        return deck_id, cards

    def _supported_version(self, element: Any) -> bool:
        version = self._int("$.formatVersion", element)
        if version is None:
            return False
        maximum = self.rules.max_format_version
        return self._check(1 <= version <= maximum, "$.formatVersion", "UNSUPPORTED_VERSION", "unsupported version, supported: 1..%d" % maximum)

    def _cards(self, element: Any, deck_id: str) -> Optional[List[Tuple[str, Dict[str, Any]]]]:
        array = self._array("$.cards", element, self.rules.max_cards)
        if array is None:
            return None
        read = [self._card("$.cards[%d]" % i, card, deck_id) for i, card in enumerate(array)]
        seen = set()
        for index, card in enumerate(read):
            if card is None:
                continue
            card_id, derived, _ = card
            if card_id in seen:
                if derived:
                    self._error("$.cards[%d].question" % index, "DUPLICATE_QUESTION", "duplicate question (cards without id need distinct questions)")
                else:
                    self._error("$.cards[%d].id" % index, "DUPLICATE_ID", "duplicate id")
            seen.add(card_id)
        if any(card is None for card in read):
            return None
        return [(card_id, obj) for card_id, _, obj in read]

    def _card(self, path: str, element: Any, deck_id: str) -> Optional[Tuple[str, bool, Dict[str, Any]]]:
        card = self._object(path, element)
        if card is None:
            return None
        errors_before = len(self.errors)
        card_type = self._string(path + ".type", card.get("type", MISSING))
        if card_type is not None and not self._check(card_type in self.rules.card_types, path + ".type", "NOT_ONE_OF", _one_of(self.rules.card_types)):
            card_type = None
        self._check_fields(path, card, self.rules.allowed_card_fields(card_type), known=self.rules.card_fields)
        question = self._text(path + ".question", card.get("question", MISSING), "question")
        content_ok = False
        if card_type == "qa":
            answer = self._text(path + ".answer", card.get("answer", MISSING), "answer")
            content_ok = question is not None and answer is not None
        elif card_type == "mc":
            content_ok = self._multiple_choice(path, card) and question is not None
        provenance = self._enum(path + ".provenance", card.get("provenance", MISSING), self.rules.provenances)
        if "source" in card:
            self._text(path + ".source", card["source"], "source")
        if "tags" in card:
            self._list(path + ".tags", card["tags"], self.rules.max_tags, lambda p, e: self._text(p, e, "tag"))
        if "flags" in card:
            self._list(path + ".flags", card["flags"], self.rules.max_flags, self._flag)
        explicit_id = self._id(path + ".id", card["id"], self.rules.card_id) if "id" in card else None
        if len(self.errors) > errors_before or not content_ok or provenance is None:
            return None
        if explicit_id is not None:
            return explicit_id, False, card
        return derive_card_id(deck_id, question or ""), True, card

    def _multiple_choice(self, path: str, card: Dict[str, Any]) -> bool:
        options = self._list(path + ".options", card.get("options", MISSING), self.rules.max_options, lambda p, e: self._text(p, e, "option"))
        if options is not None and not self._check(len(options) >= self.rules.min_options, path + ".options", "TOO_FEW", "must contain at least %d entries" % self.rules.min_options):
            options = None
        correct = self._list(path + ".correct", card.get("correct", MISSING), self.rules.max_correct, self._int)
        if correct is not None and not self._check(len(correct) > 0, path + ".correct", "TOO_FEW", "must not be empty"):
            correct = None
        if correct is not None and not self._correct_indices_valid(path + ".correct", correct, len(options) if options is not None else None):
            correct = None
        explanation_ok = True
        if "explanation" in card:
            explanation_ok = self._text(path + ".explanation", card["explanation"], "explanation") is not None
        return options is not None and correct is not None and explanation_ok

    def _correct_indices_valid(self, path: str, indices: List[int], option_count: Optional[int]) -> bool:
        valid = True
        for i, index in enumerate(indices):
            if index < 0 or (option_count is not None and index >= option_count):
                valid = self._check(False, "%s[%d]" % (path, i), "INVALID_INDEX", "must be the index of an option") and valid
            elif indices.index(index) < i:
                valid = self._check(False, "%s[%d]" % (path, i), "DUPLICATE_INDEX", "duplicate index") and valid
        return valid

    def _flag(self, path: str, element: Any) -> Optional[Dict[str, Any]]:
        flag = self._object(path, element)
        if flag is None:
            return None
        errors_before = len(self.errors)
        self._check_fields(path, flag, self.rules.flag_fields)
        severity = self._enum(path + ".severity", flag.get("severity", MISSING), self.rules.severities)
        note = self._text(path + ".note", flag.get("note", MISSING), "note")
        provenance = self._enum(path + ".provenance", flag.get("provenance", MISSING), self.rules.provenances)
        if "reference" in flag:
            self._text(path + ".reference", flag["reference"], "reference")
        if "links" in flag:
            self._list(path + ".links", flag["links"], self.rules.max_links, self._link)
        if len(self.errors) > errors_before or severity is None or note is None or provenance is None:
            return None
        return flag

    def _link(self, path: str, element: Any) -> Optional[str]:
        url = self._string(path, element)
        if url is None:
            return None
        return url if self._valid(path, link_violation(url, self.rules.max_link_length)) else None

    def _check_fields(self, path: str, obj: Dict[str, Any], allowed: List[str], known: Optional[List[str]] = None) -> None:
        known = allowed if known is None else known
        for key in obj:
            if key in allowed:
                continue
            if key in known:
                self._error("%s.%s" % (path, key), "NOT_ALLOWED_FOR_TYPE", "not allowed for this card type")
            else:
                self._error(path, "UNKNOWN_FIELD", "unknown field " + _quoted(key))

    def _id(self, path: str, element: Any, pattern: "re.Pattern[str]") -> Optional[str]:
        value = self._string(path, element)
        if value is None:
            return None
        return value if self._check(pattern.fullmatch(value) is not None, path, "INVALID_ID", "must match " + pattern.pattern) else None

    def _text(self, path: str, element: Any, field: str) -> Optional[str]:
        value = self._string(path, element)
        if value is None:
            return None
        return value if self._valid(path, text_violation(self.rules.text[field], value)) else None

    def _enum(self, path: str, element: Any, names: List[str]) -> Optional[str]:
        value = self._string(path, element)
        if value is None:
            return None
        return value if self._check(value in names, path, "NOT_ONE_OF", _one_of(names)) else None

    def _string(self, path: str, element: Any) -> Optional[str]:
        return self._primitive(path, element, "must be a string", lambda v: v if isinstance(v, str) else None)

    def _int(self, path: str, element: Any) -> Optional[int]:
        return self._primitive(path, element, "must be an integer", _int_or_none)

    def _primitive(self, path: str, element: Any, type_error: str, value: Callable[[Any], Any]) -> Any:
        if element is MISSING:
            self._error(path, "REQUIRED", "is required")
            return None
        result = None if isinstance(element, (dict, list)) else value(element)
        self._check(result is not None, path, "WRONG_TYPE", type_error)
        return result

    def _list(self, path: str, element: Any, max_size: int, item: Callable[[str, Any], Any]) -> Optional[List[Any]]:
        array = self._array(path, element, max_size)
        if array is None:
            return None
        items = [item("%s[%d]" % (path, i), e) for i, e in enumerate(array)]
        return None if any(i is None for i in items) else items

    def _array(self, path: str, element: Any, max_size: int) -> Optional[List[Any]]:
        if element is MISSING:
            self._error(path, "REQUIRED", "is required")
            return None
        if not self._check(isinstance(element, list), path, "WRONG_TYPE", "must be an array"):
            return None
        return element if self._check(len(element) <= max_size, path, "TOO_MANY", "must contain at most %d entries" % max_size) else None

    def _object(self, path: str, element: Any) -> Optional[Dict[str, Any]]:
        if element is MISSING:
            self._error(path, "REQUIRED", "is required")
            return None
        return element if self._check(isinstance(element, dict), path, "WRONG_TYPE", "must be an object") else None

    def _check(self, condition: bool, path: str, code: str, message: str) -> bool:
        if not condition:
            self._error(path, code, message)
        return condition

    def _valid(self, path: str, violation: Optional[Tuple[str, str]]) -> bool:
        if violation is not None:
            self._error(path, violation[0], violation[1])
        return violation is None

    def _error(self, path: str, code: str, message: str) -> None:
        self.errors.append((path, code, message))


def _one_of(names: List[str]) -> str:
    return "must be one of " + ", ".join('"%s"' % n for n in names)


# --- Decoding (DeckFormat.decode, JsonPreScan) -----------------------------------------------------------------


def _pre_scan(text: str, max_values: int) -> Optional[Error]:
    depth = values = 0
    in_string = escaped = False
    for char in text:
        if in_string:
            if escaped:
                escaped = False
            elif char == "\\":
                escaped = True
            elif char == '"':
                in_string = False
        elif char == '"':
            in_string = True
        elif char in "[{":
            depth += 1
            if depth > MAX_DEPTH:
                return "$", "NOT_JSON", "is nested too deeply"
            values += 1
        elif char in "]}":
            depth -= 1
        elif char == ",":
            values += 1
        if values > max_values:
            return "$", "TOO_LARGE", "has too many values"
    return None


class Literal:
    """A number literal or NaN/Infinity as written in the file: kotlinx keeps such tokens as unquoted text."""

    def __init__(self, text: str) -> None:
        self.text = text


_LONG_BITS = 64
_LONG_MIN = -(1 << 63)
_LONG_MAX_AS_DOUBLE = float(1 << 63)  # Long.MAX_VALUE as a Double, as Kotlin compares it


def _long(value: int) -> int:
    """Two's complement wrap-around of a Kotlin Long."""
    value &= (1 << _LONG_BITS) - 1
    return value - (1 << _LONG_BITS) if value >= 1 << (_LONG_BITS - 1) else value


def _kotlin_long(text: str) -> Optional[int]:
    """kotlinx' consumeNumericLiteral on an unquoted token, step by step (wrap-around and doubles included)."""
    accumulator = exponent = 0
    negative = has_exponent = exponent_positive = False
    for i, char in enumerate(text):
        if char in "eE" and not has_exponent:
            if i == 0:
                return None
            exponent_positive = has_exponent = True
        elif char in "-+" and has_exponent:
            if i == 0:
                return None
            exponent_positive = char == "+"
        elif char == "-":
            if i != 0:
                return None
            negative = True
        elif "0" <= char <= "9":
            digit = ord(char) - ord("0")
            if has_exponent:
                exponent = _long(exponent * 10 + digit)
            else:
                accumulator = _long(accumulator * 10 - digit)
                if accumulator > 0:
                    return None  # "Numeric value overflow"
        else:
            return None
    if not text or (negative and len(text) == 1):
        return None
    if has_exponent:
        try:
            scale = math.pow(10.0, float(exponent if exponent_positive else -exponent))
        except OverflowError:
            scale = math.inf
        scaled = float(accumulator) * scale
        if math.isnan(scaled) or not -_LONG_MAX_AS_DOUBLE <= scaled <= _LONG_MAX_AS_DOUBLE or math.floor(scaled) != scaled:
            return None
        accumulator = max(_LONG_MIN, min(int(scaled), -_LONG_MIN - 1))  # Double.toLong() saturates
    if negative:
        return accumulator
    return None if accumulator == _LONG_MIN else -accumulator


def _int_or_none(value: Any) -> Optional[int]:
    """kotlinx' JsonPrimitive.intOrNull for a non-string value: a Long literal within the range of Int."""
    if not isinstance(value, Literal):
        return None
    number = _kotlin_long(value.text)
    return number if number is not None and -_MAX_INT - 1 <= number <= _MAX_INT else None


class Decoded(NamedTuple):
    """A file the app accepts: its deck id, its cards as (id, card object) and the parsed file."""

    deck_id: str
    cards: List[Tuple[str, Dict[str, Any]]]
    root: Dict[str, Any]


def decode(data: bytes, rules: Rules) -> Tuple[List[Error], Optional[Decoded]]:
    """The errors of a deck file (at most 100) and, if there are none, the decoded file."""
    if len(data) > MAX_INPUT_BYTES:
        return [("$", "TOO_LARGE", "must be at most %d bytes (UTF-8)" % MAX_INPUT_BYTES)], None
    try:
        text = data.decode("utf-8")
    except UnicodeDecodeError:
        return [("$", "NOT_JSON", "is not UTF-8 text")], None
    max_values = min(rules.max_cards * VALUES_PER_CARD + VALUES_PER_FILE, _MAX_INT)
    scan_error = _pre_scan(text, max_values)
    if scan_error:
        return [scan_error], None
    try:
        # strict=False: like the app's parser, raw control characters in strings reach the text rules.
        root = json.loads(text, strict=False, parse_int=Literal, parse_float=Literal, parse_constant=Literal)
    except ValueError:
        return [("$", "NOT_JSON", "is not valid JSON")], None
    reader = DeckReader(rules)
    result = reader.read(root)
    return reader.errors[:MAX_ERRORS], None if result is None else Decoded(result[0], result[1], root)


# --- Skill rules (not checked by the app) ----------------------------------------------------------------------

_MARKUP = re.compile(r"<[A-Za-z/!][^>]*>|\[[^\]]+\]\([^)]+\)|\*\*|__|^#{1,6} |^```", re.MULTILINE)


def skill_notes(deck_id: str, cards: List[Tuple[str, Dict[str, Any]]], root: Dict[str, Any]) -> Tuple[List[Note], List[Note]]:
    """(skill errors, hints) for a file the app accepts."""
    errors: List[Note] = []
    hints: List[Note] = []
    if "category" not in root["deck"]:
        hints.append(("$.deck.category", "MISSING_CATEGORY", "no category: the app shows the deck under \"Sonstiges\""))
    questions: Dict[str, int] = {}
    for index, (card_id, card) in enumerate(cards):
        path = "$.cards[%d]" % index
        if "id" not in card:
            errors.append((path + ".id", "MISSING_ID", "every card needs an id (keeps learning progress on updates)"))
        elif not card_id.startswith(deck_id + "."):
            hints.append((path + ".id", "ID_PREFIX", "card ids should start with the deck id and a dot"))
        if card["provenance"] != "author":
            hints.append((path + ".provenance", "PROVENANCE", "cards from the course material use \"author\""))
        key = normalize_question(card["question"])
        if key in questions:
            hints.append((path + ".question", "DUPLICATE_QUESTION", "same question as $.cards[%d]" % questions[key]))
        else:
            questions[key] = index
        for field in ("question", "answer", "explanation", "source"):
            if field in card and _MARKUP.search(card[field]):
                hints.append(("%s.%s" % (path, field), "MARKUP", "HTML or Markdown is shown as plain text in the app"))
        for i, option in enumerate(card.get("options", [])):
            if _MARKUP.search(option):
                hints.append(("%s.options[%d]" % (path, i), "MARKUP", "HTML or Markdown is shown as plain text in the app"))
        for i, flag in enumerate(card.get("flags", [])):
            flag_path = "%s.flags[%d]" % (path, i)
            if flag["provenance"] != "ai":
                hints.append((flag_path + ".provenance", "PROVENANCE", "notes on current guidelines use \"ai\""))
            if "reference" not in flag:
                errors.append((flag_path + ".reference", "MISSING_REFERENCE", "every note names its guideline or recommendation"))
            elif not flag.get("links"):
                hints.append((flag_path + ".links", "NO_LINK", "no link: add one only after opening it and checking that it supports the note"))
    if cards and not any(card.get("flags") for _, card in cards):
        hints.append(("$.cards", "NO_FLAGS", "no notes on current guidelines in the whole deck: was step 4 of the skill done for these cards?"))
    return errors, hints


# --- Command line ----------------------------------------------------------------------------------------------


def check(data: bytes, rules: Rules) -> Dict[str, Any]:
    errors, result = decode(data, rules)
    report: Dict[str, Any] = {"errors": errors, "skillErrors": [], "hints": [], "cards": 0}
    if result is not None:
        report["skillErrors"], report["hints"] = skill_notes(result.deck_id, result.cards, result.root)
        report["cards"] = len(result.cards)
    return report


def _read_limited(path: str) -> bytes:
    with open(path, "rb") as f:
        # Read one byte more than allowed, so an oversized file is rejected without loading all of it.
        return f.read(MAX_INPUT_BYTES + 1)


def main(argv: List[str]) -> int:
    args = [a for a in argv if a != "--json"]
    if len(args) != 1:
        print(__doc__.strip().splitlines()[2], file=sys.stderr)
        return 2
    try:
        data = _read_limited(args[0])
        rules = load_rules()
    except OSError as e:
        print("cannot read: %s" % e.strerror, file=sys.stderr)
        return 2
    report = check(data, rules)
    if "--json" in argv:
        print(json.dumps(report, ensure_ascii=True, indent=2))
    else:
        for label, key in (("ERROR", "errors"), ("SKILL", "skillErrors"), ("HINT", "hints")):
            for path, code, message in report[key]:
                print("%s %s %s: %s" % (label, path, code, message))
        if report["errors"]:
            print("REJECTED: the app would not import this file (%d errors)." % len(report["errors"]))
        elif report["skillErrors"]:
            print("FIX: the app accepts the file, but %d skill rules are not met." % len(report["skillErrors"]))
        else:
            print("OK: %d cards, %d hints." % (report["cards"], len(report["hints"])))
    return 1 if report["errors"] or report["skillErrors"] else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
