#!/usr/bin/env python3
"""Summarize changes that can affect package decisions, not just data counts."""
import argparse
import json
from collections import Counter
from pathlib import Path

IDENTITY = ("manufacturer", "model", "device", "board", "android", "androidVersion", "firmware",
            "primaryProductIdentity", "primaryAndroidModel", "primaryReportedAndroidModel", "primaryFirmwareIdentity", "primaryFingerprintPrefix", "primaryProductCode")
SAFETY = ("primaryRebootObserved", "nonPositivePrimaryPackages", "manualOnlyPrimaryPackages", "keepPackages",
          "keepIfUsedPackages", "ownerChoiceKeepPackages", "conditionalBatchPackages", "additionalLists", "notes", "evidenceType")


def summarize(old, new):
    left = {p["id"]: p for p in old["profiles"]}
    right = {p["id"]: p for p in new["profiles"]}
    if len(left) != len(old["profiles"]) or len(right) != len(new["profiles"]):
        raise ValueError("Duplicate profile ID")
    common = left.keys() & right.keys()
    identity = {id: [key for key in IDENTITY if left[id].get(key) != right[id].get(key)] for id in sorted(common)}
    safety = {id: [key for key in SAFETY if left[id].get(key) != right[id].get(key)] for id in sorted(common)}
    primary = {id: {"added": sorted(set(right[id].get("packages", [])) - set(left[id].get("packages", []))),
                    "removed": sorted(set(left[id].get("packages", [])) - set(right[id].get("packages", [])))} for id in sorted(common)}
    old_ids = {row["packageName"] for row in old.get("commonPackages", [])}
    new_ids = {row["packageName"] for row in new.get("commonPackages", [])}
    return {"sameRevision": bool(old.get("sourceRevision")) and old.get("sourceRevision") == new.get("sourceRevision"),
            "addedProfiles": sorted(right.keys() - left.keys()), "removedProfiles": sorted(left.keys() - right.keys()),
            "addedPackages": sorted(new_ids - old_ids), "removedPackages": sorted(old_ids - new_ids),
            "changedIdentity": {id: changes for id, changes in identity.items() if changes},
            "changedSafety": {id: changes for id, changes in safety.items() if changes},
            "changedPrimaryLists": {id: d for id, d in primary.items() if d["added"] or d["removed"]}}


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("before", type=Path); p.add_argument("after", type=Path)
    p.add_argument("--json", type=Path); args = p.parse_args()
    old, new = (json.loads(path.read_text(encoding="utf-8")) for path in (args.before, args.after))
    report = summarize(old, new)
    print("## CleanYourTV semantic diff")
    print(f"- Source revision: `{old.get('sourceRevision')}` → `{new.get('sourceRevision')}`")
    for key in ("addedProfiles", "removedProfiles", "addedPackages", "removedPackages", "changedIdentity", "changedSafety", "changedPrimaryLists"):
        print(f"- {key}: {len(report[key])}")
    for key in ("changedIdentity", "changedSafety"):
        print(f"- {key} fields: {dict(Counter(f for fields in report[key].values() for f in fields))}")
        for id, fields in report[key].items():
            print(f"  - `{id}`: {', '.join(fields)}")
    if args.json:
        args.json.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    if report["sameRevision"] and any(report[k] for k in ("addedProfiles", "removedProfiles", "addedPackages", "removedPackages", "changedPrimaryLists")):
        p.exit(2, "Same-revision import changed primary membership; review importer changes before publishing.\n")


if __name__ == "__main__":
    main()
