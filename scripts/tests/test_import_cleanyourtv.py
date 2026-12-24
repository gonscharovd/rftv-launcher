import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import import_cleanyourtv as importer


class ImportCleanYourTvTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        (self.root / "LICENSE").write_text("MIT License\nupstream notice\n", encoding="utf-8")
        folder = self.root / "examples" / "sample-tv"
        folder.mkdir(parents=True)
        (folder / "tv.json").write_text(json.dumps({
            "tv": "Acme Smart TV 55-inch (Model X)",
            "os": "Google TV 12 / Android 12",
            "brand": "Acme",
            "notes": "Test notes"
        }), encoding="utf-8")
        (folder / "debloat.txt").write_text(
            "# Acme board ABC.XYZ.PC1, MediaTek MT9632, Android 12\n"
            "# Firmware: build-123:user/release-keys\n"
            "com.acme.music # Music player\n"
            "com.acme.cast # Chromecast receiver\n"
            "# com.acme.keep # commented out and must not be imported\n"
            "not-a-package\n",
            encoding="utf-8"
        )
        (folder / "debloat-alt.txt").write_text("com.acme.browser # Browser\n", encoding="utf-8")

    def tearDown(self):
        self.temp.cleanup()

    def test_builds_profile_and_common_package_index_without_granting_green(self):
        result = importer.build_catalog(self.root, imported_at="2026-01-01")
        profile = result["profiles"][0]
        self.assertEqual(1, result["profileCount"])
        self.assertEqual("Acme", profile["manufacturer"])
        self.assertEqual("Smart TV 55-inch (Model X)", profile["model"])
        self.assertEqual("ABC.XYZ.PC1", profile["board"])
        self.assertEqual("MediaTek MT9632", profile["soc"])
        self.assertEqual("Google TV 12 / Android 12", profile["android"])
        self.assertEqual("Android 12", profile["androidVersion"])
        self.assertEqual("build-123:user/release-keys", profile["firmware"])
        self.assertEqual({"com.acme.cast", "com.acme.music"}, set(profile["packages"]))
        self.assertEqual({"debloat.txt", "debloat-alt.txt"}, set(profile["packageListFiles"]))
        self.assertEqual(3, result["packageCount"])
        self.assertTrue(all(isinstance(item, str) for item in profile["packages"]))
        self.assertTrue(all(item["description"] for item in result["commonPackages"]))
        self.assertEqual("reference_only_not_universally_safe", result["commonPackages"][0]["status"])

    def test_primary_and_variant_lists_are_not_mixed(self):
        profile = importer.build_catalog(self.root)["profiles"][0]
        self.assertNotIn("com.acme.browser", set(profile["packages"]))
        self.assertIn("com.acme.browser", {
            package for variant in profile["additionalLists"] for package in variant["packages"]
        })

    def test_primary_notes_preserve_explicit_keep_and_reinstallation(self):
        primary = next(self.root.glob("examples/*/debloat.txt"))
        with primary.open("a", encoding="utf-8") as source:
            source.write("com.acme.restored # installed itself after a reboot\n"
                         "com.acme.keepalive # remote keeps working\n"
                         "# Keep: com.acme.protected (needed for playback)\n")
        profile = importer.build_catalog(self.root)["profiles"][0]
        self.assertEqual(["com.acme.restored"], profile["nonPositivePrimaryPackages"])
        self.assertEqual(["com.acme.protected"], profile["keepPackages"])

    def test_alternate_adverse_notes_and_prose_board_are_not_lost(self):
        folder = next((self.root / "examples").iterdir())
        (folder / "debloat-alt.txt").write_text(
            "# the board appears in search fields\n"
            "com.acme.browser # re-enabled at reboot\n"
            "# Keep: com.acme.cast\n", encoding="utf-8")
        profile = importer.build_catalog(self.root)["profiles"][0]
        variant = profile["additionalLists"][0]
        self.assertIn("com.acme.browser", variant["nonPositivePrimaryPackages"])
        self.assertIn("com.acme.cast", variant["keepPackages"])
        (folder / "debloat.txt").write_text("# board appears in search fields\ncom.acme.music\n", encoding="utf-8")
        profile = importer.build_catalog(self.root)["profiles"][0]
        self.assertIsNone(profile["board"])

    def test_primary_android_identity_and_applied_reboot_evidence(self):
        folder = next((self.root / "examples").iterdir())
        p = folder / "debloat.txt"
        p.write_text(
            '# ro.product.model="Retail model from OS"  ro.product.device=board123  ro.product.manufacturer=OtherOEM\n'
            '# STATUS: applied today\n'
            "# Checked: every package stayed disabled across a reboot\n"
            "com.acme.analytics # telemetry\n"
            "# ro.product.model=DifferentDevice\n", encoding="utf-8")
        profile = importer.build_catalog(self.root)["profiles"][0]
        self.assertEqual({"model":"Retail model from OS","device":"board123","manufacturer":"OtherOEM"},
                         profile["primaryProductIdentity"])
        self.assertTrue(profile["primaryRebootObserved"])
        p.write_text('# ro.product.model=DeviceA  ro.product.device=board123  ro.product.manufacturer=OtherOEM\n'
                     '# ro.product.model=DeviceB\n# STATUS: proposed\n'
                     '# every package stayed disabled across a reboot on another unit\n'
                     'com.acme.analytics\n', encoding="utf-8")
        profile = importer.build_catalog(self.root)["profiles"][0]
        self.assertNotIn("primaryProductIdentity", profile)
        self.assertNotIn("primaryRebootObserved", profile)

    def test_rejects_empty_source_tree(self):
        empty = self.root / "empty"
        empty.mkdir()
        with self.assertRaises(ValueError):
            importer.build_catalog(empty)


if __name__ == "__main__":
    unittest.main()
