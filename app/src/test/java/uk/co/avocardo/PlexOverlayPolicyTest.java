package uk.co.avocardo;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlexOverlayPolicyTest {
    @Test public void episodeOverlay(){
        PlexOverlayPolicy.Episode e=PlexOverlayPolicy.episode("S1 • E1 • From • 52 minutes");
        assertNotNull(e);assertEquals(1,e.season);assertEquals(1,e.episode);
        assertEquals("From",e.series);assertEquals(52,e.minutes);
        assertNotNull(PlexOverlayPolicy.episode("S2 · E10 · Paddington · 12 minutes"));
    }
    @Test public void rejectsUnverifiedLabels(){
        for(String s:new String[]{"From","S1 E1","S1 • E1 • From","S1 • E1 • From • 0 minutes","S1 • E1 • https://example.com • 52 minutes","S1 • E1 • password • 52 minutes"})
            assertNull(s,PlexOverlayPolicy.episode(s));
    }
    @Test public void playbackTiming(){
        assertEquals(118000L,PlexOverlayPolicy.millis("1:58",false));
        assertEquals(3045000L,PlexOverlayPolicy.millis("-50:45",true));
        assertEquals(3723000L,PlexOverlayPolicy.millis("1:02:03",false));
        assertEquals(-1L,PlexOverlayPolicy.millis("1:60",false));
        assertEquals(-1L,PlexOverlayPolicy.millis("1:02",true));
    }
    @Test public void progressionIsNotSeeking(){
        assertTrue(PlexOverlayPolicy.advancing(61000,63000,2000));
        assertFalse(PlexOverlayPolicy.advancing(61000,61000,2000));
        assertFalse(PlexOverlayPolicy.advancing(61000,59000,2000));
        assertFalse(PlexOverlayPolicy.advancing(61000,120000,2000));
        assertFalse(PlexOverlayPolicy.advancing(61000,63000,15000));
    }
    @Test public void notificationRecoveryRequiresFreshPlayingEvidence(){
        assertTrue(PlexOverlayPolicy.notificationPlaybackFresh(true,1000,1f,1000,0));
        assertTrue(PlexOverlayPolicy.notificationPlaybackFresh(true,1000,1f,1000,30000));
        assertFalse(PlexOverlayPolicy.notificationPlaybackFresh(true,1000,1f,1000,30001));
        assertFalse(PlexOverlayPolicy.notificationPlaybackFresh(false,1000,1f,1000,0));
        assertFalse(PlexOverlayPolicy.notificationPlaybackFresh(false,1000,1f,1000,0));
        assertFalse(PlexOverlayPolicy.notificationPlaybackFresh(true,-1,1f,1000,0));
        assertFalse(PlexOverlayPolicy.notificationPlaybackFresh(true,1000,0f,1000,0));
        assertFalse(PlexOverlayPolicy.notificationPlaybackFresh(true,1000,Float.NaN,1000,0));
        assertFalse(PlexOverlayPolicy.notificationPlaybackFresh(true,1000,Float.POSITIVE_INFINITY,1000,0));
        assertFalse(PlexOverlayPolicy.notificationPlaybackFresh(true,1000,1f,0,0));
        assertFalse(PlexOverlayPolicy.notificationPlaybackFresh(true,1000,1f,1000,-1));
    }
}
