"""Exercise the actual publisher verification block with mocked SDK tool output.

The real APK is still independently verified by apksigner/aapt in main CI.
"""
import os
from pathlib import Path
import subprocess
import tempfile
import textwrap
import unittest

ROOT = Path(__file__).resolve().parents[2]
CERT = "Signer #1 certificate SHA-256 digest: 22b4f71da5f543e933780f05f8573783ad4718036b5bfc1b36fe258695e30917\n"
METADATA = "package: name='com.rftv.launcher' versionCode='41' versionName='0.9.29'\nsdkVersion:'24'\ntargetSdkVersion:'28'\n"


class ReleaseVerificationTest(unittest.TestCase):
    def run_verification(self, actual_cert=CERT, actual_metadata=METADATA, reported_metadata=METADATA):
        workflow = (ROOT / ".github/workflows/publish-release.yml").read_text()
        start = workflow.index("          # Inspect the actual APK")
        end = workflow.index("          # Normalize the checksum filename", start)
        script = "set -euo pipefail\nAPK=app-release.apk\n" + textwrap.dedent(workflow[start:end])
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            tools = root / "sdk/build-tools/35.0.0"
            tools.mkdir(parents=True)
            for name, output in (("apksigner", "actual-signature.fixture"), ("aapt", "actual-metadata.fixture")):
                tool = tools / name
                tool.write_text("#!/bin/sh\ncat " + output + "\n")
                tool.chmod(0o755)
            for name, value in {
                "signature.txt": CERT,
                "apk-metadata.txt": reported_metadata,
                "actual-signature.fixture": actual_cert,
                "actual-metadata.fixture": actual_metadata,
            }.items():
                (root / name).write_text(value)
            env = dict(os.environ, ANDROID_HOME=str(root / "sdk"))
            return subprocess.run(["bash", "-c", script], cwd=root, env=env, capture_output=True, text=True)

    def test_correct_certificate_and_metadata_pass(self):
        result = self.run_verification()
        self.assertEqual(result.returncode, 0, result.stderr)

    def test_report_cannot_hide_wrong_actual_signer(self):
        self.assertNotEqual(self.run_verification(actual_cert=CERT.replace("22b4", "abcd")).returncode, 0)

    def test_additional_signer_is_rejected(self):
        self.assertNotEqual(self.run_verification(actual_cert=CERT + "Signer #2 certificate SHA-256 digest: abcdef\n").returncode, 0)

    def test_report_cannot_hide_wrong_version(self):
        self.assertNotEqual(self.run_verification(actual_metadata=METADATA.replace("41", "42")).returncode, 0)

    def test_wrong_abi_is_rejected_even_if_report_agrees(self):
        bad = METADATA + "native-code: 'x86_64'\n"
        self.assertNotEqual(self.run_verification(actual_metadata=bad, reported_metadata=bad).returncode, 0)


if __name__ == "__main__":
    unittest.main()
