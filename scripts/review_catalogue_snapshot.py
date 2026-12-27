"""Compare exact source-stage sets on identical inputs; no ADB/physical claims."""
import json
import sys
from pathlib import Path
from collections import Counter

def rows(raw):
    result = {}
    for item in raw:
        key = item["id"]
        if key in result:
            raise ValueError(f"Duplicate fixture {key}")
        exact, manual = set(item["exact"]), set(item["manual"])
        counts = item["capabilityCounts"]
        conflicts = set(item["conflicts"])
        if not set(counts) <= manual or any(type(n) is not int or n <= 0 for n in counts.values()):
            raise ValueError(f"Invalid capability counts for {key}")
        if conflicts & manual:
            raise ValueError(f"Conflicting package considered eligible for {key}")
        result[key] = (exact, manual, counts, conflicts)
    return result

old, new = (json.loads(Path(p).read_text(encoding="utf-8")) for p in sys.argv[1:3])
before, after, current = rows(old["baseline"]), rows(new["baseline"]), rows(new["current"])
assert before.keys() == after.keys(), "Baseline fixture sets differ"
assert old["revision"] != new["revision"], "Catalogue revision did not change"
gains = losses = 0
auto_gains = []
manual_added, manual_removed = Counter(), Counter()
cap_increased, cap_decreased = Counter(), Counter()
conflict_added, conflict_removed = Counter(), Counter()
for key in sorted(before):
    a, m, old_caps, old_conflicts = before[key]
    b, n, new_caps, new_conflicts = after[key]
    gains += len(n - m)
    losses += len(m - n)
    manual_added.update(n - m)
    manual_removed.update(m - n)
    conflict_added.update(new_conflicts - old_conflicts)
    conflict_removed.update(old_conflicts - new_conflicts)
    if a != b:
        print("Exact set change on identical fixture", key, "added", sorted(b-a), "removed", sorted(a-b))
    if b-a:
        auto_gains.append((key, sorted(b-a)))
    for package_id in old_caps.keys() | new_caps.keys():
        delta = new_caps.get(package_id, 0) - old_caps.get(package_id, 0)
        if delta > 0:
            cap_increased[package_id] += 1
        elif delta < 0:
            cap_decreased[package_id] += 1
new_fixtures = sorted(current.keys() - before.keys())
for key, (a, m, caps, conflicts) in sorted(current.items()):
    extra = a - before.get(key, (set(), set(), {}, set()))[0]
    if extra:
        auto_gains.append(("current:" + key, sorted(extra)))
    if key in new_fixtures:
        print("New source fixture", key, "manual", len(m), "exact", sorted(a))
print("Source-only identical fixture count", len(before), "revision", old["revision"], "->", new["revision"])
print("Source-only exact totals", sum(len(a) for a,_,_,_ in before.values()), "->", sum(len(a) for a,_,_,_ in after.values()))
print("Source-only manual totals", sum(len(m) for _,m,_,_ in before.values()), "->", sum(len(m) for _,m,_,_ in after.values()), "gained", gains, "lost", losses)
print("Source-only manual added package frequencies", sorted(manual_added.items()))
print("Source-only manual removed package frequencies", sorted(manual_removed.items()))
print("Source-only capability count sums", sum(sum(c.values()) for _,_,c,_ in before.values()), "->", sum(sum(c.values()) for _,_,c,_ in after.values()))
print("Source-only capability count increased per-package fixtures", sorted(cap_increased.items()))
print("Source-only capability count decreased per-package fixtures", sorted(cap_decreased.items()))
print("Source-only explicit conflict totals", sum(len(c) for _,_,_,c in before.values()), "->", sum(len(c) for _,_,_,c in after.values()))
print("Source-only new conflict package frequencies", sorted(conflict_added.items()))
print("Source-only removed conflict package frequencies", sorted(conflict_removed.items()))
print("New source fixture count", len(new_fixtures))
assert not auto_gains, f"Unexpected new automatic source-stage grants: {auto_gains}"
