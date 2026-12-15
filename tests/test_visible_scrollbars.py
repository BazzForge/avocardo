"""Static checks for persistent indicators; physical rendering needs device testing."""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1] / "app/src/main/java/uk/co/avocardo"


class VisibleScrollbarsTest(unittest.TestCase):
    def test_shared_policy(self):
        source = (ROOT / "VisibleScrollbars.java").read_text()
        self.assertIn("setVerticalScrollBarEnabled(true)", source)
        self.assertIn("setScrollbarFadingEnabled(false)", source)
        self.assertIn("setScrollBarSize(width)", source)
        self.assertIn("SCROLLBARS_INSIDE_INSET", source)
        self.assertIn("Appearance.high(context)", source)
        self.assertRegex(source, r"if\(Build.VERSION.SDK_INT>=29\)\s*\{\s*view.setVerticalScrollbarThumbDrawable")
        self.assertIn("setVerticalScrollbarTrackDrawable", source)

    def test_all_owned_scrollviews_use_policy(self):
        for name in ("MainActivity.java", "SetupActivity.java", "TvLicenceDialog.java"):
            source = (ROOT / name).read_text()
            self.assertIn("VisibleScrollbars.create(", source)
            self.assertIsNone(re.search(r"new\s+ScrollView\s*\(", source), name)
        history = (ROOT / "HistoryDashboardActivity.java").read_text()
        self.assertRegex(history, r"web=new WebView\(this\);\s*VisibleScrollbars.apply\(web,")
        self.assertIn("settings.setBlockNetworkLoads(true)", history)
