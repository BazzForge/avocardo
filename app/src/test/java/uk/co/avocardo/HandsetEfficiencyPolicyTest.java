package uk.co.avocardo;

import org.junit.Test;
import static org.junit.Assert.*;

public class HandsetEfficiencyPolicyTest {
    @Test public void eligibilityRequiresAllSignalsAndNoHistoryOrReader(){
        assertTrue(HandsetCapturePolicy.eligible(true,true,true,false,false));
        assertFalse(HandsetCapturePolicy.eligible(false,true,true,false,false));
        assertFalse(HandsetCapturePolicy.eligible(true,false,true,false,false));
        assertFalse(HandsetCapturePolicy.eligible(true,true,false,false,false));
        assertFalse(HandsetCapturePolicy.eligible(true,true,true,true,false));
        assertFalse(HandsetCapturePolicy.eligible(true,true,true,false,true));
    }
    @Test public void idleAndPausedAreBoundedAndFailClosed(){
        assertEquals(15000,HandsetCapturePolicy.delay(10000,true,true,0,0,"idle",false));
        assertEquals(10000,HandsetCapturePolicy.delay(10000,true,true,1,0,"idle",false));
        assertEquals(10000,HandsetCapturePolicy.delay(10000,true,false,0,0,"idle",false));
        assertEquals(10000,HandsetCapturePolicy.delay(10000,false,true,0,0,"idle",false));
        assertEquals(6000,HandsetCapturePolicy.delay(3000,true,true,1,1,"paused",true));
        assertEquals(3000,HandsetCapturePolicy.delay(3000,true,true,1,1,"paused",false));
        assertEquals(3000,HandsetCapturePolicy.delay(3000,true,true,1,1,"playing",true));
        assertEquals(3000,HandsetCapturePolicy.delay(3000,true,true,1,1,"buffering",true));
        assertEquals(3000,HandsetCapturePolicy.delay(3000,true,true,2,1,"paused",true));
        assertTrue(HandsetCapturePolicy.IDLE_MS<MonitoringPolicy.CAPTURE_MAX_AGE_MS);
    }
    @Test public void onlyKnownHandsetMediaAndFreshInventory(){
        assertTrue(HandsetCapturePolicy.knownProvider("Spotify"));
        assertFalse(HandsetCapturePolicy.knownProvider("Plex"));
        assertFalse(HandsetCapturePolicy.knownProvider("TiviMate"));
        assertFalse(HandsetCapturePolicy.knownProvider("SmartTube"));
        assertFalse(HandsetCapturePolicy.knownProvider(null));
        assertTrue(HandsetCapturePolicy.reuse(true,true,false,1,5999));
        assertFalse(HandsetCapturePolicy.reuse(true,true,false,1,6000));
        assertFalse(HandsetCapturePolicy.reuse(true,true,false,1,-1));
        assertFalse(HandsetCapturePolicy.reuse(true,true,true,1,0));
        assertFalse(HandsetCapturePolicy.reuse(true,false,false,1,0));
        assertFalse(HandsetCapturePolicy.reuse(false,true,false,1,0));
        assertFalse(HandsetCapturePolicy.reuse(true,true,false,2,0));
    }
    @Test public void callbackPacingAndNetworkRecoveryRemainBounded(){
        assertEquals(3000,HandsetCapturePolicy.callbackDelay(100,100));
        assertEquals(2000,HandsetCapturePolicy.callbackDelay(1100,100));
        assertEquals(0,HandsetCapturePolicy.callbackDelay(3100,100));
        assertEquals(0,HandsetCapturePolicy.callbackDelay(100,-1));
        MqttStandbyRecovery recovery=new MqttStandbyRecovery();
        recovery.connected(0);assertTrue(recovery.lost(1000,true));
        assertTrue(recovery.defer(1001,true));assertFalse(recovery.defer(1002,false));
        assertEquals(0,recovery.remaining(1002));
        assertTrue(MonitoringPolicy.freshCapture(true,0,15000));
        assertFalse(MonitoringPolicy.freshCapture(true,0,45001));
        java.util.concurrent.atomic.AtomicBoolean route=new java.util.concurrent.atomic.AtomicBoolean(true);
        assertFalse(MonitoringPolicy.consumeRouteRecovery(route,1000,0));assertTrue(route.get());
        assertTrue(MonitoringPolicy.consumeRouteRecovery(route,5000,0));assertFalse(route.get());
    }
    @Test public void ackOnlyModeRequiresNewAckAndRespectsCooldown(){
        assertFalse(HistorySnapshotPolicy.ackDownloadDue(0,-1,0,-1));
        assertFalse(HistorySnapshotPolicy.ackDownloadDue(300000,0,1,1));
        assertTrue(HistorySnapshotPolicy.ackDownloadDue(0,-1,1,-1));
        assertFalse(HistorySnapshotPolicy.ackDownloadDue(59999,0,2,1));
        assertTrue(HistorySnapshotPolicy.ackDownloadDue(60000,0,2,1));
        assertTrue(HistorySnapshotPolicy.downloadDue(false,300000,0,1,1));
        assertTrue(MqttStandbyRecovery.historyAllowed(true,60000,0,2,1));
    }
}
