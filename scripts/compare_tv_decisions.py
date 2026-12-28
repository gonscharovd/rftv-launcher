"""Offline replay of the final gates in TV Manager policies 0.9.51/63 and compatible primary observations. No ADB or network."""
import argparse
from collections import Counter
import json
import re
from pathlib import Path


REPLAY_POLICIES = {
    "0.9.51-63", "0.9.51-63-catalogue-context", "0.9.51-63-primary-build",
    "0.9.52-64", "0.9.53-65", "compatible-primary-v1", "conditional-usage-v1", "primary-model-v1", "optional-feature-v1", "catalogue-provenance-v1", "variant-manual-v1", "prefix-manual-v1", "product-code-manual-v1", "scoped-reboot-evidence-v2",
}


def codes(row):
    return {check["code"] for check in row["checks"]}


def replay(row):
    """Recompute the final traffic light and manual permissions from recorded facts alone."""
    facts = codes(row)
    if "NO_PREVIEW" in facts:
        return "RED", False, False, False, False
    if facts & {"PROTECTED", "HIGH_RISK", "RELATED_KEEP"}:
        status = "RED"
    elif "EXACT_VERIFIED" in facts:
        status = "GREEN"
    elif "DONOR_ELIGIBLE" in facts:
        status = "YELLOW"
    else:
        status = "RED"
    checked = (not facts & {"ROLES_INCOMPLETE", "TV_INPUT_QUERY_FAILED"} and
               bool(facts & {"DEPENDENCY_CLEAR", "INDIVIDUAL_WARNING"}) and
               bool(facts & {"EXACT_VERIFIED", "DONOR_ELIGIBLE"}))
    available = (status != "RED" and checked and "ADB_VERIFIED" in facts and
                 not facts & {"SNAPSHOT_PENDING", "SUSPENDED"})
    disable = (available and row["setting"] in (0, 1) and
               not facts & {"DISABLED", "NOT_EFFECTIVELY_ENABLED"})
    enable = available and row["setting"] in (2, 3) and "NOT_EFFECTIVELY_ENABLED" in facts
    restore = (status != "RED" and checked and row["setting"] == 3 and
               {"ADB_VERIFIED", "SNAPSHOT_PENDING", "NOT_EFFECTIVELY_ENABLED", "RESTORE_ORIGIN_MATCH"} <= facts and
               "SUSPENDED" not in facts)
    return status, checked, disable, enable, restore


def read_report(path):
    with Path(path).open(encoding="utf-8") as stream:
        header = json.loads(stream.readline())
        if header["schema"] != 1 or type(header["channelReady"]) is not bool:
            raise ValueError("Unsupported schema or invalid channel state")
        if "launcherVersion" in header or "launcherVersionCode" in header:
            name, code = header.get("launcherVersion"), header.get("launcherVersionCode")
            if (not isinstance(name, str) or not re.fullmatch(r"[0-9A-Za-z._-]{1,48}", name)
                    or type(code) is not int or code <= 0):
                raise ValueError("Invalid launcher build identity")
        rows = {}
        for line in stream:
            row = json.loads(line)
            name = row["id"]
            if not name or name in rows or row["mode"] != "MANUAL":
                raise ValueError("Duplicate ID, empty ID or unexpected scan mode")
            if not row["checks"] or any(not x["stage"] or not x["source"] for x in row["checks"]):
                raise ValueError(f"{name}: missing evidence source")
            if header["policy"] in REPLAY_POLICIES:
                expected = replay(row)
                observed = (row["status"], row["checked"], row["canDisable"], row["canEnable"], row["canRestore"])
                if expected != observed:
                    raise ValueError(f"{name}: replay {expected} differs from report {observed}")
            rows[name] = row
    if len(rows) != header["count"]:
        raise ValueError("Incomplete report")
    return header, rows


def summary(header, rows):
    counts = Counter(RED=0, YELLOW=0, GREEN=0, yellowAvailable=0)
    reasons = Counter()
    review = {}
    for name, row in rows.items():
        facts = codes(row)
        counts[row["status"]] += 1
        for gate in ("NO_PREVIEW", "RAW_MATCH", "DONOR_ELIGIBLE", "EXACT_VERIFIED"):
            counts[gate] += int(gate in facts)
        if row["status"] == "YELLOW" and row["canDisable"] and header["channelReady"]:
            counts["yellowAvailable"] += 1
        if not row["canDisable"]:
            reasons.update(facts - {"DISABLE_DENIED"})
        if row["reviewRequirements"]:
            review[name] = row["reviewRequirements"]
    return dict(header=header, replayed=header["policy"] in REPLAY_POLICIES,
                counts=dict(counts), factsOnDisableDenied=dict(reasons), review=review)


def changes(before, after):
    """Compare by ID, ignoring ordering of checks and donor lists."""
    result = {}
    for name in sorted(before.keys() | after.keys()):
        if name not in before or name not in after:
            result[name] = "added" if name in after else "removed"
            continue
        old, new = before[name], after[name]
        delta = {}
        for key in sorted(old.keys() | new.keys()):
            values = [old.get(key), new.get(key)]
            if key in ("checks", "donors", "reviewRequirements"):
                values = [sorted(items, key=lambda x: json.dumps(x, sort_keys=True)) for items in values]
            if values[0] != values[1]:
                delta[key] = values
        if delta:
            result[name] = delta
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("before")
    parser.add_argument("after", nargs="?")
    parser.add_argument("--package", help="Include the full evidence for a given package ID")
    args = parser.parse_args()
    try:
        header, rows = read_report(args.before)
        output = {"before": summary(header, rows)}
        if args.package:
            output["before"]["package"] = rows.get(args.package)
        if args.after:
            other_header, other = read_report(args.after)
            output["after"] = summary(other_header, other)
            output["changes"] = changes(rows, other)
            if args.package:
                output["after"]["package"] = other.get(args.package)
    except (OSError, ValueError, KeyError, TypeError) as exc:
        parser.error(str(exc))
    print(json.dumps(output, indent=2, ensure_ascii=False, sort_keys=True))


if __name__ == "__main__":
    main()
