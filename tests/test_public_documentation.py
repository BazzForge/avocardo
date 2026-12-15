"""Catch broken local documentation links before a public release."""
import re
import unittest
from pathlib import Path
from urllib.parse import unquote

ROOT = Path(__file__).resolve().parents[1]
DOCS = ("README.md", "SECURITY.md", "docs/quick-start.md",
        "docs/help-and-privacy.md", "docs/public-readiness.md", "docs/beta-testing.md", "docs/showcase.md",
        "docs/home-assistant-install.md", "docs/marketplace.md", "docs/screenshot-plan.md", "docs/showcase/README.md",
        "home-assistant-card/README.md", "home-assistant-history/README.md")
LINK = re.compile(r'\]\(([^)\s]+)\)|\b(?:src|href)="([^"]+)"')

class PublicDocumentationTest(unittest.TestCase):
    def test_local_links_and_images_exist(self):
        for name in DOCS:
            path = ROOT / name
            for match in LINK.finditer(path.read_text(encoding="utf-8")):
                target = match.group(1) or match.group(2)
                if target.startswith(("#", "http://", "https://", "mailto:")):
                    continue
                relative = unquote(target.split("#", 1)[0])
                with self.subTest(document=name, target=target):
                    dest = (path.parent / relative).resolve()
                    self.assertTrue(dest.is_relative_to(ROOT))
                    self.assertTrue(dest.exists(), f"Missing local destination: {target}")
    def test_experimental_warning_retained(self):
        self.assertIn("DO NOT INSTALL ON PRODUCTION SYSTEMS", (ROOT / "README.md").read_text())

    def test_beta_readiness_not_claimed_as_certified(self):
        guide = (ROOT / "docs/beta-testing.md").read_text()
        self.assertIn("No new test results are claimed", guide)
        self.assertIn("No official catalogue listing", guide)
        self.assertIn("Fresh Android installation", (ROOT / "docs/public-readiness.md").read_text())
        self.assertIn("docs/beta-testing.md", (ROOT / "README.md").read_text())
