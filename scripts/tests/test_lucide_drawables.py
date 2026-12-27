import importlib.util
import pathlib
import unittest

SCRIPT = pathlib.Path(__file__).resolve().parents[1] / "generate_lucide_drawables.py"
SPEC = importlib.util.spec_from_file_location("lucide_vectors", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)

class LucideDrawableTests(unittest.TestCase):
    def test_pinned_subset_matches_generated_vectors(self):
        self.assertEqual(MODULE.generate(check=True), 18)

    def test_distributed_license_preserves_both_notices(self):
        license = (MODULE.ROOT / "app/src/main/assets/third_party/lucide/LICENSE").read_text()
        self.assertIn("ISC License", license)
        self.assertIn("Lucide Icons and Contributors", license)
        self.assertIn("The MIT License (MIT)", license)
        self.assertIn("Cole Bemis", license)
