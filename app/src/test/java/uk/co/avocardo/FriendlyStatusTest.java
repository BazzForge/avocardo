package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;

public class FriendlyStatusTest {
 @Test public void retryIsReadableWithoutRawException(){
   String text=FriendlyStatus.connection(true,"Retrying · MqttException (32000) · backoff 24s",1000,68000);
   assertTrue(text.startsWith("Reconnecting"));
   assertTrue(text.contains("24 seconds"));
   assertTrue(text.contains("1 minute ago"));
   assertFalse(text.contains("MqttException"));
   assertFalse(text.contains("32000"));
 }
 @Test public void distinguishesConnectionFromDelivery(){
   assertTrue(FriendlyStatus.connection(true,"Connected · secret/topic",0,0).contains("Connected to MQTT"));
   assertFalse(FriendlyStatus.connection(true,"Connected · secret/topic",0,0).contains("secret/topic"));
   assertFalse(FriendlyStatus.connected(false,"Connected"));
   assertTrue(FriendlyStatus.connection(false,"Connected",0,0).startsWith("Connection switched off"));
 }
 @Test public void neverClaimsOfflineCopyExists(){
   assertFalse(FriendlyStatus.connection(true,"Offline · waiting for network",0,0).contains("history available"));
 }
}
