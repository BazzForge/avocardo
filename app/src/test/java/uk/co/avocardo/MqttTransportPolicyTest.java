package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
public class MqttTransportPolicyTest {
 @Test public void discoveryIsBoundedForSameDestination(){
  assertTrue(MonitoringPolicy.discoveryDue(0,-1));
  assertFalse(MonitoringPolicy.discoveryDue(300000,0));
  assertFalse(MonitoringPolicy.discoveryDue(1799999,0));
  assertTrue(MonitoringPolicy.discoveryDue(1800000,0));
  assertTrue(MonitoringPolicy.discoveryDue(1,100));
 }
 @Test public void birthRequestsAreExactAndRateLimited(){
  byte[] online="online".getBytes(java.nio.charset.StandardCharsets.UTF_8);
  assertTrue(MonitoringPolicy.haBirth("homeassistant/status",online,false));
  assertFalse(MonitoringPolicy.haBirth("homeassistant/status",online,true));
  assertFalse(MonitoringPolicy.haBirth("other/status",online,false));
  assertFalse(MonitoringPolicy.haBirth("homeassistant/status",new byte[0],false));
  assertFalse(MonitoringPolicy.discoveryBirthDue(false,30000,0));
  assertFalse(MonitoringPolicy.discoveryBirthDue(true,29999,0));
  assertTrue(MonitoringPolicy.discoveryBirthDue(true,30000,0));
  assertTrue(MonitoringPolicy.discoveryBirthDue(true,0,-1));
 }
 @Test public void failureCategoriesExcludeMessages(){
  org.eclipse.paho.client.mqttv3.MqttException error=new org.eclipse.paho.client.mqttv3.MqttException(32109,new java.net.SocketException("private broker: secret"));
  String category=MqttBridge.safeFailure(error);
  assertTrue(category.contains("32109"));
  assertTrue(category.contains("SocketException"));
  assertFalse(category.contains("private"));
  assertFalse(category.contains("secret"));
 }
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
