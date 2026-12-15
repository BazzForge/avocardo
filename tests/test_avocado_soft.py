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
                    self.assertEqual(shape.find("corners").get(A+"radius"), "28dp")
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
