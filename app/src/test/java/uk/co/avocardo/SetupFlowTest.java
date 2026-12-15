package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
public class SetupFlowTest {
 @Test public void standaloneSkipsBrokerAndBackReturnsToHistory(){
  assertEquals(SetupFlow.FINISH,SetupFlow.afterHistory(false));
  assertEquals(SetupFlow.HISTORY,SetupFlow.previous(SetupFlow.FINISH,false));
  assertEquals(5,SetupFlow.position(SetupFlow.FINISH,false));
 }
 @Test public void householdIncludesBroker(){
  assertEquals(SetupFlow.MQTT,SetupFlow.afterHistory(true));
  assertEquals(SetupFlow.MQTT,SetupFlow.previous(SetupFlow.FINISH,true));
  assertEquals(6,SetupFlow.position(SetupFlow.FINISH,true));
 }
 @Test public void historyDefaultFollowsConfiguredConnection(){
  assertFalse(SetupFlow.defaultHousehold(false));
  assertTrue(SetupFlow.defaultHousehold(true));
 }
}
