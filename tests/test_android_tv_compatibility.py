"""Guard Android TV and phone compatibility in every release lane."""
import pathlib
import unittest
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1]
APP = ROOT / "app"
A = "{http://schemas.android.com/apk/res/android}"


class AndroidTvCompatibilityTest(unittest.TestCase):
    def setUp(self):
        self.manifest = ET.parse(APP / "src/main/AndroidManifest.xml").getroot()

    def test_launcher_and_banner(self):
        app = self.manifest.find("application")
        self.assertEqual(app.get(A + "banner"), "@drawable/bridge_banner")
        self.assertTrue(list((APP / "src/main/res").glob("drawable*/bridge_banner.*")))
        activity = next(a for a in app.findall("activity") if a.get(A + "name") == ".MainActivity")
        self.assertEqual(activity.get(A + "exported"), "true")
        categories = set()
        for item in activity.findall("intent-filter"):
            if any(a.get(A + "name") == "android.intent.action.MAIN" for a in item.findall("action")):
                categories.update(c.get(A + "name") for c in item.findall("category"))
        self.assertIn("android.intent.category.LAUNCHER", categories)
        self.assertIn("android.intent.category.LEANBACK_LAUNCHER", categories)

    def test_phone_hardware_and_leanback_are_optional(self):
        features = {f.get(A + "name"): f.get(A + "required") for f in self.manifest.findall("uses-feature")}
        for name in ("android.hardware.touchscreen", "android.hardware.camera",
                     "android.hardware.camera.autofocus", "android.hardware.camera.any",
                     "android.hardware.location", "android.hardware.location.gps",
                     "android.hardware.location.network", "android.hardware.wifi",
                     "android.software.leanback"):
            with self.subTest(feature=name):
                self.assertEqual(features.get(name), "false")

    def test_tv_not_classified_as_handheld(self):
        source = (APP / "src/main/java/uk/co/avocardo/MqttBridge.java").read_text(encoding="utf-8")
        self.assertIn("pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN)", source)
        for feature in ("FEATURE_LEANBACK", "FEATURE_TELEVISION"):
            self.assertIn("!pm.hasSystemFeature(android.content.pm.PackageManager." + feature + ")", source)

    def test_stable_default_and_minimum_sdk(self):
        gradle = (APP / "build.gradle").read_text(encoding="utf-8")
        self.assertIn("minSdk 26", gradle)
        self.assertIn("applicationId 'uk.co.avocardo'", gradle)
        self.assertIn("gradleProperty('avocardoReleaseChannel').orElse('stable')", gradle)


if __name__ == "__main__":
    unittest.main()
