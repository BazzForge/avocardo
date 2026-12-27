"""Static integration guards. JVM tests exercise the cache policy itself."""
from pathlib import Path
import unittest

JAVA = Path(__file__).resolve().parents[1] / "app/src/main/java/uk/co/avocardo"


class MqttCredentialCacheWiring(unittest.TestCase):
    def test_only_background_reader_uses_cache_with_secure_store_ready(self):
        source = (JAVA / "SecureSettings.java").read_text()
        ordinary = source.split("String getString(String name,String fallback)", 1)[1].split(
            "static String readMqttString", 1)[0]
        self.assertNotIn("mqttCredentials.read", ordinary)
        background = source.split("private synchronized String mqttString", 1)[1].split(
            "@Override public synchronized boolean contains", 1)[0]
        self.assertLess(background.index("requireReady();"), background.index("mqttCredentials.read"))
        self.assertIn('!getBoolean("mqtt_enabled",false)||!getBoolean("monitor",true)', background)
        self.assertIn("mqttCredentials.clear();return getString(name,fallback)", background)
        self.assertIn("catch(Exception e){failRead(e);throw new Unavailable();}", background)

    def test_failure_reset_and_sensitive_commits_clear_cache(self):
        source = (JAVA / "SecureSettings.java").read_text()
        self.assertIn("private void fail(){mqttCredentials.clear();", source)
        reset = source.split("synchronized boolean resetCredentials()", 1)[1].split("void showRecovery", 1)[0]
        self.assertLess(reset.index("mqttCredentials.clear()"), reset.index("raw.edit()"))
        commit = source.split("public boolean commit(){", 1)[1].split("public void apply()", 1)[0]
        self.assertIn('sensitive||pending.containsKey("mqtt_enabled")||pending.containsKey("monitor")', commit)
        self.assertLess(commit.index("if(invalidate)mqttCredentials.clear()"), commit.index("raw.edit()"))
        self.assertIn("finally{if(invalidate)mqttCredentials.clear();", commit)

    def test_reconnect_requires_fresh_credentials_and_current_settings(self):
        source = (JAVA / "MqttBridge.java").read_text()
        settings = source.split("static List<String> connectionSettings", 1)[1].split(
            "private boolean publishingAllowed", 1)[0]
        for name in ("broker", "username", "password"):
            self.assertIn('SecureSettings.readMqttString(prefs,"'+name+'"', settings)
        self.assertIn('!prefs.getBoolean("mqtt_enabled",false)', settings)
        self.assertIn('!prefs.getBoolean("monitor",true)', settings)
        reconnect = source.split("boolean fresh=client==null||!client.isConnected();", 1)[1].split(
            "if(!publishingAllowed(config))", 1)[0]
        self.assertLess(reconnect.index("if(now<nextRetry)return;"), reconnect.index("clearMqttCredentials();"))
        self.assertLess(reconnect.index("clearMqttCredentials();"), reconnect.index("config.equals(connectionSettings(prefs,enabled))"))
        self.assertLess(reconnect.index("config.equals(connectionSettings(prefs,enabled))"), reconnect.index("connect(uri,user,pass)"))

    def test_offline_history_still_checks_destination(self):
        source = (JAVA / "OfflineSync.java").read_text()
        self.assertIn('!broker.equals(SecureSettings.readMqttString(prefs,"broker","").trim())', source)
        self.assertIn('!username.equals(SecureSettings.readMqttString(prefs,"username",""))', source)
        self.assertIn("store.readEnrollment(id,broker,username)", source)


if __name__ == "__main__":
    unittest.main()
