"""Targeted source cases remain distinct from full catalogue fixture statistics."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "review_catalogue_snapshot.py"


def row(key, manual=(), conflicts=(), exact=()):
    return {"id": key, "exact": list(exact), "manual": list(manual),
            "capabilityCounts": {}, "conflicts": list(conflicts)}


class ReviewCatalogueSnapshotTest(unittest.TestCase):
    def compare(self, *, targeted_auto=False, current_auto=False):
        old = {"revision": "old", "baseline": [
            row("normal", manual=["keep"]),
            row("review:sparse:sony:app"),
            row("review:keep:sony:remote", manual=["remote"]),
            row("review:unrelated:sony:remote")]}
        after = [row("normal", manual=["keep"]),
                 row("review:sparse:sony:app", manual=["app"],
                     exact=["app"] if targeted_auto else []),
                 row("review:keep:sony:remote", conflicts=["remote"]),
                 row("review:unrelated:sony:remote")]
        current = [dict(item) for item in after] + [row("new-source", manual=["another"])]
        if current_auto:
            current[1]["exact"] = ["app"]
        new = {"revision": "new", "baseline": after, "current": current}
        with tempfile.TemporaryDirectory() as tmp:
            before_path, after_path = Path(tmp) / "old.json", Path(tmp) / "new.json"
            before_path.write_text(json.dumps(old), encoding="utf-8")
            after_path.write_text(json.dumps(new), encoding="utf-8")
            return subprocess.run([sys.executable, str(SCRIPT), str(before_path), str(after_path)],
                                  capture_output=True, text=True, check=False)

    def test_targeted_cases_do_not_inflate_standard_totals(self):
        result = self.compare()
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("Source-only identical fixture count 1", result.stdout)
        self.assertIn("Source-only manual totals 1 -> 1 gained 0 lost 0", result.stdout)
        self.assertIn("Targeted source-only summary sparse", result.stdout)
        self.assertIn("'manual_before': 0, 'manual_after': 1", result.stdout)
        self.assertIn("New source fixture count 1", result.stdout)

    def test_targeted_auto_grants_are_rejected_in_both_candidate_sets(self):
        for kwargs in ({"targeted_auto": True}, {"current_auto": True}):
            with self.subTest(kwargs=kwargs):
                result = self.compare(**kwargs)
                self.assertNotEqual(0, result.returncode)
                self.assertIn("Unexpected targeted automatic source-stage grants", result.stderr)
