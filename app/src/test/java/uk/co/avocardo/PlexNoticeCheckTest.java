package uk.co.avocardo;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlexNoticeCheckTest {
    @Test public void distinguishesStartupNotificationFromRejectedSession() {
        PlexNoticeCheck check=new PlexNoticeCheck();
        assertEquals("no_plex_notice",check.result());
        check.noToken();
        assertEquals("no_session_token",check.result());
        check.wrongOwner();
        assertEquals("owner_mismatch",check.result());
        check.noState();
        assertEquals("no_playback_state",check.result());
        assertFalse(check.accept(false,true,10,1,100,0));
        assertEquals("no_title",check.result());
        assertFalse(check.accept(true,false,10,0,100,0));
        assertEquals("not_playing",check.result());
        assertFalse(check.accept(true,true,10,1,100,30001));
        assertEquals("invalid_or_stale_time",check.result());
        assertFalse(check.accept(true,true,-1,1,100,0));
        assertEquals("invalid_position_or_speed",check.result());
        assertTrue(check.accept(true,true,10,1,100,30000));
        check.noToken();
        assertEquals("fresh_controller",check.result());
        check.fail("ambiguous");
        assertEquals("ambiguous",check.result());
    }

    @Test public void eligibilityMatchesOriginalPolicy() {
        for(boolean title:new boolean[]{false,true})
        for(boolean playing:new boolean[]{false,true})
        for(long position:new long[]{-1,0,4000})
        for(float speed:new float[]{0,1,2,Float.NaN,Float.POSITIVE_INFINITY})
        for(long updated:new long[]{0,1})
        for(long age:new long[]{-1,0,30000,30001})
            assertEquals(title && PlexOverlayPolicy.notificationPlaybackFresh(playing,position,speed,updated,age),
                new PlexNoticeCheck().accept(title,playing,position,speed,updated,age));
    }
}
