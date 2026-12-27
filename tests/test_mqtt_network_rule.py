"""Regression guards: network gating must not bypass local recording or normal consent."""
from pathlib import Path
import unittest
JAVA=Path(__file__).resolve().parents[1]/"app/src/main/java/uk/co/avocardo"

class MqttNetworkRuleWiring(unittest.TestCase):
    def setUp(self):
        self.bridge=(JAVA/"MqttBridge.java").read_text()
        self.access=(JAVA/"MqttNetworkAccess.java").read_text()
        self.ui=(JAVA/"MainActivity.java").read_text()
    def test_local_recording_before_gate_and_credentials_after_gate(self):
        cycle=self.bridge.split("private void cycle()",1)[1]
        self.assertLess(cycle.index("journal.observe("),cycle.index("if(pauseForNetwork())return;"))
        self.assertLess(cycle.index("if(pauseForNetwork())return;"),cycle.index("List<String> config=connectionSettings"))
        self.assertIn("journal.sync(client,uri,user);autoHistory(fresh,now,standbyIdle(s))",cycle)
    def test_route_rechecked_for_new_connections_and_publications(self):
        self.assertIn("if(!routeAllowed())throw new java.io.IOException",self.bridge)
        self.assertIn("&&routeAllowed()&&expected!=null",self.bridge)
        self.assertIn("disconnect(false);if(retiringClient!=null||pauseForNetwork())return;connect(uri,user,pass)",self.bridge)
        self.assertIn("retiring.disconnectForcibly(0,1000,false)",self.bridge)
    def test_recovery_does_not_recreate_identity_or_clear_history(self):
        self.assertIn("networkRulePaused=false;networkRuleResumes.incrementAndGet()",self.bridge)
        self.assertIn("nextRetry=0;failures=0;standbyRecovery.releaseHold()",self.bridge)
        pause=self.bridge.split("private boolean pauseForNetwork()",1)[1].split("static JSONObject performanceCounters",1)[0]
        self.assertNotIn("clearMqttCredentials",pause)
        self.assertNotIn("configuration=null",pause)
    def test_opt_in_location_observation_and_no_new_polling(self):
        self.assertIn("needed&&backgroundPermission(context)",self.access)
        self.assertIn("FLAG_INCLUDE_LOCATION_INFO",self.access)
        self.assertIn("unregisterNetworkCallback(old)",self.access)
        self.assertIn("if(!prefs.getBoolean(MqttNetworkPolicy.RESTRICT,false))return",self.access)
        for prohibited in ("startScan(", "requestLocationUpdates(", "getLastKnownLocation(", "new Thread(", "scheduleAtFixedRate(", "WakeLock"):
            self.assertNotIn(prohibited,self.access)
        self.assertEqual(self.bridge.count("worker.schedule(this::scheduledCycle"),1)
    def test_location_requested_only_by_explicit_actions(self):
        self.assertIn('button(restriction,"Use current Wi-Fi",this::chooseCurrentHomeWifi)',self.ui)
        self.assertIn('button(restriction,"Allow background Wi-Fi recognition",this::allowBackgroundWifiRecognition)',self.ui)
        self.assertIn("android.Manifest.permission.ACCESS_COARSE_LOCATION,android.Manifest.permission.ACCESS_FINE_LOCATION",self.ui)
        self.assertIn("if(Build.VERSION.SDK_INT==29)requestPermissions",self.ui)
    def test_same_rule_for_manual_broker_actions(self):
        for f in ("ConnectionChecks.java","DeviceDiscovery.java"):
            self.assertIn("MqttNetworkAccess.manual(context,SecureSettings.open(context))",(JAVA/f).read_text())
    def test_no_ssid_in_reports_or_backup(self):
        for f in ("PerformanceSnapshot.java","SafeDiagnostics.java","SettingsBackup.java"):
            s=(JAVA/f).read_text()
            self.assertNotIn("MqttNetworkPolicy.HOME",s)
            self.assertNotIn("mqtt_home_wifi",s)
        for key in ("network_rule_pauses","network_rule_resumes","network_rule_status"):
            self.assertIn(key,(JAVA/"PerformanceSnapshot.java").read_text())
            self.assertIn(key,self.bridge)

if __name__=="__main__": unittest.main()
