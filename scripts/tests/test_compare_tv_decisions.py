import json
from pathlib import Path
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import compare_tv_decisions as report


class DecisionReportTest(unittest.TestCase):
    """Synthetic policy inputs, not measurements of physical devices."""
    def row(self, package, status, *codes, checked=False, disable=False, enable=False, setting=0):
        return dict(id=package, status=status, setting=setting, mode="MANUAL", checked=checked,
                    canDisable=disable, canEnable=enable, canRestore=False, reviewRequirements=[],
                    checks=[dict(stage="fixture", source="fixture", code=code) for code in codes])

    def load(self, rows, count=None, channel=True, policy="0.9.51-63", **metadata):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "report.jsonl"
            header = dict(schema=1, policy=policy, channelReady=channel,
                          count=len(rows) if count is None else count, **metadata)
            path.write_text("".join(json.dumps(x) + "\n" for x in [header] + rows), encoding="utf-8")
            return report.read_report(path)

    def test_replay_baseline_distinguishes_colour_access_and_enable(self):
        rows = [
            self.row("ru.sberdevices.bugreporter", "RED", "RAW_MATCH", "DONOR_ELIGIBLE",
                     "NON_APPLICATION_UID", "PROTECTED", "DEPENDENCY_SKIPPED"),
            self.row("com.miui.tv.analytics", "YELLOW", "RAW_MATCH", "DONOR_ELIGIBLE",
                     "DEPENDENCY_UNKNOWN", "ADB_UNAVAILABLE"),
            self.row("org.fixture.tcl", "YELLOW", "DONOR_ELIGIBLE", "INDIVIDUAL_WARNING",
                     "ADB_VERIFIED", checked=True, disable=True),
            self.row("org.fixture.sony", "YELLOW", "DONOR_ELIGIBLE", "DEPENDENCY_CLEAR",
                     "EXACT_KEEP", "ADB_VERIFIED", "NOT_EFFECTIVELY_ENABLED", "DISABLED",
                     setting=3, checked=True, enable=True),
            self.row("org.fixture.exact", "GREEN", "EXACT_VERIFIED", "DEPENDENCY_CLEAR",
                     "SNAPSHOT_PENDING", "ADB_VERIFIED", checked=True),
            self.row("org.fixture.missing", "RED", "NO_PREVIEW", "STORE_UNVERIFIED", setting=None),
        ]
        result = report.summary(*self.load(rows))
        self.assertEqual(3, result["counts"]["YELLOW"])
        self.assertEqual(1, result["counts"]["yellowAvailable"])
        self.assertEqual(1, result["counts"]["NO_PREVIEW"])
        self.assertFalse(report.summary(*self.load(rows, channel=False))["counts"].get("yellowAvailable"))

    def test_rejects_truncation_duplicates_incorrect_colour_and_authorization(self):
        locked = self.row("com.cvte.example", "RED", "PROTECTED_PREFIX", "PROTECTED")
        for rows, count in (([locked], 2), ([locked, locked], 2), ([dict(locked, status="YELLOW")], 1),
                            ([dict(locked, canDisable=True)], 1)):
            with self.assertRaises(ValueError):
                self.load(rows, count)

    def test_new_scoped_policy_replays_real_conflict_and_rejects_false_yellow(self):
        locked = self.row("org.fixture.input", "RED", "RAW_MATCH", "RELATED_KEEP", "DONOR_ELIGIBLE")
        result = report.summary(*self.load([locked], policy="scoped-reboot-evidence-v2"))
        self.assertTrue(result["replayed"])
        self.assertEqual(1, result["counts"]["RED"])
        with self.assertRaises(ValueError):
            self.load([dict(locked, status="YELLOW")], policy="scoped-reboot-evidence-v2")

    def test_optional_launcher_build_identity_preserves_old_reports(self):
        old, _ = self.load([])
        self.assertNotIn("launcherVersion", old)
        new, _ = self.load([], launcherVersion="0.9.71", launcherVersionCode=83)
        self.assertEqual("0.9.71", new["launcherVersion"])
        self.assertEqual(83, new["launcherVersionCode"])
        for fields in ({"launcherVersion": "0.9.71"}, {"launcherVersionCode": 83},
                       {"launcherVersion": "bad value", "launcherVersionCode": 83},
                       {"launcherVersion": "0.9.71", "launcherVersionCode": True},
                       {"launcherVersion": "0.9.71", "launcherVersionCode": 0}):
            with self.subTest(fields=fields), self.assertRaises(ValueError):
                self.load([], **fields)

    def test_compares_facts_even_if_colour_is_unchanged(self):
        old = self.row("org.fixture", "RED", "PROTECTED", "TV_INPUT")
        new = self.row("org.fixture", "RED", "PROTECTED", "SHARED_USER_ID")
        self.assertEqual({}, report.changes({"a": old}, {"a": dict(old, checks=old["checks"][::-1])}))
        diff = report.changes({"a": old, "b": old}, {"a": new, "c": new})
        self.assertIn("checks", diff["a"])
        self.assertEqual("removed", diff["b"])
        self.assertEqual("added", diff["c"])
