"""Check the manual HA install tree without importing Home Assistant."""
import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

class HomeAssistantInstallTest(unittest.TestCase):
    def test_branded_integration_is_complete(self):
        folder = ROOT / "custom_components" / "avocardo_history"
        manifest = json.loads((folder / "manifest.json").read_text())
        self.assertEqual(manifest["domain"], folder.name)
        self.assertTrue(manifest["config_flow"])
        self.assertEqual(manifest["issue_tracker"], "https://github.com/BazzForge/avocardo/issues")
        self.assertIn("BazzForge/avocardo/", manifest["documentation"])
        for name in ("__init__.py", "config_flow.py", "sensor.py", "history.py",
                     "dashboard_install.py", "history-card.js", "journal_receiver.py",
                     "journal_router.py", "mqtt_overview.py", "read_api.py", "video_titles.py"):
            self.assertTrue((folder / name).is_file(), name)
        for path in folder.glob("*.py"):
            compile(path.read_text(), str(path), "exec")
        self.assertEqual(json.loads((folder / "strings.json").read_text()),
                         json.loads((folder / "translations/en.json").read_text()))
    def test_manual_card_and_dashboard_resource(self):
        player = (ROOT / "home-assistant-card/viewmetry-card.js").read_text()
        self.assertIn('customElements.define("media-bridge-card"', player)
        folder = ROOT / "custom_components/avocardo_history"
        self.assertIn('custom:avocardo-history-query-card', (folder / "dashboard_install.py").read_text())
        self.assertIn("/avocardo-history-assets/history-0110.js", (folder / "__init__.py").read_text())
        guide = (ROOT / "docs/home-assistant-install.md").read_text()
        self.assertIn("www/viewmetry/viewmetry-card.js", guide)
        self.assertIn("custom_components/avocardo_history/manifest.json", guide)
        self.assertIn("Never run both History integrations", guide)
