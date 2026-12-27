"""Compare exact source-stage sets on identical inputs; no ADB or physical claims."""
import json
import sys
from pathlib import Path

def rows(raw):
    result = {x["id"]: (set(x["exact"]), set(x["manual"])) for x in raw}
    if len(result) != len(raw):
        raise ValueError("Duplicate fixture ID")
    return result

old, new = (json.loads(Path(p).read_text(encoding="utf-8")) for p in sys.argv[1:3])
before, after, current = rows(old["baseline"]), rows(new["baseline"]), rows(new["current"])
assert before.keys() == after.keys(), "Baseline fixture sets differ"
assert old["revision"] != new["revision"], "Catalogue revision did not change"
gains = losses = 0
auto_gains = []
for key in sorted(before):
    a, m = before[key]
    b, n = after[key]
    gains += len(n - m)
    losses += len(m - n)
    if a != b:
        print("Exact set change on identical fixture", key, "added", sorted(b-a), "removed", sorted(a-b))
    if b-a:
        auto_gains.append((key, sorted(b-a)))
new_fixtures = sorted(current.keys() - before.keys())
for key, (a, m) in sorted(current.items()):
    extra = a - before.get(key, (set(), set()))[0]
    if extra:
        auto_gains.append(("current:" + key, sorted(extra)))
    if key in new_fixtures:
        print("New source fixture", key, "manual", len(m), "exact", sorted(a))
print("Source-only identical fixture count", len(before), "revision", old["revision"], "->", new["revision"])
print("Source-only exact totals", sum(len(a) for a,_ in before.values()), "->", sum(len(a) for a,_ in after.values()))
print("Source-only manual totals", sum(len(m) for _,m in before.values()), "->", sum(len(m) for _,m in after.values()), "gained", gains, "lost", losses)
print("New source fixture count", len(new_fixtures))
assert not auto_gains, f"Unexpected new automatic source-stage grants: {auto_gains}"
