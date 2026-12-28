import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import import_cleanyourtv as importer
from audit_tv_catalogue import compare
from catalogue_semantic_diff import summarize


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

    def test_partial_fingerprint_preserved_only_as_primary_prefix(self):
        prefix = "KTC/KTC_4K_ISDB_22GV1/hongkong:14/UKNV.260610.001/15607783"
        path = next(self.root.glob("examples/*/debloat.txt"))
        def read(header):
            path.write_text(header + "\ncom.acme.music\n", encoding="utf-8")
            return importer.primary_report_evidence(path)
        fields = read("# Indurama, device hongkong, Android 14\n# Build: " + prefix)
        self.assertEqual(prefix, fields["primaryFingerprintPrefix"])
        self.assertNotIn("primaryFirmwareIdentity", fields)
        self.assertNotIn("primaryAndroidModel", fields)
        complete = read("# Build: " + prefix + ":user/release-keys")
        self.assertNotIn("primaryFingerprintPrefix", complete)
        self.assertEqual(prefix + ":user/release-keys", complete["primaryFirmwareIdentity"]["fingerprint"])
        self.assertNotIn("primaryFingerprintPrefix", read("# Build: " + prefix.rsplit("/", 1)[0] + "/..."))
        self.assertNotIn("primaryFingerprintPrefix", read("# Build: " + prefix + "\n# Fingerprint: " + prefix + "9"))
        self.assertNotIn("primaryFingerprintPrefix", read("# Android 14\n# Second unit: " + prefix))
        self.assertEqual(prefix, read("# Build: " + prefix + ".\n# Second unit: " + prefix + "9")["primaryFingerprintPrefix"])

    def test_product_code_requires_explicit_primary_provenance(self):
        path = next(self.root.glob("examples/*/debloat.txt"))
        def read(header):
            path.write_text(header + "\ncom.acme.music\n", encoding="utf-8")
            return importer.primary_report_evidence(path)
        fields = read("# Retail name (device menlo, product BARTU_Jvc, board BARTU)\n# Android 11")
        self.assertEqual("BARTU_Jvc", fields["primaryProductCode"])
        self.assertNotIn("primaryProductCode", read("# Retail BARTU_Jvc board menlo\n# Android 11"))
        self.assertNotIn("primaryProductCode", read("# First model (device menlo)\n# Second unit: product BARTU_Jvc,"))
        self.assertEqual("BARTU_Jvc", read("# Build fingerprint Jvc/BARTU_Jvc/menlo:11/RTM7.230903.063/11026774")["primaryProductCode"])
        self.assertNotIn("primaryProductCode", read("# Device menlo, product BARTU_Jvc,\n# fingerprint Jvc/OTHER/menlo:11/RTM7.230903.063/11026774"))
        self.assertEqual("KTC_4K_2024", read("# ro.product.name = KTC_4K_2024\n# Android 14")["primaryProductCode"])

    def test_product_sentence_requires_a_paired_device_in_primary_header(self):
        path = next(self.root.glob("examples/*/debloat.txt"))
        def read(header):
            path.write_text(header + "\ncom.acme.music\n", encoding="utf-8")
            return importer.primary_report_evidence(path)
        # Exact report format in the pinned Telia DV8919X source, not a retail guess.
        line = "# (SDK 34), build 20260909 release-keys. Product Telia-LT-STB, device DV8919-KLT, board ohm"
        fields = read("# Telia TV box\n" + line)
        self.assertEqual("Telia-LT-STB", fields["primaryProductCode"])
        self.assertNotIn("primaryFirmwareIdentity", fields)
        self.assertNotIn("primaryAndroidModel", fields)
        self.assertNotIn("primaryProductCode", read("# TV. Product Fake-Product, retail description"))
        self.assertNotIn("primaryProductCode", read("# TV\n# Second unit: build 20260909 release-keys. Product Telia-LT-STB, device DV8919-KLT,"))
        self.assertNotIn("primaryProductCode", read(line + "\n# Fingerprint: Telia/Other_Product/DV8919-KLT:14/UKN3.250415.088/12345:user/release-keys"))
        self.assertNotIn("primaryProductCode", read(line + "\n# Product Other_Product, device DV8919-KLT,"))

    def test_primary_metadata_is_not_overwritten_by_newer_android_variant(self):
        folder = self.root / "examples" / "sample-tv"
        (folder / "tv.json").write_text(json.dumps({
            "tv": "Acme TV (irobot)", "os": "Google TV 11", "brand": "Acme",
            "notes": "Android 14 profile is in debloat-android14.txt"
        }), encoding="utf-8")
        (folder / "debloat.txt").write_text(
            "# Acme TV (codename irobot), Google TV / Android 11 (SDK 30), firmware RTM5.220609.003.1585\n"
            "# Another board (Android TV 9), firmware PPR1.180610.011 AP14\n"
            "com.acme.music\n", encoding="utf-8")
        (folder / "debloat-android14.txt").write_text(
            "# Acme TV (codename irobot), Android 14, firmware UKN3.250415.088.V816.0.26.11.16.UOSMATV\n"
            "# Provisional first use; no separate reboot validation.\n"
            "com.acme.variantonly\n", encoding="utf-8")
        profile = importer.build_catalog(self.root)["profiles"][0]
        self.assertEqual("Google TV 11", profile["android"])
        self.assertEqual("Android 11", profile["androidVersion"])
        self.assertEqual("RTM5.220609.003.1585", profile["firmware"])
        self.assertEqual(["com.acme.music"], profile["packages"])
        alternate = next(x for x in profile["additionalLists"] if x["id"] == "android14")
        self.assertNotIn("manualEvidence", alternate)
        self.assertEqual(["com.acme.variantonly"], alternate["packages"])

    def test_declared_google_tv_release_not_replaced_by_comparison_tv(self):
        folder = self.root / "examples" / "sample-tv"
        (folder / "tv.json").write_text(json.dumps({
            "tv": "Acme Q55", "os": "Google TV 14", "brand": "Acme"
        }), encoding="utf-8")
        (folder / "debloat.txt").write_text(
            "# Acme Q55, device sepolia\n"
            "# Google TV 14 (API 34), firmware UKN6.260116.046\n"
            "# Another Acme TV (Android TV 9) is a different set.\n"
            "com.acme.music\n", encoding="utf-8")
        profile = importer.build_catalog(self.root)["profiles"][0]
        self.assertEqual("Android TV 14", profile["androidVersion"])
        self.assertEqual("UKN6.260116.046", profile["firmware"])

    def test_primary_and_variant_lists_are_not_mixed(self):
        profile = importer.build_catalog(self.root)["profiles"][0]
        self.assertNotIn("com.acme.browser", set(profile["packages"]))
        self.assertIn("com.acme.browser", {
            package for variant in profile["additionalLists"] for package in variant["packages"]
        })

    def test_only_standalone_active_usage_caveats_are_conditional(self):
        path = next(self.root.glob("examples/*/debloat.txt"))
        path.write_text("""com.vendor.help # keep if used
com.vendor.sync # keep this one if you use the Calendar card
com.vendor.reader # keep if anyone needs the screen reader
com.vendor.input # keep if used, required for TV
com.vendor.core # keep if used
# Keep: com.vendor.core
com.vendor.admin # do not disable
com.vendor.admin # keep if used
com.vendor.unchecked # untested
com.vendor.unchecked # keep if used
# com.vendor.disabled # keep if used
""", encoding="utf-8")
        notes = importer.primary_safety_notes(path)
        self.assertEqual(["com.vendor.help", "com.vendor.sync"], notes["keepIfUsedPackages"])
        self.assertEqual(7, len(notes["keepPackages"]))
        alt = path.with_name("debloat-alt.txt")
        alt.write_text("com.vendor.help # keep if used\n", encoding="utf-8")
        self.assertEqual({"keepPackages": ["com.vendor.help"]}, importer.primary_safety_notes(alt))

    def test_commented_explicit_keep_reason_is_negative_not_positive(self):
        primary = next(self.root.glob("examples/*/debloat.txt"))
        primary.write_text(
            "com.acme.play # ordinary app\n"
            "# com.acme.clock # Keep enabled: syncs TV time zone; mentions com.other.app\n"
            "# com.acme.partner # keep while stock Home is active: Inputs disappear\n"
            "# com.acme.usb # USB firmware upgrade, kept: needed for OTA\n"
            "# com.acme.voice # keep if used\n"
            "# com.acme.choice # commented out by owner's choice\n"
            "# com.acme.free # keep by choice: owner's preference\n", encoding="utf-8")
        alternate = primary.with_name("debloat-alt.txt")
        alternate.write_text("com.acme.browser\n# com.acme.remote # KEEP: remote stops working\n", encoding="utf-8")
        profile = importer.build_catalog(self.root)["profiles"][0]
        self.assertEqual(["com.acme.play"], profile["packages"])
        self.assertEqual(["com.acme.clock", "com.acme.partner", "com.acme.usb"], profile["keepPackages"])
        self.assertEqual(["com.acme.remote"], profile["additionalLists"][0]["keepPackages"])
        self.assertNotIn("keepIfUsedPackages", profile)

    def test_primary_notes_preserve_explicit_keep_and_reinstallation(self):
        primary = next(self.root.glob("examples/*/debloat.txt"))
        with primary.open("a", encoding="utf-8") as source:
            source.write("com.acme.restored # installed itself after a reboot\n"
                         "com.acme.reenabled # re-enabled at reboot\n"
                         "com.acme.reinstalled # reinstalled during the run\n"
                         "com.acme.untested # installed during session; not tested\n"
                         "com.acme.keepalive # remote keeps working\n"
                         "# Keep: com.acme.protected (needed for playback)\n")
        profile = importer.build_catalog(self.root)["profiles"][0]
        self.assertEqual(["com.acme.reenabled", "com.acme.reinstalled", "com.acme.untested"], profile["nonPositivePrimaryPackages"])
        self.assertEqual(["com.acme.restored"], profile["manualOnlyPrimaryPackages"])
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

    def test_inspected_keep_block_distinguishes_roles_and_owner_choices(self):
        primary = next(self.root.glob("examples/*/debloat.txt"))
        with primary.open("a", encoding="utf-8") as source:
            source.write("# Kept deliberately, checked with `dumpsys package`:\n"
                         "#   com.acme.input, com.acme.remote   HDMI and remote; mentions com.other.app\n"
                         "#   com.acme.cast, com.acme.share,\n"
                         "#   com.acme.dlna   casting, kept by owner's choice\n"
                         "#   com.acme.settings  quick-settings receivers\n"
                         "#\n#   com.acme.unrelated   outside inspected block\n")
        profile = importer.build_catalog(self.root)["profiles"][0]
        self.assertEqual(["com.acme.input", "com.acme.remote", "com.acme.settings"], profile["keepPackages"])
        self.assertEqual(["com.acme.cast", "com.acme.dlna", "com.acme.share"], profile["ownerChoiceKeepPackages"])
        self.assertNotIn("com.other.app", profile["keepPackages"])
        self.assertNotIn("com.acme.unrelated", profile["keepPackages"])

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

    def test_catalogue_audit_requires_the_pinned_revision_and_pairs_by_id(self):
        old = {"sourceRevision": "abc", "profiles": [{"id": "B"}, {"id": "A", "board": "old"}]}
        new = {"sourceRevision": "abc", "profiles": [{"id": "A", "board": "new"}, {"id": "B"}]}
        self.assertEqual([("A", "board", "old", "new")], compare(old, new))
        with self.assertRaises(ValueError):
            compare(old, dict(new, sourceRevision="different"))

    def test_semantic_diff_exposes_changes_without_count_delta(self):
        before = {"sourceRevision": "same", "profiles": [{"id": "one", "board": "old", "packages": ["com.acme.old"]}],
                  "commonPackages": [{"packageName": "com.acme.old"}]}
        after = {"sourceRevision": "same", "profiles": [{"id": "one", "board": "new", "packages": ["com.acme.new"],
                  "additionalLists": [{"id": "variant", "keepPackages": ["com.acme.keep"]}]}],
                  "commonPackages": [{"packageName": "com.acme.new"}]}
        diff = summarize(before, after)
        self.assertTrue(diff["sameRevision"])
        self.assertEqual({"one": ["board"]}, diff["changedIdentity"])
        self.assertEqual({"one": ["additionalLists"]}, diff["changedSafety"])
        self.assertEqual({"one": {"added": ["com.acme.new"], "removed": ["com.acme.old"]}}, diff["changedPrimaryLists"])
        self.assertEqual(["com.acme.new"], diff["addedPackages"])
        # Intake of a model observation changes identity metadata, not safety or membership.
        observed = {"sourceRevision": "same", "profiles": [{"id": "one", "primaryReportedAndroidModel": "TV"}], "commonPackages": []}
        comparison = summarize({"sourceRevision": "same", "profiles": [{"id": "one"}], "commonPackages": []}, observed)
        self.assertEqual({"one": ["primaryReportedAndroidModel"]}, comparison["changedIdentity"])
        self.assertEqual({}, comparison["changedSafety"])
        self.assertEqual({}, comparison["changedPrimaryLists"])

    def test_reported_model_must_be_bound_to_the_first_fingerprint(self):
        f = next(self.root.glob("examples/*/debloat.txt"))
        fp = "TCL/C02_4K_US/BeyondTV:9/PPR1.180610.011/AP12:user/release-keys"
        def evidence(description, suffix=""):
            f.write_text(f"# {description}\n# Fingerprint: {fp}\n{suffix}com.test.app\n", encoding="utf-8")
            return importer.primary_report_evidence(f)
        text = 'Retail TV (reports as "Smart TV", device BeyondTV)'
        self.assertEqual("Smart TV", evidence(text)["primaryAndroidModel"])
        props = "ro.product.model=Screen 7  ro.product.device=BeyondTV  ro.product.manufacturer=Factory"
        self.assertEqual("Screen 7", evidence(props)["primaryAndroidModel"])
        for description in ("Retail TV", text.replace("BeyondTV", "OtherTV"), props.replace("BeyondTV", "OtherTV"),
                            text + ' reports as "Other TV"', "Retail TV\n# Second unit: " + text):
            self.assertNotIn("primaryAndroidModel", evidence(description))
        self.assertNotIn("primaryAndroidModel", evidence("Retail TV", "# Second unit:\n# " + props + "\n"))
        result = evidence(text, "# Batch 1: disable together\ncom.test.pair\n"
                          "# Batch 2: optional promos\ncom.test.promos\n"
                          "# Batch 3: owner choice\ncom.test.choice\n"
                          "# Batch 4: after changing Home\n")
        self.assertEqual(["com.test.app", "com.test.choice", "com.test.pair"], result["conditionalBatchPackages"])

    def test_board_identity_uses_only_primary_hardware_fields(self):
        folder = next((self.root / "examples").iterdir())
        primary = folder / "debloat.txt"
        alternate = folder / "debloat-alt.txt"
        alternate.write_text("# Second unit: TV (board other123), Android TV 11\ncom.acme.other\n", encoding="utf-8")
        def board(header, tv=None):
            primary.write_text(header + "com.acme.music\n", encoding="utf-8")
            return importer.primary_board(folder, tv or {})
        self.assertEqual("mac6p", board('# RCA Android TV\n# ro.board.platform=rtd285o  ro.product.board=mac6p  ~1.5 GB RAM\n'))
        self.assertEqual("m7632", board('# BenQ E55-750\n# Built by Changhong (ro.product.model="AI PONT", product DVB96BQ, board m7632), MediaTek\n'))
        self.assertEqual("BARTU", board('# JVC Android TV (product BARTU_Jvc, device menlo, board BARTU, MediaTek mt5867)\n'))
        self.assertEqual("alimos", board('# BenQ E55-760\n# GTVU64BQ on board "alimos", MediaTek\n'))
        for header in ('# MediaTek m7322; this board is likely\n# Home on this board: com.google.android.tvlauncher\n',
                       '# TV (platform merak)\n# ro.board.platform=merak\n',
                       '# Retail TV\n# Second unit: TV (board other123)\n',
                       '# TV uses the board: the settings menu\n',
                       '# TV\n# ro.product.board=board1 ro.product.board=board2\n'):
            self.assertIsNone(board(header), header)
        self.assertIsNone(board('# TV (board board123)\n', {"board": "other123"}))

    def test_only_explicit_same_product_separated_android_variant_is_scoped(self):
        folder = next((self.root / "examples").iterdir())
        p = folder / "debloat.txt"
        v = folder / "debloat-android11.txt"
        primary = '# Xiaomi TV Stick (model MiTV-AYFR0, codename soul), Android TV 14 (SDK 34)\n# firmware UKG3.250107.001 / V816.0.26.6.10.UZFAATK.\n# Fingerprint: Xiaomi/soul/soul:14/UKG3.250107.001/V816.0.26.6.10.UZFAATK:user/release-keys\n# use debloat-android11.txt in this folder. Do not combine the two lists.\ncom.acme.wall\n'
        variant = '# Xiaomi TV Stick (model MiTV-AYFR0, codename soul), Android TV 11 (SDK 30),\n# firmware RTT0.211222.001.1546.\ncom.acme.wall # re-enabled at reboot\n# Keep: com.acme.input\n'
        p.write_text(primary, encoding="utf-8"); v.write_text(variant, encoding="utf-8")
        self.assertEqual(30, importer.separate_android_variant(p, v))
        row = next(x for x in importer.build_catalog(self.root)["profiles"][0]["additionalLists"] if x["id"] == "android11")
        self.assertEqual(30, row["separateAndroidSdk"])
        self.assertEqual(["com.acme.wall"], row["nonPositivePrimaryPackages"])
        self.assertEqual(["com.acme.input"], row["keepPackages"])
        for bad in (variant.replace('codename soul', 'codename other'), variant.replace('MiTV-AYFR0','MiTV-other'), variant.replace('SDK 30','SDK 34'), variant.replace('firmware RTT0.211222.001.1546','firmware unknown')):
            v.write_text(bad, encoding="utf-8"); self.assertIsNone(importer.separate_android_variant(p, v))
        v.write_text(variant, encoding="utf-8")
        p.write_text(primary.replace('Do not combine the two lists.', 'See also this list.'), encoding="utf-8")
        self.assertIsNone(importer.separate_android_variant(p, v))

    def test_variant_manual_proof_requires_distinct_firmware_and_documented_reboot(self):
        folder = next((self.root / "examples").iterdir())
        p = folder / "debloat.txt"
        v = folder / "debloat-android11.txt"
        p.write_text('# Acme TV (model Demo-123, codename demo), Android TV 14 (SDK 34)\n# Fingerprint: Acme/demo/demo:14/UKG3.250107.001/1001:user/release-keys\ncom.acme.old\n', encoding="utf-8")
        good = ('# Acme TV (model Demo-123, codename demo), Android TV 11 (SDK 30),\n'
                '# firmware RTT0.211222.001.1546.\n# The active packages were disabled and checked again after a reboot.\n'
                '#\n# Casting, off by the tested owner\'s choice\ncom.acme.cast\n\n# Telemetry\ncom.acme.log\n'
                'com.acme.reenabled # re-enabled at reboot\ncom.acme.late # installed during session\n'
                'com.acme.choice # re-enable if needed\ncom.google.android.tungsten.setupwraith\n')
        profile = {"manufacturer": "Acme"}
        v.write_text(good, encoding="utf-8")
        evidence = importer.variant_manual_evidence(p, v, profile)
        self.assertEqual("RTT0.211222.001.1546", evidence["combinedFirmware"])
        self.assertEqual("Demo-123", evidence["model"])
        self.assertEqual(["com.acme.log"], evidence["rebootCheckedPackages"])
        for bad in (good.replace('checked again after a reboot','not yet checked'),
                    good.replace('codename demo','unknown hardware'), good.replace('model Demo-123','retail TV'),
                    good.replace('RTT0.211222.001.1546','UKG3.250107.001.1001'),
                    good.replace('SDK 30','SDK 34'), good.replace('firmware RTT0.211222.001.1546','firmware unknown')):
            v.write_text(bad, encoding="utf-8")
            self.assertIsNone(importer.variant_manual_evidence(p, v, profile), bad)

    def test_primary_device_provenance_never_uses_an_alternate_or_secondary_unit(self):
        folder = next((self.root / "examples").iterdir())
        primary = folder / "debloat.txt"
        alternative = folder / "debloat-alt.txt"
        alternative.write_text('# Another unit (device neighbour), Android 11\ncom.acme.other\n', encoding="utf-8")
        primary.write_text('# TV (brand Acme, device osaka, product ACME)\n'
                           '# Android 14. Same family as another unit (device redwood).\n'
                           '# Unit 2: TV (device redwood)\ncom.acme.music\n', encoding="utf-8")
        self.assertEqual("osaka", importer.build_catalog(self.root)["profiles"][0]["device"])
        primary.write_text('# TV (no Android codename recorded)\n# Second unit (device redwood)\n'
                           'com.acme.music\n', encoding="utf-8")
        self.assertIsNone(importer.build_catalog(self.root)["profiles"][0]["device"])
        primary.write_text('# TV uses this device for playback.\n# Device owner settings are unchanged.\n'
                           'com.acme.music\n', encoding="utf-8")
        self.assertIsNone(importer.build_catalog(self.root)["profiles"][0]["device"])
        primary.unlink()
        self.assertIsNone(importer.build_catalog(self.root)["profiles"][0]["device"])

    def test_primary_device_requires_unambiguous_identity(self):
        folder = next((self.root / "examples").iterdir())
        primary = folder / "debloat.txt"
        fingerprint = "Maker/TV/board123:11/RTM4.220307.164/7100:user/release-keys"
        def device(header, tv=None):
            primary.write_text(header + "com.acme.music\n", encoding="utf-8")
            return importer.primary_device_code(folder, tv or {})
        self.assertEqual("board123", device(f'# TV (device board123 / product TV)\n# Fingerprint: {fingerprint}\n'))
        self.assertEqual("board123", device(f'# TV (device board123, model Acme)\n# ro.product.device\n# is the system codename\n'))
        self.assertEqual("board123", device('# TV\n# Device: board123\n'))
        self.assertEqual("board123", device('# TV\n# ro.product.device=board123\n'))
        self.assertIsNone(device(f'# TV (device different, model Acme)\n# Fingerprint: {fingerprint}\n'))
        self.assertIsNone(device('# TV (device board123, model Acme)\n', {"device": "other"}))
        self.assertIsNone(device('# TV\n# Unit 2: (device other)\n'))

    def test_owner_choice_section_does_not_authorize_automatic_cleanup(self):
        rows = ["# ---- 1. Telemetry ----", "com.acme.analytics", "# ---- 2. Off by choice: voice assistants not used ----",
                "com.acme.voice", "# com.acme.keep", "com.acme.alexa", "# ---- 3. Promos ----", "com.acme.promo"]
        self.assertEqual(["com.acme.alexa", "com.acme.voice"], importer.conditional_batches(rows))

    def test_tagged_android_model_requires_same_primary_product(self):
        path = next(self.root.glob("examples/*/debloat.txt"))
        fp = "Maker/TVPROD/device123:11/RTM4.220307.164/7100:user/release-keys"
        def evidence(header):
            path.write_text(f"# {header}\n# Fingerprint: {fp}\ncom.acme.music\n", encoding="utf-8")
            return importer.primary_report_evidence(path)
        self.assertEqual("Android TV", evidence('Retail TV (model string "Android TV", product TVPROD)')["primaryAndroidModel"])
        self.assertEqual("Android_TV", evidence('Retail TV (product TVPROD, device device123, model Android_TV)')["primaryAndroidModel"])
        self.assertEqual("Android TV", evidence('Retail TV (device device123, product TVPROD, model "Android TV")')["primaryAndroidModel"])
        for header in ['Retail TV (model string "Android TV", product OTHER)',
                       'Retail TV (model "Retail TV", product TVPROD)',
                       'Retail TV (model string "Android TV", product TVPROD, device different)',
                       'Retail TV (model string "Android TV", product TVPROD / OTHER)',
                       'Retail TV\n# Second unit (model string "Android TV", product TVPROD)']:
            self.assertNotIn("primaryAndroidModel", evidence(header), header)

    def test_explicit_reported_model_stays_separate_from_exact_identity(self):
        path = next(self.root.glob("examples/*/debloat.txt"))
        fp = "Maker/G08_4K_GB/G08:12/STT2.221228.001/AS34:user/release-keys"
        def evidence(header, fingerprint=fp):
            path.write_text(f"# {header}\n# Fingerprint: {fingerprint}\ncom.acme.music\n", encoding="utf-8")
            return importer.primary_report_evidence(path)
        for header, expected in (
                ('Retail TV, ro.product.model "Smart TV Pro", device G08, product G08_4K_GB', 'Smart TV Pro'),
                ('Retail TV, `ro.product.model` Smart TV Pro, device G08', 'Smart TV Pro'),
                ('Retail TV, ro.product.model=Smart TV Pro  ro.product.device=G08', 'Smart TV Pro'),
                ('Retail TV, Android model string: "Smart TV Pro".', 'Smart TV Pro'),
                ('Retail TV, reports model "Smart TV Pro", product G08_4K_GB, device G08', 'Smart TV Pro'),
                ('Retail TV\n# Model "Smart TV Pro", device G08', 'Smart TV Pro'),
                ('Retail TV, ro.product.model="Smart TV Pro". 1920x1080', 'Smart TV Pro'),
                ('Retail TV, reports model/device strings "ATV G08"/"G08"', 'ATV G08')):
            result = evidence(header)
            self.assertEqual(expected, result.get('primaryReportedAndroidModel'), header)
            self.assertNotIn('primaryAndroidModel', result, header)
        for header in ('Retail TV model Smart TV Pro',
                       'Retail TV\n# Second unit: ro.product.model "Smart TV Pro"',
                       'Retail TV, ro.product.model "Smart TV Pro", device G07',
                       'Retail TV, ro.product.model "Smart TV Pro", product OTHER',
                       'Retail TV, ro.product.model "Smart TV Pro", product G08_4K_GB/OTHER',
                       'Retail TV, reports model/device strings "ATV G08"/"G07"',
                       'Retail TV, ro.product.model "Smart TV Pro", ro.product.model "Different"'):
            result = evidence(header)
            self.assertNotIn('primaryReportedAndroidModel', result, header)
        self.assertNotIn('primaryReportedAndroidModel', evidence('Retail TV ro.product.model "Smart TV Pro"', fp.rsplit(':', 1)[0]))

    def test_unnumbered_owner_choice_and_explicit_row_conditions_are_not_automatic(self):
        rows = ["# Promo apps", "com.acme.promo", "", "# Google apps, off by the owner's choice",
                "com.acme.voice", "com.acme.games", "", "# Diagnostics", "com.acme.feedback",
                "com.acme.serial # re-enable if used by your setup", "com.acme.region # not present in the tested region"]
        self.assertEqual(["com.acme.games", "com.acme.region", "com.acme.serial", "com.acme.voice"],
                         importer.conditional_batches(rows))

    def test_primary_full_build_formats_and_conflicting_reports(self):
        for line in (
            "Android TV 9 (SDK 28), build PPR1.180610.011 / incremental AP12.",
            "Android TV 9, firmware PPR1.180610.011 build AP12",
            "Android TV 9, firmware PPR1.180610.011 AP12, security patch 2020-01-01",
            "Android TV 9, firmware PPR1.180610.011 (incremental AP12).",
        ):
            self.assertEqual({"buildId": "PPR1.180610.011", "incremental": "AP12"},
                             importer.primary_firmware_identity([line]))
        fp = "TCL/C02_4K_US/BeyondTV:9/PPR1.180610.011/AP12:user/release-keys"
        self.assertEqual({"buildId": "PPR1.180610.011", "incremental": "AP12", "fingerprint": fp},
                         importer.primary_firmware_identity(["Fingerprint: " + fp]))
        self.assertIsNone(importer.primary_firmware_identity(["firmware PPR1.180610.011 (2026-02-15)"]))
        self.assertIsNone(importer.primary_firmware_identity(["firmware PPR1.180610.011 release-keys"]))
        self.assertIsNone(importer.primary_firmware_identity(["firmware PPR1.180610.011 AP12", "firmware PPR1.180610.011 AP13"]))
        self.assertIsNone(importer.primary_firmware_identity(["Same board as another unit: firmware PPR1.180610.011 AP12"]))
        self.assertEqual({"buildId": "PPR1.180610.011", "incremental": "AP12"},
                         importer.primary_firmware_identity(["firmware PPR1.180610.011 AP12", "Second unit: firmware PPR1.180610.011 AP13"]))

    def test_rejects_empty_source_tree(self):
        empty = self.root / "empty"
        empty.mkdir()
        with self.assertRaises(ValueError):
            importer.build_catalog(empty)


if __name__ == "__main__":
    unittest.main()
