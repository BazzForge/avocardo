package uk.co.avocardo;

import org.junit.Test;
import static org.junit.Assert.*;
import java.net.URL;
import java.util.concurrent.atomic.AtomicBoolean;

/** Regression checks for the public distribution profile. */
public class PublicReleasePolicyTest {
    @Test public void publicProfileRejectsCleartextEvenWithOptIn() throws Exception {
        assertFalse(EpgPolicy.privateHttpAvailable());
        assertFalse(EpgPolicy.permits(new URL("http://example.org/epg.xml"), true));
        assertFalse(EpgPolicy.permits(new URL("http://example.org/epg.xml"), false));
    }
    @Test public void httpsStandardPortsAccepted() throws Exception {
        assertTrue(EpgPolicy.permits(new URL("https://example.org/epg.xml"), false));
        assertTrue(EpgPolicy.permits(new URL("https://example.org:443/epg.xml"), false));
    }
    @Test public void malformedOrUnsafeEndpointsRejected() throws Exception {
        assertFalse(EpgPolicy.permits(null, false));
        assertFalse(EpgPolicy.permits(new URL("https://example.org:8443/epg.xml"), false));
        assertFalse(EpgPolicy.permits(new URL("https://example.org/epg.xml#fragment"), false));
        assertFalse(EpgPolicy.permits(new URL("https://example.org/"), false));
    }
    @Test public void serviceRequiresEveryPermissionGate() {
        for(int i=0;i<8;i++) {
            assertEquals(i==7, MonitoringPolicy.serviceAllowed((i&1)!=0,(i&2)!=0,(i&4)!=0));
        }
    }
    @Test public void staleAndFutureCapturesRejected() {
        assertTrue(MonitoringPolicy.freshCapture(true,1000,46000));
        assertFalse(MonitoringPolicy.freshCapture(true,1000,46001));
        assertFalse(MonitoringPolicy.freshCapture(true,1000,999));
        assertFalse(MonitoringPolicy.freshCapture(false,1000,1000));
    }
    @Test public void localNetworkWithoutInternetRemainsUsable() {
        assertTrue(MonitoringPolicy.definitelyOffline(false,0));
        assertFalse(MonitoringPolicy.definitelyOffline(false,1));
        assertFalse(MonitoringPolicy.definitelyOffline(false,-1));
        assertFalse(MonitoringPolicy.definitelyOffline(true,0));
    }
    @Test public void routeRecoveryRetainsPendingSignalDuringCooldown() {
        AtomicBoolean pending=new AtomicBoolean(true);
        assertFalse(MonitoringPolicy.consumeRouteRecovery(pending,4999,0));
        assertTrue(pending.get());
        assertTrue(MonitoringPolicy.consumeRouteRecovery(pending,5000,0));
        assertFalse(pending.get());
    }
    @Test public void portableEpgDoesNotGrantHttpPermission() throws Exception {
        URL saved=TivimateRefresh.validatePortable("http://example.org/xmltv.php?username=example&password=example");
        assertEquals("http",saved.getProtocol());
        assertFalse(EpgPolicy.permits(saved,false));
        assertFalse(EpgPolicy.permits(saved,true));
        assertTrue((SettingsBackup.DEFAULT_SELECTION&SettingsBackup.EPG)!=0);
    }
}
