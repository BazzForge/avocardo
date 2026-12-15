"""Static security boundary regressions; not a device or penetration test."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

MAIN = Path(__file__).resolve().parents[1] / "app/src/main"
A = "{http://schemas.android.com/apk/res/android}"


class PublicSecurity(unittest.TestCase):
    def test_android_exported_components_are_narrowly_scoped(self):
        app = ET.parse(MAIN / "AndroidManifest.xml").getroot().find("application")
        self.assertEqual(app.get(A+"allowBackup"), "false")
        self.assertEqual(app.get(A+"fullBackupContent"), "false")
        self.assertEqual(app.get(A+"usesCleartextTraffic"), "false")
        expected = {
            ("activity", ".MainActivity"): None,
            ("service", ".UpdateCheckJob"): "android.permission.BIND_JOB_SERVICE",
            ("service", ".MediaListener"): "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE",
            ("service", ".TivimateReader"): "android.permission.BIND_ACCESSIBILITY_SERVICE",
            ("service", ".PlexReader"): "android.permission.BIND_ACCESSIBILITY_SERVICE",
        }
        actual = {(c.tag,c.get(A+"name")): c.get(A+"permission")
                  for c in app if c.tag in ("activity","service","receiver","provider","activity-alias")
                  and c.get(A+"exported") == "true"}
        self.assertEqual(actual, expected)
        for c in app:
            if c.tag in ("activity","service","receiver","provider","activity-alias"):
                self.assertIn(c.get(A+"exported"), ("true","false"))
        providers = app.findall("provider")
        self.assertEqual(len(providers),1)
        provider = providers[0]
        self.assertEqual(provider.get(A+"name"), "androidx.core.content.FileProvider")
        self.assertEqual(provider.get(A+"exported"), "false")
        self.assertEqual(provider.get(A+"grantUriPermissions"), "true")
        self.assertEqual(provider.find("meta-data").get(A+"resource"), "@xml/public_update_paths")
        paths = ET.parse(MAIN / "res/xml/public_update_paths.xml").getroot()
        self.assertEqual([(p.tag,p.get("name"),p.get("path")) for p in paths],
                         [("cache-path","verified_updates","verified-updates/")])

    def test_network_security_has_only_loopback_exception(self):
        root = ET.parse(MAIN / "res/xml/network_security_config.xml").getroot()
        self.assertEqual([n.tag for n in root], ["base-config","domain-config"])
        self.assertEqual(root[0].attrib, {"cleartextTrafficPermitted":"false"})
        self.assertEqual(root[1].attrib, {"cleartextTrafficPermitted":"true"})
        self.assertEqual(len(root[1]),1)
        self.assertEqual(root[1][0].tag,"domain")
        self.assertEqual(root[1][0].text,"127.0.0.1")
        self.assertEqual(root[1][0].attrib,{"includeSubdomains":"false"})

    def test_media_discovery_does_not_decrypt_all_credentials(self):
        root = MAIN / "java/uk/co/avocardo"
        activity = (root / "MainActivity.java").read_text()
        settings = (root / "SecureSettings.java").read_text()
        self.assertNotIn("prefs.getAll()", activity)
        self.assertIn("SecureSettings.open(this).genericMediaKeys()", activity)
        accessor = settings.split("synchronized Set<String> genericMediaKeys(){", 1)[1].split("@Override", 1)[0]
        self.assertIn('n.startsWith("generic_media_")', accessor)
        self.assertIn('n.endsWith("_monitor")', accessor)
        self.assertNotIn("decrypt(", accessor)
        self.assertNotIn("getString(", accessor)
        self.assertNotIn("requireReady(", accessor)

    def test_provider_requests_disable_http_cache_and_redirects(self):
        # Static boundary guard: actual runtime and proxy behavior need device tests.
        for name in ("MetadataEnricher.java", "ConnectionChecks.java"):
            with self.subTest(name=name):
                code = (MAIN / "java/uk/co/avocardo" / name).read_text()
                self.assertEqual(code.count(".openConnection()"), 1)
                start = code.index(".openConnection()")
                end = code.index(".getResponseCode()", start)
                request = code[start:end]
                self.assertIn("setUseCaches(false)", request)
                self.assertIn('setRequestProperty("Cache-Control","no-store, no-cache")', request)
                self.assertIn("setInstanceFollowRedirects(false)", request)

    def test_local_device_directory_transfer_is_explicit(self):
        root = MAIN / "java/uk/co/avocardo"
        directory = (root / "DeviceDirectory.java").read_text()
        backup = (root / "SettingsBackup.java").read_text()
        activity = (root / "MainActivity.java").read_text()
        lan = (root / "LanTransfer.java").read_text()
        settings = (root / "SecureSettings.java").read_text()
        self.assertIn("DeviceDirectory.KEY,GitHubUpdates.TOKEN", settings)
        self.assertIn('settings.remove("device_id")', directory)
        self.assertIn('settings.remove("device_name")', directory)
        self.assertIn("recipient.id.equals(own(prefs).id)", directory)
        self.assertIn("journal.canChangeIdentity()", directory)
        self.assertIn("DeviceDirectory.merge(prefs,(String)value)", backup)
        self.assertIn("recipientOptions(fields", activity)
        self.assertIn("DeviceDirectory.target(", activity)
        self.assertIn('putBoolean("mqtt_enabled",false)', backup)
        self.assertIn("ACPAIR1", lan)
        self.assertIn("ACPAIR2", lan)
        self.assertNotIn("DeviceRecoveryActivity", activity)
        self.assertFalse((root / "DeviceRecoveryActivity.java").exists())
        integration = MAIN.parents[2] / "custom_components/avocardo_history"
        self.assertFalse((integration / "device_recovery.py").exists())

    def test_device_discovery_reads_only_configuration(self):
        root = MAIN / "java/uk/co/avocardo"
        discovery = (root / "DeviceDiscovery.java").read_text()
        activity = (root / "MainActivity.java").read_text()
        self.assertIn('FILTER="homeassistant/sensor/+/state/config"', discovery)
        self.assertIn("message.isRetained()", discovery)
        self.assertIn("client.subscribe(FILTER", discovery)
        self.assertNotIn(".publish(", discovery)
        self.assertIn("setHttpsHostnameVerificationEnabled(true)", discovery)
        self.assertIn("client.close()", discovery)
        self.assertIn("DeviceDirectory.merge(prefs,DeviceDirectory.encode(incoming))", activity)
        self.assertIn("adapter.setDropDownViewResource", activity)
        self.assertIn("Find registered devices", activity)

    def test_automatic_backup_excludes_app_storage(self):
        rules = ET.parse(MAIN / "res/xml/data_extraction_rules.xml").getroot()
        self.assertEqual([n.tag for n in rules], ["cloud-backup","device-transfer"])
        domains = {"root","file","database","sharedpref","external","device_root",
                   "device_file","device_database","device_sharedpref"}
        for transport in rules:
            self.assertEqual(len(transport),len(domains))
            self.assertEqual({n.get("domain") for n in transport},domains)
            self.assertTrue(all(n.tag=="exclude" and n.get("path")=="." for n in transport))
