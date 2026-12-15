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
 @Test public void retryHasCooldown(){
  assertTrue(MonitoringPolicy.due(100,-1,MonitoringPolicy.REBIND_MIN_MS));
  assertFalse(MonitoringPolicy.due(59999,0,MonitoringPolicy.REBIND_MIN_MS));
  assertTrue(MonitoringPolicy.due(60000,0,MonitoringPolicy.REBIND_MIN_MS));
 }
}
