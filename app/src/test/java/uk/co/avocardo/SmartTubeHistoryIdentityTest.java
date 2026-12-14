package uk.co.avocardo;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SmartTubeHistoryIdentityTest {
    private JSONObject point(String id,long time,long position) throws Exception {
        JSONObject state=new JSONObject().put("schema_version",2).put("session_count",1)
            .put("app","SmartTube").put("title","OK").put("artist","Creator").put("content_type","video")
            .put("state","playing").put("captured_at_ms",time).put("position_ms",position).put("speed",1)
            .put("metadata_source","Android media session");
        if(id!=null)state.put("video_id",id).put("history_video_id",id).put("video_id_status","identified");
        return JournalCodec.point(state);
    }
    @Test public void sameTitleDifferentVideoDoesNotCreditAcrossBoundary() throws Exception {
        long now=1700000000000L;
        JSONObject first=point("AbCdEf123_-",now,1000);
        JSONObject second=point("ZyXwVu987_-",now+10000,11000);
        assertEquals("AbCdEf123_-",first.getString("history_video_id"));
        assertNull(JournalCodec.interval(first,second,10000,0));
        assertNotNull(JournalCodec.interval(first,point("AbCdEf123_-",now+10000,11000),10000,0));
        JSONObject legacy=point(null,now,1000);
        assertFalse(legacy.has("history_video_id"));
        assertNotNull(JournalCodec.interval(legacy,point(null,now+10000,11000),10000,0));
        assertFalse(point("invalid",now,1000).has("history_video_id"));
        assertNull(JournalCodec.interval(legacy,second,10000,0));
    }
}
