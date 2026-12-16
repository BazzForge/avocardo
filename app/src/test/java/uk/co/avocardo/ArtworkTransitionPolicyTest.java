package uk.co.avocardo;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ArtworkTransitionPolicyTest {
 @Test public void guardOnlyForChangedArtWithChangedIdentityOnLiveConnection()throws Exception{
  JSONObject old=new JSONObject().put("app","Plex").put("title","Episode A").put("position_ms",10);
  JSONObject next=new JSONObject(old.toString()).put("title","Episode B");
  assertTrue(ArtworkTransitionPolicy.needsGuard(true,true,true,old.toString(),next));
  assertFalse(ArtworkTransitionPolicy.needsGuard(true,true,false,old.toString(),next));
  assertFalse(ArtworkTransitionPolicy.needsGuard(false,true,true,old.toString(),next));
  assertFalse(ArtworkTransitionPolicy.needsGuard(true,false,true,old.toString(),next));
  assertFalse(ArtworkTransitionPolicy.needsGuard(true,true,true,old.toString(),new JSONObject(old.toString()).put("position_ms",20)));
  assertTrue(ArtworkTransitionPolicy.needsGuard(true,true,true,old.toString(),new JSONObject(old.toString()).put("app","SmartTube")));
 }
 @Test public void temporaryStatePreservesMediaAndTimingButSuppressesAllArt()throws Exception{
  JSONObject current=new JSONObject().put("title","Episode B").put("captured_at_ms",2000)
    .put("artwork_available",true).put("plex_show_artwork_available",true).put("plex_season_artwork_available",true);
  JSONObject hidden=ArtworkTransitionPolicy.hidden(current);
  assertTrue(hidden.getBoolean("artwork_transition"));
  assertEquals("Episode B",hidden.getString("title"));
  assertEquals(2000L,hidden.getLong("captured_at_ms"));
  for(String key:new String[]{"artwork_available","plex_show_artwork_available","plex_season_artwork_available"}){
    assertFalse(hidden.getBoolean(key));assertTrue(current.getBoolean(key));
  }
  assertFalse(current.has("artwork_transition"));
 }
}
