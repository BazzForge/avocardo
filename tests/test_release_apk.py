"""Exercise release archive checks with synthetic APKs, no signing material."""
import importlib.util
from pathlib import Path
import tempfile
import unittest
import zipfile

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("release_apk", ROOT / "tools/check_release_apk.py")
checker = importlib.util.module_from_spec(spec)
spec.loader.exec_module(checker)


class ReleaseAPKTest(unittest.TestCase):
    def test_exact_assets_and_reject_missing_or_changed_content(self):
        expected = checker.expected_assets(ROOT)
        self.assertEqual(len(expected), 7)
        self.assertIn("assets/legal/NOTICE", expected)
        self.assertIn("assets/history-dashboard/history-card.js", expected)
        with tempfile.TemporaryDirectory() as folder:
            apk = Path(folder) / "fixture.apk"
            complete = dict(expected, **{"AndroidManifest.xml": b"fixture", "classes.dex": b"fixture"})
            def write(files):
                with zipfile.ZipFile(apk, "w") as z:
                    for name, data in files.items():
                        z.writestr(name, data)
            write(complete)
            self.assertEqual(checker.verify(apk), len(expected))
            for name in expected:
                with self.subTest(name=name):
                    changed = dict(complete)
                    changed[name] = b"changed"
                    write(changed)
                    with self.assertRaisesRegex(ValueError, "Candidate asset differs"):
                        checker.verify(apk)
                    del changed[name]
                    write(changed)
                    with self.assertRaisesRegex(ValueError, "Candidate asset differs"):
                        checker.verify(apk)
            incomplete = dict(complete)
            del incomplete["classes.dex"]
            write(incomplete)
            with self.assertRaisesRegex(ValueError, "Missing APK runtime"):
                checker.verify(apk)
