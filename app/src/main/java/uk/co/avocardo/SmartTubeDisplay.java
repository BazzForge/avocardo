package uk.co.avocardo;

import org.json.JSONObject;
import java.util.LinkedHashSet;
import java.util.Collections;
import java.util.Map;

/** Display-only exact ID lookups through the existing authenticated household MQTT route. */
final class SmartTubeDisplay {
    static boolean validId(String id){return id!=null&&id.matches("[A-Za-z0-9_-]{11}");}
    static boolean needsTitle(String title){return title==null||title.trim().isEmpty()||title.trim().matches("(?i)(ok( — .*)?|unknown|unavailable|none|\\.\\.\\.)");}
    static String historyId(JSONObject row){
        if(row==null||row.isNull("title")||!"SmartTube".equals(row.optString("provider")))return "";
        JSONObject details=row.optJSONObject("details");
        String id=details==null?"":details.optString("history_video_id","");
        return validId(id)?id:"";
    }
    static String thumbnail(String id){return validId(id)?"https://i.ytimg.com/vi/"+id+"/mqdefault.jpg":"";}
    static boolean validThumbnail(String url){return url!=null&&url.matches("https://i\\.ytimg\\.com/vi/[A-Za-z0-9_-]{11}/mqdefault\\.jpg");}
    static JSONObject resolve(Iterable<String> ids)throws Exception{
        return resolveHistory(ids).getJSONObject("titles");
    }
    static JSONObject resolveHistory(Iterable<String> ids)throws Exception{
        LinkedHashSet<String> exact=new LinkedHashSet<>();
        for(String id:ids){if(validId(id))exact.add(id);if(exact.size()>=10)break;}
        if(exact.isEmpty())return new JSONObject().put("titles",new JSONObject()).put("descriptions",new JSONObject());
        JSONObject report=MqttBridge.readHousehold(Collections.singletonMap("display_ids",String.join(",",exact)));
        JSONObject names=report.optJSONObject("titles"),descriptions=report.optJSONObject("descriptions");
        JSONObject out=new JSONObject(),synopses=new JSONObject();
        for(String id:exact){
            Object value=names==null?null:names.opt(id);
            if(value instanceof String){String title=((String)value).trim();if(title.length()<=300&&!needsTitle(title))out.put(id,title);}
            Object description=descriptions==null?null:descriptions.opt(id);
            if(description instanceof String){String synopsis=((String)description).trim();if(!synopsis.isEmpty()&&synopsis.length()<=4800)synopses.put(id,synopsis);}
        }
        return new JSONObject().put("titles",out).put("descriptions",synopses);
    }
}
