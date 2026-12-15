import importlib.util
import io
import json
from pathlib import Path
import unittest
import zipfile

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("ha_packages", ROOT / "tools/package_ha.py")
package = importlib.util.module_from_spec(spec)
spec.loader.exec_module(package)

class PackageHATest(unittest.TestCase):
    def test_real_tree_and_determinism(self):
        commit = "a" * 40
        names = [(p.relative_to(ROOT)).as_posix() for p in (ROOT / package.HISTORY).rglob("*")
                 if p.is_file() and "__pycache__" not in p.parts]
        read = lambda name: (ROOT / name).read_bytes()
        first = package.packages(read, names, commit)
        self.assertEqual(first, package.packages(read, names, commit))
        self.assertEqual(len(first), 2)
        for name, content in first.items():
            with zipfile.ZipFile(io.BytesIO(content)) as z:
                self.assertIsNone(z.testzip())
                self.assertTrue(all(package.safe_name(n) for n in z.namelist()))
                self.assertTrue(set(package.NOTICE_FILES).issubset(z.namelist()))
                self.assertEqual(json.loads(z.read("SOURCE.json"))["commit"], commit)
                self.assertFalse(any("viewmetry_history" in n or n.startswith("app/") for n in z.namelist()))
                if "History-" in name:
                    self.assertEqual({n.split("/")[1] for n in z.namelist()
                                      if n.startswith("custom_components/")}, {"avocardo_history"})
                    for filename in package.HISTORY_REQUIRED:
                        self.assertEqual(z.read(package.HISTORY + filename), read(package.HISTORY + filename))
                else:
                    self.assertEqual(z.read("dist/avocardo-now-playing.js"),
                                     read("home-assistant-card/viewmetry-card.js"))
                    self.assertIn(b'customElements.define("media-bridge-card"', z.read("dist/avocardo-now-playing.js"))
    def test_reject_unreviewed_runtime_file(self):
        names = [package.HISTORY + n for n in package.HISTORY_REQUIRED] + [package.HISTORY + "unexpected.txt"]
        with self.assertRaisesRegex(ValueError, "Review integration file inventory"):
            package.packages(lambda n: (ROOT / n).read_bytes(), names, "a" * 40)
    def test_reject_unsafe_archive_path(self):
        with self.assertRaises(ValueError):
            package.zip_bytes({"../secret": b"x"})
