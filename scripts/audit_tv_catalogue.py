"""Compare a pinned CleanYourTV checkout with the bundled reference asset. Never write the asset."""
import argparse
from collections import Counter
import json
from pathlib import Path

from import_cleanyourtv import build_catalog


def compare(bundle, generated):
    if not bundle.get("sourceRevision") or bundle["sourceRevision"] != generated.get("sourceRevision"):
        raise ValueError("Check out the exact sourceRevision from tv_profiles.json first")
    old = {p["id"]: p for p in bundle["profiles"]}
    new = {p["id"]: p for p in generated["profiles"]}
    if len(old) != len(bundle["profiles"]) or len(new) != len(generated["profiles"]):
        raise ValueError("Duplicate profile ID")
    changes = []
    for key in sorted((bundle.keys() | generated.keys()) - {"profiles", "importedAt"}):
        if bundle.get(key) != generated.get(key):
            changes.append(("<catalogue>", key, bundle.get(key), generated.get(key)))
    for name in sorted(old.keys() | new.keys()):
        left, right = old.get(name, {}), new.get(name, {})
        for key in sorted(left.keys() | right.keys()):
            if left.get(key) != right.get(key):
                changes.append((name, key, left.get(key), right.get(key)))
    return changes


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("--details", action="store_true")
    args = parser.parse_args()
    asset = Path(__file__).resolve().parents[1] / "app/src/main/assets/tv_manager/tv_profiles.json"
    bundle = json.loads(asset.read_text(encoding="utf-8"))
    changes = compare(bundle, build_catalog(args.source, bundle["importedAt"]))
    print(json.dumps(Counter(row[1] for row in changes), sort_keys=True))
    if args.details:
        for row in changes:
            print(json.dumps(row, ensure_ascii=False))


if __name__ == "__main__":
    main()
