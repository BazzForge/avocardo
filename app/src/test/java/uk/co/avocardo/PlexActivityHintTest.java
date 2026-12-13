package uk.co.avocardo;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlexActivityHintTest {
    private JSONObject sample(int audio) throws Exception {
        return new JSONObject().put("state","idle").put("session_count",0)
            .put("android_session_count",0).put("android_plex_session_count",0)
            .put("plex_monitor_enabled",true).put("plex_foreground_age_ms",1000)
            .put("plex_reader_status","episode_unavailable")
            .put("plex_audio_probe","anonymous_device_activity")
            .put("plex_audio_media_count",audio).put("plex_audio_movie_count",audio);
    }

    @Test public void audioTransitionsNeverCreatePlayback() throws Exception {
        for(int n : new int[]{1,1,0,0,0,0,1,1}){
            JSONObject s=sample(n);
            String original=s.toString();
            assertEquals(n==1?"Movie audio detected · source unconfirmed":"No media audio detected",
                PlexActivityHint.describe(s,3000));
            assertEquals(original,s.toString());
        }
    }

    @Test public void sessionsAndOtherAudioTakePrecedence() throws Exception {
        for(String state:new String[]{"buffering","playing","paused"})
            assertEquals("",PlexActivityHint.describe(sample(1).put("state",state).put("app","Plex"),0));
        for(String key:new String[]{"session_count","android_session_count","android_plex_session_count"})
            assertEquals("",PlexActivityHint.describe(sample(1).put(key,1),0));
        assertEquals("",PlexActivityHint.describe(sample(1).put("plex_audio_media_count",2),0));
        assertEquals("",PlexActivityHint.describe(sample(1).put("plex_audio_movie_count",0),0));
    }

    @Test public void staleOrMissingEvidenceIsSuppressed() throws Exception {
        for(java.util.Iterator<String> keys=sample(1).keys();keys.hasNext();){
            String key=keys.next();
            JSONObject s=sample(1);
            s.remove(key);
            assertEquals(key,"",PlexActivityHint.describe(s,0));
        }
        assertEquals("",PlexActivityHint.describe(sample(1),15001));
        assertEquals("",PlexActivityHint.describe(sample(1),-1));
        assertEquals("",PlexActivityHint.describe(sample(1).put("plex_foreground_age_ms",5001),0));
        assertEquals("",PlexActivityHint.describe(sample(1).put("plex_reader_status","disabled"),0));
    }
}
