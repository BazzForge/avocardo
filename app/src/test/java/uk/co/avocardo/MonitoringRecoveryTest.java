package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
public class MonitoringRecoveryTest {
 @Test public void recoveryRequiresPermissionMonitoringAndSecureSettings(){
  assertTrue(MonitoringPolicy.recoveryAllowed(true,true,true));
  assertFalse(MonitoringPolicy.recoveryAllowed(false,true,true));
  assertFalse(MonitoringPolicy.recoveryAllowed(true,false,true));
  assertFalse(MonitoringPolicy.recoveryAllowed(true,true,false));
 }
 @Test public void oldListenerCannotOwnNewCapture(){
  Object old=new Object(),current=new Object();
  assertFalse(MonitoringPolicy.ownsCapture(current,old));
  assertTrue(MonitoringPolicy.ownsCapture(current,current));
  assertFalse(MonitoringPolicy.ownsCapture(null,null));
 }
 @Test public void unboundReaderDoesNotForceFastCapture(){
  assertFalse(MonitoringPolicy.readerActive(false,true,true,true));
  assertFalse(MonitoringPolicy.readerActive(true,false,true,true));
  assertFalse(MonitoringPolicy.readerActive(true,true,false,true));
  assertFalse(MonitoringPolicy.readerActive(true,true,true,false));
  assertTrue(MonitoringPolicy.readerActive(true,true,true,true));
  assertEquals(MonitoringPolicy.EMPTY_CAPTURE_MS,MonitoringPolicy.captureDelay(true,true,0,false,true));
  assertEquals(MonitoringPolicy.ACTIVE_CAPTURE_MS,MonitoringPolicy.captureDelay(true,true,0,true,true));
  assertEquals(MonitoringPolicy.ACTIVE_CAPTURE_MS,MonitoringPolicy.captureDelay(false,true,0,false,true));
  assertEquals(MonitoringPolicy.ACTIVE_CAPTURE_MS,MonitoringPolicy.captureDelay(true,true,0,false,false));
  assertEquals(MonitoringPolicy.ACTIVE_CAPTURE_MS,MonitoringPolicy.captureDelay(true,true,1,false,true));
 }
 @Test public void idlePlexFallbackAndCoalescedWake(){
  assertEquals(10000L,MonitoringPolicy.plexPollDelay(false));
  assertEquals(2000L,MonitoringPolicy.plexPollDelay(true));
  assertTrue(MonitoringPolicy.expediteReader(true,true,false));
  assertFalse(MonitoringPolicy.expediteReader(false,true,false));
  assertFalse(MonitoringPolicy.expediteReader(true,false,false));
  assertFalse(MonitoringPolicy.expediteReader(true,true,true));
 }
 @Test public void staleListenerGetsAwakeRecoveryGrace(){
  assertFalse(MonitoringPolicy.captureRecoveryGracePassed(1000,-1));
  assertFalse(MonitoringPolicy.captureRecoveryGracePassed(1000,2000));
  assertFalse(MonitoringPolicy.captureRecoveryGracePassed(15999,1000));
  assertTrue(MonitoringPolicy.captureRecoveryGracePassed(16000,1000));
  assertFalse(MonitoringPolicy.watchdogRebind(true,true,false,180000,-1));
  assertTrue(MonitoringPolicy.watchdogRebind(true,true,true,180000,-1));
  assertTrue(MonitoringPolicy.watchdogRebind(false,true,false,180000,-1));
 }
 @Test public void keepaliveDoesNotExtendMediaFreshness(){
  assertEquals(120,MonitoringPolicy.MQTT_KEEPALIVE_SECONDS);
  assertEquals(60000L,MonitoringPolicy.IDLE_HEARTBEAT_MS);
  assertEquals(45000L,MonitoringPolicy.CAPTURE_MAX_AGE_MS);
  assertFalse(MonitoringPolicy.freshCapture(true,0,45001));
 }
 @Test public void blankIdleHeartbeatNeverDelaysTransitionsRecoveryOrActiveProgress(){
  assertFalse(MonitoringPolicy.publishState(false,true,false,false,89999,0,true));
  assertTrue(MonitoringPolicy.publishState(false,true,false,false,90000,0,true));
  assertTrue(MonitoringPolicy.publishState(false,true,false,false,60000,0,false));
  assertTrue(MonitoringPolicy.publishState(true,true,false,false,1,0,true));
  assertTrue(MonitoringPolicy.publishState(false,false,false,false,1,0,true));
  assertTrue(MonitoringPolicy.publishState(false,true,true,false,1,0,true));
  assertTrue(MonitoringPolicy.publishState(false,true,false,true,10000,0,false));
  assertEquals(45000L,MonitoringPolicy.CAPTURE_MAX_AGE_MS);
 }
 @Test public void staleDiagnosticsDistinguishSuspendedTimeFromAwakeDelay(){
  assertTrue(MonitoringPolicy.staleAfterSuspend(true,1000,500,61000,1500));
  assertFalse(MonitoringPolicy.staleAfterSuspend(true,1000,500,61000,60500));
  assertFalse(MonitoringPolicy.staleAfterSuspend(true,1000,500,46000,1500));
  assertFalse(MonitoringPolicy.staleAfterSuspend(false,1000,500,61000,1500));
  assertFalse(MonitoringPolicy.staleAfterSuspend(true,1000,500,61000,499));
 }
 @Test public void idleResumeGraceRestrictsEveryPreconditionAndDeadline(){
  assertTrue(MonitoringPolicy.idleResumeEligible(true,true,true,true,true));
  assertFalse(MonitoringPolicy.idleResumeEligible(false,true,true,true,true));
  assertFalse(MonitoringPolicy.idleResumeEligible(true,false,true,true,true));
  assertFalse(MonitoringPolicy.idleResumeEligible(true,true,false,true,true));
  assertFalse(MonitoringPolicy.idleResumeEligible(true,true,true,false,true));
  assertFalse(MonitoringPolicy.idleResumeEligible(true,true,true,true,false));
  assertEquals(2000L,MonitoringPolicy.IDLE_RESUME_GRACE_MS);
  assertTrue(MonitoringPolicy.idleResumePending(2999,3000));
  assertFalse(MonitoringPolicy.idleResumePending(3000,3000));
  assertFalse(MonitoringPolicy.idleResumePending(0,-1));
 }
 @Test public void onlyConfirmedBlankRetainedArtworkCanSkipClear(){
  assertFalse(MonitoringPolicy.needsPlaceholder(true,null));
  assertTrue(MonitoringPolicy.needsPlaceholder(false,null));
  assertTrue(MonitoringPolicy.needsPlaceholder(true,new byte[]{1}));
  assertTrue(MonitoringPolicy.needsPlaceholder(false,new byte[]{1}));
 }
 @Test public void retiredClientRetryBackoffIsBounded(){
  long[] expected={3000,6000,12000,24000,30000,30000};
  for(int i=0;i<expected.length;i++)assertEquals(expected[i],MonitoringPolicy.retiredClientRetryDelay(i+1));
  assertEquals(30000L,MonitoringPolicy.retiredClientRetryDelay(100));
 }
 @Test public void retryHasCooldown(){
  assertTrue(MonitoringPolicy.due(100,-1,MonitoringPolicy.REBIND_MIN_MS));
  assertFalse(MonitoringPolicy.due(59999,0,MonitoringPolicy.REBIND_MIN_MS));
  assertTrue(MonitoringPolicy.due(60000,0,MonitoringPolicy.REBIND_MIN_MS));
 }
}
