"""Static presentation regressions; Android rendering still requires device acceptance."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

MAIN = Path(__file__).resolve().parents[1] / "app/src/main"
JAVA = MAIN / "java/uk/co/avocardo"
A = "{http://schemas.android.com/apk/res/android}"


class AvocadoSoftTest(unittest.TestCase):
    def test_flat_rounded_button_resources_and_states(self):
        for mode in ("light", "dark"):
            for kind in ("primary", "outline"):
                root = ET.parse(MAIN / f"res/drawable/buddy_{mode}_{kind}.xml").getroot()
                self.assertEqual(root.tag, "selector")
                self.assertEqual(len(root), 4)
                self.assertEqual(root[0].get(A+"state_enabled"), "false")
                self.assertEqual(root[1].get(A+"state_pressed"), "true")
                self.assertEqual(root[2].get(A+"state_focused"), "true")
                self.assertEqual(root[3].attrib, {})
                for item in root:
                    shape = item.find("shape")
                    self.assertIsNotNone(shape.find("solid"))
                    self.assertIsNone(shape.find("gradient"))
                    self.assertEqual(shape.find("corners").get(A+"radius"), "@dimen/buddy_corner_radius")
        code = (JAVA / "SoftUi.java").read_text()
        self.assertIn("setStateListAnimator(null)", code)
        self.assertIn("setElevation(0)", code)
        self.assertIn("state_focused", code)
        self.assertIn("state_enabled", code)

    def test_existing_actions_retained_and_dialogs_match_theme(self):
        main = (JAVA / "MainActivity.java").read_text()
        self.assertIn('getInt("appearance_theme",1)', main)
        self.assertIn("R.style.BuddyLight:R.style.BuddyDark", main)
        self.assertIn("this::scanLanQr,this::chooseLanReceiver,this::showLanSender", main)
        self.assertIn("pairingTiles(lanPanel)", main)
        for action in ("EXPORT_SETTINGS", "IMPORT_SETTINGS", "VERIFY_SETTINGS", "TRANSFER_SETTINGS"):
            self.assertIn(f"chooseBackup({action})", main)
        self.assertIn("DeviceDirectory.canChangeIdentity", main)
        self.assertIn("DeviceDirectory.target", main)
        self.assertIn("findKnownDevices", main)
        dialog = (JAVA / "TvActionDialog.java").read_text()
        self.assertIn("Appearance.surface(activity)", dialog)
        self.assertIn("Appearance.foreground(activity)", dialog)
        self.assertIn("TvDialogPolicy.vertical", dialog)
        self.assertIn("ScreenshotPolicy.apply(owner,window,true)", dialog)
        self.assertIn("root.addView(footer", dialog)

    def test_navigation_bar_appearance_is_api_qualified(self):
        base = ET.parse(MAIN / "res/values/buddy_themes.xml").getroot()
        modern = ET.parse(MAIN / "res/values-v27/buddy_themes.xml").getroot()
        self.assertFalse(any(item.get("name") == "android:windowLightNavigationBar"
                             for item in base.iter("item")))
        for name, light in (("BuddyLight", "true"), ("BuddyDark", "false")):
            for resources in (base, modern):
                style = resources.find(f"style[@name='{name}']")
                self.assertIsNotNone(style)
                self.assertEqual(style.get("parent"), f"@style/{name}Base")
            self.assertIsNotNone(base.find(f"style[@name='{name}Base']"))
            self.assertEqual(modern.find(f"style[@name='{name}']/item[@name='android:windowLightNavigationBar']").text, light)
        self.assertEqual(base.find("style[@name='BuddyLightBase']/item[@name='android:navigationBarColor']").text, "#20251D")
        self.assertEqual(modern.find("style[@name='BuddyLight']/item[@name='android:navigationBarColor']").text, "#FAF9F4")

    def test_shared_spacing_grouped_navigation_and_refresh_policy(self):
        main = (JAVA / "MainActivity.java").read_text()
        self.assertIn("parent.addView(b,actionSpacing())", main)
        self.assertIn("normalizeActionSpacing(root)", main)
        self.assertIn("lp.topMargin=dp(4);lp.bottomMargin=dp(4)", main)
        for group in ("Everyday", "Device & monitoring", "Help & information", "App preferences"):
            self.assertIn(f'drawerGroup("{group}")', main)
        self.assertIn("if(isLivePage(currentPage))handler.postDelayed", main)
        self.assertIn("||drawerOpen)return;", main)
        self.assertIn("artworkWorker.execute", main)
        self.assertIn("generation!=artworkGeneration", main)
        self.assertIn("options.inSampleSize", main)
        self.assertIn("artworkWorker.shutdownNow()", main)
        self.assertIn("setTextIfChanged", main)

    def test_send_settings_radius_is_shared(self):
        dimensions = ET.parse(MAIN / "res/values/buddy_dimensions.xml").getroot()
        self.assertEqual(dimensions.find("dimen[@name='buddy_corner_radius']").text, "18dp")
        soft = (JAVA / "SoftUi.java").read_text()
        self.assertIn("R.dimen.buddy_corner_radius", soft)
        self.assertIn("setCornerRadius(corner(c))", soft)
        self.assertNotIn("background(c,kind,28)", soft)
        for name in ("MainActivity", "SetupActivity", "TvActionDialog", "TvLicenceDialog", "HistoryPage"):
            source = (JAVA / (name+".java")).read_text()
            self.assertIn("SoftUi.corner(", source)
            self.assertNotIn("setCornerRadius(dp(", source)
        history = (JAVA / "HistoryDashboardActivity.java").read_text()
        self.assertIn("SoftUi.corner(this)", history)
        card = (MAIN / "assets/history-dashboard/history-card.js").read_text()
        self.assertIn("--buddy-corner:/* BUDDY_CORNER */18px", card)
        self.assertIn("border-radius:var(--buddy-corner)", card)
