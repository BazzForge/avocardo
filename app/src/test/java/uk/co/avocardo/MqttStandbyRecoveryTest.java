package uk.co.avocardo;

import org.junit.Test;
import static org.junit.Assert.*;

public class MqttStandbyRecoveryTest {
    @Test public void explicitEmptyIdleOnly(){
        assertTrue(MqttStandbyRecovery.emptyIdle("idle",0));
        for(String state:new String[]{"playing","paused","buffering","stopped","",null})
            assertFalse(MqttStandbyRecovery.emptyIdle(state,0));
        assertFalse(MqttStandbyRecovery.emptyIdle("idle",1));
        assertFalse(MqttStandbyRecovery.emptyIdle("idle",-1));
    }
    @Test public void oneLossPerConnectedSocketWithBoundedStandbyHold(){
        MqttStandbyRecovery p=new MqttStandbyRecovery();
        assertFalse(p.lost(0,true));
        long elapsed=1000000,awake=1000;
        for(long hold:new long[]{30000,60000,120000,120000}){
            p.connected(awake);
            assertTrue(p.lost(elapsed,true));
            assertFalse(p.lost(elapsed+1,true));
            p.disconnected();
            assertEquals(hold,p.remaining(elapsed));
            assertTrue(p.defer(elapsed+hold-1,true));
            assertTrue(p.firstDeferral());
            assertFalse(p.firstDeferral());
            assertFalse(p.defer(elapsed+hold,true));
            elapsed+=hold+180000;awake+=1000;
        }
    }
    @Test public void suspendedWallTimeDoesNotClearStandbyLossStreak(){
        MqttStandbyRecovery p=new MqttStandbyRecovery();
        p.connected(1000);p.lost(1000000,true);
        p.connected(2000);
        p.healthy(2500);
        p.lost(2000000,true);
        assertEquals(60000,p.remaining(2000000));
        p.connected(3000);p.healthy(123000);
        p.lost(3000000,true);
        assertEquals(30000,p.remaining(3000000));
    }
    @Test public void wakePlaybackAndRouteRecoveryNeverWaitForStandbyHold(){
        MqttStandbyRecovery p=new MqttStandbyRecovery();
        p.connected(0);p.lost(100,true);
        assertTrue(p.defer(101,true));
        assertFalse(p.defer(102,false));
        assertFalse(p.defer(103,true));
        p.connected(10);p.lost(200,true);
        p.releaseHold();assertFalse(p.defer(201,true));
        p.connected(20);assertFalse(p.lost(300,false));
        assertFalse(p.defer(301,true));
    }
    @Test public void configurationResetClearsHoldAndStreak(){
        MqttStandbyRecovery p=new MqttStandbyRecovery();
        p.connected(0);p.lost(100,true);
        p.connected(1);p.lost(200,true);
        p.reset();assertEquals(0L,p.remaining(201));
        p.connected(2);p.lost(300,true);
        assertEquals(30000,p.remaining(300));
    }
    @Test public void standbyHistoryPreservesFirstAckFiveMinuteAndForegroundRefresh(){
        assertTrue(MqttStandbyRecovery.historyAllowed(true,100,-1,-1,-1));
        assertFalse(MqttStandbyRecovery.historyAllowed(true,60000,0,0,0));
        assertFalse(MqttStandbyRecovery.historyAllowed(true,299999,0,0,0));
        assertTrue(MqttStandbyRecovery.historyAllowed(true,300000,0,0,0));
        assertTrue(MqttStandbyRecovery.historyAllowed(true,60000,0,10,9));
        assertTrue(MqttStandbyRecovery.historyAllowed(false,60000,0,0,0));
        assertTrue(MqttStandbyRecovery.historyAllowed(true,1,100,0,0));
    }
    @Test public void onlySafeIdleUsesSlowerFallback(){
        assertEquals(3000L,MqttStandbyRecovery.fallbackDelay(false,false,0,true,0,0,0));
        assertEquals(3000L,MqttStandbyRecovery.fallbackDelay(true,true,0,true,0,0,0));
        assertEquals(3000L,MqttStandbyRecovery.fallbackDelay(true,false,-1,true,0,0,0));
        assertEquals(3000L,MqttStandbyRecovery.fallbackDelay(true,false,45000,true,0,0,0));
        assertEquals(10000L,MqttStandbyRecovery.fallbackDelay(true,false,0,true,0,0,0));
    }
    @Test public void fallbackRespectsFreshnessHeartbeatAndRetryDeadlines(){
        assertEquals(2000L,MqttStandbyRecovery.fallbackDelay(true,false,43000,true,0,0,0));
        assertEquals(3000L,MqttStandbyRecovery.fallbackDelay(true,false,0,true,57000,0,0));
        assertEquals(1000L,MqttStandbyRecovery.fallbackDelay(true,false,0,true,60000,0,0));
        assertEquals(4000L,MqttStandbyRecovery.fallbackDelay(true,false,0,false,0,4000,0));
        assertEquals(5000L,MqttStandbyRecovery.fallbackDelay(true,false,0,false,0,0,5000));
        // Bounded even near an already due deadline.
        assertEquals(1000L,MqttStandbyRecovery.fallbackDelay(true,false,44999,true,59999,1,1));
    }
    @Test public void healthyInteractiveIdlePacingPreservesSafetyBoundaries(){
        assertEquals(10000L,MqttStandbyRecovery.fallbackDelay(false,true,false,0,true,0,0,0));
        assertEquals(3000L,MqttStandbyRecovery.fallbackDelay(false,false,false,0,true,0,0,0));
        assertEquals(3000L,MqttStandbyRecovery.fallbackDelay(false,true,false,0,false,0,0,0));
        assertEquals(3000L,MqttStandbyRecovery.fallbackDelay(false,true,true,0,true,0,0,0));
        assertEquals(3000L,MqttStandbyRecovery.fallbackDelay(false,true,false,45000,true,0,0,0));
        assertEquals(2000L,MqttStandbyRecovery.fallbackDelay(false,true,false,43000,true,0,0,0));
        assertEquals(7000L,MqttStandbyRecovery.fallbackDelay(false,true,false,0,true,53000,0,0));
        assertEquals(8000L,MqttStandbyRecovery.fallbackDelay(false,true,false,37000,true,0,0,0));
        assertEquals(1000L,MqttStandbyRecovery.fallbackDelay(false,true,false,0,true,60000,0,0));
        assertEquals(2000L,MqttStandbyRecovery.fallbackDelay(false,true,false,0,true,0,2000,0));
        assertEquals(10000L,MqttStandbyRecovery.fallbackDelay(true,false,false,0,true,0,0,0));
    }
    @Test public void blankIdlePacingUsesNewHeartbeatButKeepsFreshnessAndRetry(){
        assertEquals(10000L,MqttStandbyRecovery.fallbackDelay(false,true,false,0,true,60000,0,0,true));
        assertEquals(2000L,MqttStandbyRecovery.fallbackDelay(false,true,false,0,true,88000,0,0,true));
        assertEquals(2000L,MqttStandbyRecovery.fallbackDelay(false,true,false,43000,true,60000,0,0,true));
        assertEquals(1000L,MqttStandbyRecovery.fallbackDelay(false,true,false,0,true,60000,0,0,false));
    }
    @Test public void keepaliveAndPlaybackFreshnessUnchanged(){
        assertEquals(120,MonitoringPolicy.MQTT_KEEPALIVE_SECONDS);
        assertEquals(45000L,MonitoringPolicy.CAPTURE_MAX_AGE_MS);
        assertEquals(60000L,MonitoringPolicy.IDLE_HEARTBEAT_MS);
        assertTrue(MonitoringPolicy.freshCapture(true,0,45000));
        assertFalse(MonitoringPolicy.freshCapture(true,0,45001));
    }
}
