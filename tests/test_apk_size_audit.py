"""Test APK size audit rules independently of Android build tools."""
from pathlib import Path
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))
from audit_apk_size import inventory, providers

class SizeAuditTest(unittest.TestCase):
    def test_comment_only_differences_normalize_but_provider_order_and_loss_do_not(self):
        a = providers(b"# comment\nfirst.Factory\nsecond.Factory # annotation\n")
        self.assertEqual(a, providers(b"first.Factory\nsecond.Factory\n"))
        self.assertNotEqual(a, providers(b"second.Factory\nfirst.Factory\n"))
        self.assertNotEqual(a, providers(b"first.Factory\n"))
    def test_only_generated_profiles_exempt_from_asset_byte_equality(self):
        with tempfile.TemporaryDirectory() as directory:
            def make(name, content, profile):
                p = Path(directory) / name
                with zipfile.ZipFile(p, "w") as z:
                    z.writestr("assets/history-dashboard/index.html", content)
                    z.writestr("assets/legal/NOTICE", "original notice")
                    z.writestr("assets/dexopt/baseline.prof", profile)
                    z.writestr("META-INF/services/org.eclipse.paho.example", "first.Factory")
                    z.writestr("org/eclipse/paho/example.properties", "original")
                return inventory(p)
            _, original, services, profiles = make("one.apk", b"keep", b"before")
            _, same, services2, profiles2 = make("two.apk", b"keep", b"after")
            _, changed, _, _ = make("three.apk", b"changed", b"after")
            self.assertEqual(original, same)
            self.assertEqual(services, services2)
            self.assertEqual(profiles, profiles2)
            self.assertNotEqual(original, changed)

if __name__ == "__main__":
    unittest.main()
