package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
import static uk.co.avocardo.MqttNetworkPolicy.Decision.*;

public class MqttNetworkPolicyTest {
    private MqttNetworkPolicy.Decision decide(boolean restrict,boolean vpnAllowed,String home,boolean present,boolean known,boolean vpn,boolean wifi,boolean permitted,String seen){
        return MqttNetworkPolicy.decide(restrict,vpnAllowed,home,present,known,vpn,wifi,permitted,seen);
    }
    @Test public void defaultOffPreservesExistingBehaviour(){
        assertEquals(UNRESTRICTED,decide(false,false,null,false,false,false,false,false,null));
    }
    @Test public void homeRequiresExactCaseSensitiveName(){
        assertEquals(HOME_WIFI,decide(true,true,"Home",true,true,false,true,true,"Home"));
        assertEquals(OTHER_NETWORK,decide(true,true,"Home",true,true,false,true,true,"home"));
        assertEquals(OTHER_NETWORK,decide(true,true,"Home ",true,true,false,true,true,"Home"));
    }
    @Test public void differentWifiAndMobileDoNotConnect(){
        assertEquals(OTHER_NETWORK,decide(true,true,"Home",true,true,false,true,true,"Away"));
        assertEquals(OTHER_NETWORK,decide(true,true,"Home",true,true,false,false,true,"Home"));
    }
    @Test public void vpnWorksWithoutWifiOrLocationGrant(){
        assertEquals(VPN_ROUTE,decide(true,true,"",true,true,true,false,false,null));
        assertEquals(VPN_ROUTE,decide(true,true,"Home",true,true,true,true,false,null));
    }
    @Test public void vpnOffDoesNotTreatUnderlyingWifiAsDefault(){
        assertEquals(VPN_DISABLED,decide(true,false,"Home",true,true,true,true,true,"Home"));
    }
    @Test public void noDefaultAndUnknownFailClosed(){
        assertEquals(NO_DEFAULT,decide(true,true,"Home",false,true,true,true,true,"Home"));
        assertEquals(UNKNOWN,decide(true,true,"Home",true,false,true,true,true,"Home"));
    }
    @Test public void deniedOrRedactedIdentityNeverAllowsHome(){
        assertEquals(WIFI_PERMISSION,decide(true,true,"Home",true,true,false,true,false,"Home"));
        assertEquals(WIFI_UNKNOWN,decide(true,true,"Home",true,true,false,true,true,null));
        assertEquals(WIFI_UNKNOWN,decide(true,true,"Home",true,true,false,true,true,"<unknown ssid>"));
        assertEquals(NO_HOME,decide(true,true,"",true,true,false,true,true,"Home"));
    }
    @Test public void nameParsingPreservesWhitespaceAndRejectsOpaqueValues(){
        assertEquals(" My Wi-Fi ",MqttNetworkPolicy.observedName("\" My Wi-Fi \""));
        assertNull(MqttNetworkPolicy.observedName("<unknown ssid>"));
        assertNull(MqttNetworkPolicy.observedName("\"<unknown ssid>\""));
        assertNull(MqttNetworkPolicy.observedName("0x486f6d65"));
        assertTrue(MqttNetworkPolicy.validName("12345678901234567890123456789012"));
        assertFalse(MqttNetworkPolicy.validName("123456789012345678901234567890123"));
        assertFalse(MqttNetworkPolicy.validName("bad\nname"));
        assertFalse(MqttNetworkPolicy.validName("ééééééééééééééééé"));
    }
}
