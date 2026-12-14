package uk.co.avocardo;

import org.junit.Test;
import static org.junit.Assert.*;

public class GenericMediaPolicyTest {
    private static final String PLAYER = "org.example.player";

    @Test public void discoveryRequiresValidUnknownPackageAndMediaEvidence() {
        assertTrue(GenericMediaPolicy.discoverable(PLAYER,false,true,true,false,false));
        assertTrue(GenericMediaPolicy.discoverable(PLAYER,false,true,false,true,false));
        assertTrue(GenericMediaPolicy.discoverable(PLAYER,false,true,false,false,true));
        assertFalse(GenericMediaPolicy.discoverable(PLAYER,true,true,true,false,false));
        assertFalse(GenericMediaPolicy.discoverable(PLAYER,false,false,true,false,false));
        assertFalse(GenericMediaPolicy.discoverable(PLAYER,false,true,false,false,false));
        for(String invalid : new String[]{null,"","uk.co.avocardo","bad package","one","org..player","org/player","org.player\n"}) {
            assertFalse(GenericMediaPolicy.discoverable(invalid,false,true,true,false,false));
            assertFalse(GenericMediaPolicy.monitorAllowed(invalid,true,true));
        }
    }

    @Test public void everyConsentCombinationFailsClosedUnlessAllRequiredFlagsAreSet() {
        for(int flags=0;flags<16;flags++) {
            boolean enabled=(flags&1)!=0, acknowledged=(flags&2)!=0;
            boolean history=(flags&4)!=0, historyAcknowledged=(flags&8)!=0;
            assertEquals((flags&3)==3,GenericMediaPolicy.monitorAllowed(PLAYER,enabled,acknowledged));
            assertEquals(flags==15,GenericMediaPolicy.historyAllowed(PLAYER,enabled,acknowledged,history,historyAcknowledged));
        }
        assertFalse(GenericMediaPolicy.historyAllowed(null,true,true,true,true));
    }
}
