#!/usr/bin/env python3
"""Adds verified source links to the content flags of a deck file.

Usage: add_flag_links.py <deck.json> <links.json>

links.json maps a flag's exact "reference" string to its list of https URLs. Every flag with a reference must
match a key and every key must be used; otherwise the script fails without writing. The deck version is not
changed (raise it by hand so installed apps pick up the update).
"""
import json
import sys


def main(deck_path: str, links_path: str) -> None:
    with open(deck_path, encoding="utf-8") as f:
        deck = json.load(f)
    with open(links_path, encoding="utf-8") as f:
        links = json.load(f)
    used, missing = set(), []
    for card in deck["cards"]:
        for flag in card.get("flags", []):
            reference = flag.get("reference")
            if reference is None:
                continue
            if reference not in links:
                missing.append(f'{card["id"]}: {reference}')
                continue
            urls = links[reference]
            if not 1 <= len(urls) <= 3 or not all(u.startswith("https://") for u in urls):
                sys.exit(f"invalid links for {reference!r}")
            flag["links"] = urls
            used.add(reference)
    unused = set(links) - used
    if missing or unused:
        sys.exit("references without links:\n  " + "\n  ".join(missing) + "\nunused keys:\n  " + "\n  ".join(sorted(unused)))
    with open(deck_path, "w", encoding="utf-8") as f:
        f.write(json.dumps(deck, indent=2, ensure_ascii=False) + "\n")
    print(f"{sum(len(c.get('flags', [])) for c in deck['cards'])} flags, {len(used)} references linked")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
