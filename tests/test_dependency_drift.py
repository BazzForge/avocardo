import importlib.util
import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("dependency_drift", ROOT / "tools/check_dependency_drift.py")
checker = importlib.util.module_from_spec(spec)
spec.loader.exec_module(checker)


class DependencyDriftTest(unittest.TestCase):
    def test_observed_baseline_and_notice_coordinates(self):
        rows = json.loads((ROOT / "tools/dependency-baseline.json").read_text())["artifacts"]
        self.assertEqual(len(checker.pairs(rows)), 36)
        notices = (ROOT / "THIRD_PARTY_NOTICES.md").read_text()
        for coordinate, _ in checker.pairs(rows):
            self.assertIn(coordinate, notices)
        self.assertEqual(checker.differences(rows, list(reversed(rows)) + rows[:2]), ([], []))

    def test_changes_detected_even_when_count_matches(self):
        a = {"coordinate": "example:lib:1", "artifact": "lib-1.jar"}
        b = {"coordinate": "example:lib:2", "artifact": "lib-2.jar"}
        self.assertEqual(checker.differences([a], [b]),
                         ([("example:lib:2", "lib-2.jar")], [("example:lib:1", "lib-1.jar")]))
        self.assertEqual(checker.differences([a], [a, b]), ([("example:lib:2", "lib-2.jar")], []))
        with self.assertRaises(ValueError):
            checker.pairs([])
        with self.assertRaises(ValueError):
            checker.pairs([dict(a, artifact="../private.jar")])
