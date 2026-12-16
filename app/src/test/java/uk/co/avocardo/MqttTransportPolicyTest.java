package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
public class MqttTransportPolicyTest {
 @Test public void healthyTransportSurvivesRouteEvent(){
  assertFalse(MonitoringPolicy.retryForRoute(true));
  assertTrue(MonitoringPolicy.retryForRoute(false));
 }
 @Test public void retriesBackOffToFiveMinutes(){
  assertEquals(3000L,MonitoringPolicy.mqttRetryDelay(1));
  assertEquals(6000L,MonitoringPolicy.mqttRetryDelay(2));
  assertEquals(96000L,MonitoringPolicy.mqttRetryDelay(6));
  assertEquals(300000L,MonitoringPolicy.mqttRetryDelay(8));
  assertEquals(300000L,MonitoringPolicy.mqttRetryDelay(100));
 }
 @Test public void recoveredAvailabilityRequiresFreshStateEvenWithoutChange(){
  assertTrue(MonitoringPolicy.publishState(false,false,false,false,1000,999));
  assertTrue(MonitoringPolicy.publishState(true,true,false,false,1000,999));
  assertFalse(MonitoringPolicy.publishState(false,true,false,false,1000,999));
  assertTrue(MonitoringPolicy.publishState(false,true,true,false,1000,999));
  assertFalse(MonitoringPolicy.publishState(false,true,false,true,9999,0));
  assertTrue(MonitoringPolicy.publishState(false,true,false,true,10000,0));
  assertTrue(MonitoringPolicy.publishState(false,true,false,false,60000,0));
 }
 @Test public void tlsDoesNotRequirePlainConsent(){
  assertTrue(MqttTransportPolicy.mayTest("ssl://broker.example:8883",false));
  assertFalse(MqttTransportPolicy.isPlain("ssl://broker.example:8883"));
 }
 @Test public void plainRequiresExplicitConsent(){
  assertFalse(MqttTransportPolicy.mayTest("tcp://192.168.1.2:1883",false));
  assertFalse(MqttTransportPolicy.maySave("tcp://broker.example:1883",false));
  assertTrue(MqttTransportPolicy.mayTest("tcp://broker.example:1883",true));
 }
 @Test public void malformedNeverAllowed(){
  assertFalse(MqttTransportPolicy.mayTest("tcp://user:secret@broker.example:1883",true));
  assertFalse(MqttTransportPolicy.maySave("https://broker.example:443",true));
  assertTrue(MqttTransportPolicy.maySave("",false));
  assertFalse(MqttTransportPolicy.mayTest("",true));
 }
 @Test public void descriptionsNeverIncludeAddress(){
  assertFalse(MqttTransportPolicy.description("tcp://private.example:1883").contains("private.example"));
  assertFalse(MqttTransportPolicy.description("ssl://private.example:8883").contains("private.example"));
 }
}
