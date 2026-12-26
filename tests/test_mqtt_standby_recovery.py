"""Integration guards for the worker-confined standby policy; actual policy is JVM-tested."""
from pathlib import Path
import unittest

JAVA=Path(__file__).resolve().parents[1]/"app/src/main/java/uk/co/avocardo"

class StandbyMqttWiring(unittest.TestCase):
    def setUp(self):
        self.bridge=(JAVA/"MqttBridge.java").read_text()
        self.policy=(JAVA/"MqttStandbyRecovery.java").read_text()
        self.snapshot=(JAVA/"PerformanceSnapshot.java").read_text()

    def test_standby_restricted_to_empty_idle_noninteractive_touch_devices(self):
        self.assertIn("FEATURE_TOUCHSCREEN",self.bridge)
        self.assertIn("!pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)",self.bridge)
        self.assertIn("!pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TELEVISION)",self.bridge)
        self.assertIn("!power.isInteractive()&&emptyIdle(value)",self.bridge)
        cycle=self.bridge.split("private void cycle()",1)[1]
        self.assertLess(cycle.index("MonitoringPolicy.freshCapture"),cycle.index("standbyRecovery.defer(now,standbyIdle(s))"))
        self.assertLess(cycle.index("if(now<nextRetry)return;"),cycle.index("standbyRecovery.defer("))

    def test_real_network_change_or_config_change_retains_recovery(self):
        self.assertIn("nextRetry=0;standbyRecovery.releaseHold()",self.bridge)
        self.assertIn("configuration=config;discoveryRecovery.reset();standbyRecovery.reset()",self.bridge)
        self.assertIn("configuration=null;discoveryRecovery.reset();standbyRecovery.reset()",self.bridge)

    def test_dead_socket_retired_before_waiting_for_capture(self):
        cycle=self.bridge.split("private void cycle()",1)[1]
        self.assertLess(cycle.index("if(client!=null&&!client.isConnected()){noteTransportLoss();disconnect(false);}"),cycle.index("awaitFreshCapture(now,s)"))
        self.assertIn("client==source&&retiringClient!=source&&!closed.get()",self.bridge)
        self.assertIn("retiring.close(true);forcedClientCloses.incrementAndGet()",self.bridge)
        self.assertIn("clientCleanupFailures.incrementAndGet()",self.bridge)

    def test_failed_retirement_is_retried_without_new_socket_or_packet(self):
        retire=self.bridge.split('private void retryRetiring(boolean immediately)',1)[1]
        self.assertIn('if(!immediately&&now<retiredCleanupDue)return;',retire)
        self.assertIn('retiring.disconnectForcibly(0,1000,false)',retire)
        self.assertIn('MonitoringPolicy.retiredClientRetryDelay(retiredCleanupFailures)',retire)
        self.assertLess(retire.index('retiring.close(true)'),retire.index('retiringClient=null'))
        self.assertNotIn('retiringClient=null',retire.split('}catch(Exception failure){',1)[1])
        cycle=self.bridge.split('private void cycle()',1)[1]
        self.assertLess(cycle.index('retryRetiring(false)'),cycle.index('journal.observe('))
        self.assertLess(cycle.index('journal.observe('),cycle.index('if(retiringClient!=null){MediaListener.mqttStatus='))
        self.assertLess(cycle.index('if(retiringClient!=null||pauseForNetwork())return;'),cycle.index('connect(uri,user,pass)'))

    def test_single_fallback_chain_and_existing_immediate_events(self):
        self.assertEqual(self.bridge.count("worker.schedule(this::scheduledCycle"),1)
        self.assertEqual(self.bridge.count("worker.execute(this::scheduledCycle"),1)
        self.assertNotIn("scheduleWithFixedDelay",self.bridge)
        self.assertIn("wasEnabled!=on||emptyIdle(previous)!=emptyIdle(value)",self.bridge)
        self.assertIn("discoveryRecovery.signalBirth();kick()",self.bridge)
        self.assertIn("new OfflineSync(context,prefs,id,this::kick)",self.bridge)
        self.assertIn('prefs.getBoolean("offline_journal_enabled",false)',self.bridge)

    def test_history_sync_and_manual_requests_remain_independent(self):
        self.assertIn("journal.sync(client,uri,user);autoHistory(fresh,now,standbyIdle(s))",self.bridge)
        auto=self.bridge.split("private void autoHistory",1)[1].split("private byte[] historyArtSource",1)[0]
        self.assertIn("HistorySnapshotPolicy.downloadDue",auto)
        self.assertIn("MqttStandbyRecovery.historyAllowed",auto)
        self.assertIn("HistoryCache.syncAll(appContext,true)",auto)
        query=self.bridge.split("private JSONObject requestHistory",1)[1].split("private void autoHistory",1)[0]
        self.assertNotIn("standby",query)
        self.assertIn("publishingAllowed(configuration)",query)

    def test_idle_resume_and_placeholder_clear_are_bounded(self):
        stale=self.bridge.split('private void awaitFreshCapture',1)[1].split('void close()',1)[0]
        self.assertLess(stale.index('MediaListener.refreshCapture()'),stale.index('idleResumeEligible'))
        self.assertIn('if(first&&eligible)',stale)
        self.assertIn('if(eligible&&MonitoringPolicy.idleResumePending(now,idleResumeDeadline))',stale)
        self.assertIn('cancelIdleResume();',stale)
        self.assertIn('artworkSent=true;lastArtwork=null;lastPlexShow=null;lastPlexSeason=null;',stale)
        for slot in ('/artwork','/plex_show_artwork','/plex_season_artwork'):
            self.assertIn('clearStaleArtwork("'+slot+'",',stale)
        self.assertIn('cancelIdleResume();',self.bridge.split('private void disconnect(boolean clear)',1)[1])
        self.assertIn('idleResumeRecovered.incrementAndGet()',self.bridge)

    def test_stale_state_and_tls_not_weakened(self):
        self.assertIn('send(base+"/availability","offline",true)',self.bridge)
        self.assertIn('send(base+"/state","{}",true)',self.bridge)
        self.assertIn("options.setKeepAliveInterval(MonitoringPolicy.MQTT_KEEPALIVE_SECONDS)",self.bridge)
        self.assertIn("options.setHttpsHostnameVerificationEnabled(true)",self.bridge)
        self.assertIn('options.setWill(base+"/availability","offline"',self.bridge)
        for key in ("worker_cycles","standby_loss_holds","standby_deferred_reconnects","standby_history_deferrals","forced_client_closes","client_cleanup_failures"):
            self.assertIn('"'+key+'"',self.bridge)
            self.assertIn('"'+key+'"',self.snapshot)

if __name__=="__main__":
    unittest.main()
