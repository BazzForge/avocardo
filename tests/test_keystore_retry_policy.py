"""Integration guard for the fail-closed recovery boundary."""
from pathlib import Path
import unittest

JAVA = Path(__file__).resolve().parents[1] / "app/src/main/java/uk/co/avocardo"


class KeystoreRecoveryWiring(unittest.TestCase):
    def test_mqtt_stops_before_history_and_connection_until_ready(self):
        bridge = (JAVA / "MqttBridge.java").read_text()
        cycle = bridge.split("private void cycle(){", 1)[1]
        gate = cycle.split("journal.observe(", 1)[0]
        self.assertIn("if(!((SecureSettings)prefs).ready())", gate)
        self.assertIn("disconnect(false);", gate)
        self.assertIn("return;", gate)

    def test_existing_service_consent_required_but_watchdog_stays_paused(self):
        service = (JAVA / "MonitoringService.java").read_text()
        allowed = service.split("private boolean allowed(){", 1)[1].split("private void check()", 1)[0]
        self.assertIn('MonitoringPolicy.serviceAllowed(authorized(this),p.getBoolean("monitor",true),p.readyOrRetrying())', allowed)
        start = service.split("static void start(Context c){", 1)[1].split("private static boolean revoke", 1)[0]
        self.assertIn('!((SecureSettings)p).ready()||!p.getBoolean("monitor",true)', start)
        check = service.split("private void check(){", 1)[1].split("private final Runnable checkListener", 1)[0]
        self.assertLess(check.index("if(!allowed()){stopSelf();return;}"), check.index("watchdogChecks++"))
        self.assertLess(check.index("if(!MediaListener.recoveryAllowed(this))return;"), check.index("watchdogChecks++"))

    def test_temporary_recovery_dialog_never_resets_or_revokes(self):
        settings = (JAVA / "SecureSettings.java").read_text()
        temporary = settings.split("if(mode==1){", 1)[1].split("MonitoringService.stop(a)", 1)[0]
        self.assertIn("Try again", temporary)
        self.assertIn("a.recreate()", temporary)
        self.assertNotIn("resetCredentials()", temporary)
        self.assertNotIn("keys.delete()", temporary)
        self.assertIn("return;", temporary)

    def test_only_explicit_read_failures_retry_and_key_loss_is_fail_closed(self):
        settings = (JAVA / "SecureSettings.java").read_text()
        ready = settings.split("synchronized boolean ready(){", 1)[1].split("private void requireReady()", 1)[0]
        self.assertIn("if(!recovery.mayAttempt(elapsed.getAsLong()))return false;", ready)
        self.assertIn("if(key==null){if(hasEncrypted())throw new Unavailable();key=keys.create();}", ready)
        self.assertIn("catch(Exception e){failRead(e);return false;}", ready)
        self.assertIn("recovery.succeeded()", ready)
        commit = settings.split("public boolean commit(){", 1)[1].split("public void apply()", 1)[0]
        self.assertNotIn("failRead(", commit)
        self.assertIn("if(sensitive)fail()", commit)
        self.assertIn("private void fail(){mqttCredentials.clear();", settings)


if __name__ == "__main__":
    unittest.main()
