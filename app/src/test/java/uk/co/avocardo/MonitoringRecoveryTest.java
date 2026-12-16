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
 @Test public void retryHasCooldown(){
  assertTrue(MonitoringPolicy.due(100,-1,MonitoringPolicy.REBIND_MIN_MS));
  assertFalse(MonitoringPolicy.due(59999,0,MonitoringPolicy.REBIND_MIN_MS));
  assertTrue(MonitoringPolicy.due(60000,0,MonitoringPolicy.REBIND_MIN_MS));
 }
}
