package uk.co.avocardo;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SmartTubeDisplayTest {
    @Test public void exactHistoryIdentityAndFixedHostOnly() throws Exception {
        String id="AbCdEf123_-";
        JSONObject row=new JSONObject().put("provider","SmartTube").put("title","OK")
            .put("details",new JSONObject().put("history_video_id",id));
        assertEquals(id,SmartTubeDisplay.historyId(row));
        assertTrue(SmartTubeDisplay.validThumbnail(SmartTubeDisplay.thumbnail(id)));
        assertFalse(SmartTubeDisplay.validThumbnail("https://i.ytimg.com.evil.example/vi/"+id+"/mqdefault.jpg"));
        assertFalse(SmartTubeDisplay.validThumbnail(SmartTubeDisplay.thumbnail(id)+"?tracking=1"));
        assertEquals("",SmartTubeDisplay.thumbnail("../bad/path"));
        assertEquals("",SmartTubeDisplay.historyId(row.put("title",JSONObject.NULL)));
        assertEquals("",SmartTubeDisplay.historyId(row.put("title","OK").put("provider","Plex")));
    }
    @Test public void onlyPlaceholderTitlesAreRecovered(){
        assertTrue(SmartTubeDisplay.needsTitle("OK"));
        assertTrue(SmartTubeDisplay.needsTitle("OK — Creator"));
        assertTrue(SmartTubeDisplay.needsTitle("..."));
        assertFalse(SmartTubeDisplay.needsTitle("OK Go DEBUNK"));
    }
}
