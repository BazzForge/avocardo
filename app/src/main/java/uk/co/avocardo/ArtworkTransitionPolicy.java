package uk.co.avocardo;

import org.json.JSONObject;

/** A temporary state-only guard limits cross-topic artwork mismatches.
 * Retained image bytes and state are still separate MQTT messages. */
final class ArtworkTransitionPolicy {
    private ArtworkTransitionPolicy(){}
    private static final String[] IDENTITY={"app","package","title","series_name","season_number","episode_number","video_id","artist","album","tivimate_mode","tivimate_last_channel","tivimate_programme_title"};
    static boolean needsGuard(boolean online,boolean artworkSent,boolean changed,String previous,JSONObject next)throws org.json.JSONException{
        if(!online||!artworkSent||!changed||previous.isEmpty())return false;
        JSONObject old=new JSONObject(previous);
        for(String key:IDENTITY)if(!old.optString(key,"").equals(next.optString(key,"")))return true;
        return false;
    }
    static JSONObject hidden(JSONObject current)throws org.json.JSONException{
        JSONObject guard=new JSONObject(current.toString());
        guard.put("artwork_transition",true);
        guard.put("artwork_available",false);
        guard.put("plex_show_artwork_available",false);
        guard.put("plex_season_artwork_available",false);
        return guard;
    }
}
