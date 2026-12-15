"""Synthetic artifact fixture: check inventory provenance and path redaction."""
import hashlib
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
import zipfile

ROOT = Path(__file__).resolve().parents[1]


class DependencyNoticeTest(unittest.TestCase):
    def test_inventory_hashes_artifacts_and_excludes_absolute_paths(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            jar = root / "private-build-path" / "example.jar"
            jar.parent.mkdir()
            with zipfile.ZipFile(jar, "w") as archive:
                archive.writestr("META-INF/LICENSE.txt", "Synthetic licence")
                archive.writestr("com/example/Fake.class", b"fixture")
            index = root / "index.json"
            index.write_text(json.dumps([{
                "coordinate": "example:fixture:1.0",
                "filename": jar.name,
                "path": str(jar),
            }]))
            dest = root / "review"
            subprocess.run([sys.executable, str(ROOT / "tools/collect_dependency_notices.py"),
                            str(index), str(dest)], check=True, capture_output=True)
            raw = (dest / "inventory.json").read_text()
            row, = json.loads(raw)
            self.assertNotIn(str(root), raw)
            self.assertNotIn("private-build-path", raw)
            self.assertEqual(row["sha256"], hashlib.sha256(jar.read_bytes()).hexdigest())
            self.assertEqual(row["bytes"], jar.stat().st_size)
            self.assertEqual(row["status"], "review-embedded-notices")
            notice, = row["embedded_notices"]
            self.assertEqual((dest / notice["file"]).read_text(), "Synthetic licence")
            self.assertEqual(notice["sha256"], hashlib.sha256(b"Synthetic licence").hexdigest())

    def test_missing_notices_remain_an_explicit_review_requirement(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            jar = root / "empty.jar"
            with zipfile.ZipFile(jar, "w") as archive:
                archive.writestr("example.class", b"fixture")
            index = root / "index.json"
            index.write_text(json.dumps([{"coordinate": "example:empty:1", "path": str(jar)}]))
            dest = root / "review"
            subprocess.run([sys.executable, str(ROOT / "tools/collect_dependency_notices.py"),
                            str(index), str(dest)], check=True, capture_output=True)
            row, = json.loads((dest / "inventory.json").read_text())
            self.assertEqual(row["embedded_notices"], [])
            self.assertEqual(row["status"], "obtain-upstream-licence-and-notices")
