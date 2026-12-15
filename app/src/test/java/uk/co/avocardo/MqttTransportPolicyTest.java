package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
public class MqttTransportPolicyTest {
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
