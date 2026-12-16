package uk.co.avocardo;

import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URLEncoder;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Explicit opt-in official YouTube Data API. No scraping, guessed matches, or credentials in diagnostics. */
final class YoutubeLookup {
    private final ExecutorService worker=IdleWorker.serial("avocardo-youtube-lookup");
    private final LinkedHashMap<String,Result> cache=new LinkedHashMap<>(16,.75f,true);
    private String configuration="",pending="";
    private int generation=0;
    private boolean closed=false;
    private static final String ID="[A-Za-z0-9_-]{11}";
    private static final class Result {
        final JSONObject data;final long expires;
        Result(JSONObject d,long ttl){data=d;expires=System.currentTimeMillis()+ttl;}
    }
    private static String str(JSONObject o,String k){return o==null||o.isNull(k)?"":o.optString(k,"").trim();}
    private static void put(JSONObject o,String k,Object v){try{o.put(k,v);}catch(Exception ignored){}}
    private static String norm(String s){return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").trim();}
    private static boolean same(String a,String b){return !norm(a).isEmpty()&&norm(a).equals(norm(b));}
    private static boolean usable(String s){return !s.isEmpty()&&!s.startsWith("[URI or credential-like")&&s.length()<=500;}
    private static Result result(String status,long ttl){JSONObject o=new JSONObject();put(o,"metadata_status",status);return new Result(o,ttl);}
    // Release gate: local monitoring does not require the YouTube API.
    static boolean externalLookupsAllowed(){return false;}
    synchronized void enrich(JSONObject s,SharedPreferences prefs){
        if(!externalLookupsAllowed()){generation++;cache.clear();pending="";return;}
        String key=prefs.getString("youtube_api_key","").trim();
        boolean enabled=prefs.getBoolean("youtube_lookup_enabled",false);
        String cfg=enabled+"|"+key;
        if(!cfg.equals(configuration)){configuration=cfg;generation++;cache.clear();pending="";}
        if(!enabled)return;
        if(!key.matches("[A-Za-z0-9_-]{20,200}")){put(s,"metadata_status","youtube_key_required");return;}
        String title=str(s,"title"),channel=str(s,"channel_name"),id=str(s,"video_id");
        long duration=s.optLong("duration_ms",0);
        if("conflicting_ids".equals(str(s,"video_id_status"))){put(s,"metadata_status","conflicting_ids");return;}
        if(!usable(title)||!usable(channel)||duration<=0){put(s,"metadata_status","insufficient_match_fields");return;}
        String fingerprint=norm(title)+"|"+norm(channel)+"|"+duration/1000+"|"+id;
        Result r=cache.get(fingerprint);
        if(r!=null&&r.expires>System.currentTimeMillis()){
            for(java.util.Iterator<String> i=r.data.keys();i.hasNext();){String k=i.next();put(s,k,r.data.opt(k));}
            return;
        }
        put(s,"metadata_status","lookup_pending");
        if(closed||!pending.isEmpty())return;
        pending=fingerprint;int gen=generation;
        worker.execute(()->{
            Result resolved;
            try{if(!MediaListener.appEnabled(s.optString("app"),prefs))throw new java.io.IOException("Monitoring disabled");resolved=lookup(title,channel,duration,id,key,prefs);}
            catch(Exception e){resolved=result("youtube_lookup_error",900000L);}
            synchronized(YoutubeLookup.this){
                if(!closed&&gen==generation){
                    cache.put(fingerprint,resolved);while(cache.size()>32)cache.remove(cache.keySet().iterator().next());
                    pending="";
                }
            }
        });
    }
    // Per-installation cap, persisted across app restarts, reset at YouTube quota midnight Pacific.
    private static synchronized boolean reserveSearch(SharedPreferences prefs){
        String day=LocalDate.now(ZoneId.of("America/Los_Angeles")).toString();
        int count=day.equals(prefs.getString("youtube_search_day",""))?prefs.getInt("youtube_search_count",0):0;
        return count<40&&prefs.edit().putString("youtube_search_day",day).putInt("youtube_search_count",count+1).commit();
    }
    private static JSONObject api(String path,String key)throws Exception{
        if(!externalLookupsAllowed())throw new java.io.IOException("External YouTube requests paused");
        return MetadataEnricher.json("https://www.googleapis.com/youtube/v3/"+path,"X-Goog-Api-Key",key);
    }
    private static String enc(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
    private static Result lookup(String title,String channel,long duration,String id,String key,SharedPreferences prefs)throws Exception{
        boolean direct=id.matches(ID);
        LinkedHashSet<String> candidates=new LinkedHashSet<>();
        if(direct)candidates.add(id);
        else{
            if(!reserveSearch(prefs))return result("youtube_daily_search_limit",900000L);
            JSONArray items=api("search?part=id&type=video&maxResults=15&q="+enc(title+" "+channel),key).optJSONArray("items");
            if(items!=null)for(int i=0;i<items.length();i++){
                JSONObject item=items.optJSONObject(i);JSONObject obj=item==null?null:item.optJSONObject("id");
                String v=str(obj,"videoId");if(v.matches(ID))candidates.add(v);
            }
        }
        if(candidates.isEmpty())return result("no_unambiguous_match",900000L);
        JSONArray videos=api("videos?part=snippet,contentDetails&id="+String.join(",",candidates),key).optJSONArray("items");
        JSONObject found=null;
        if(videos!=null)for(int i=0;i<videos.length();i++){
            JSONObject item=videos.optJSONObject(i);if(item==null||!candidates.contains(str(item,"id")))continue;
            JSONObject sn=item.optJSONObject("snippet"),details=item.optJSONObject("contentDetails");
            if(!same(title,str(sn,"title"))||!same(channel,str(sn,"channelTitle")))continue;
            long ms;try{ms=Duration.parse(str(details,"duration")).toMillis();}catch(Exception e){continue;}
            if(ms<=0||Math.abs(ms-duration)>5000)continue;
            if(found!=null)return result("ambiguous_match",900000L);
            found=item;
        }
        if(found==null)return result("no_unambiguous_match",900000L);
        JSONObject sn=found.optJSONObject("snippet"),out=new JSONObject();
        String vid=str(found,"id");
        put(out,"video_id",vid);put(out,"video_url","https://www.youtube.com/watch?v="+vid);
        put(out,"video_id_status",direct?"identified":"matched_by_lookup");
        put(out,"metadata_status","matched");put(out,"metadata_source","YouTube Data API");
        put(out,"metadata_url","https://www.youtube.com/watch?v="+vid);
        put(out,"match_confidence",direct?"video ID + exact title/channel + duration within 5s":"exact title/channel + duration within 5s, single returned match");
        String description=str(sn,"description");
        if(!description.isEmpty()){
            // Public video descriptions may contain arbitrary URLs or promotional links.
            description=description.replaceAll("(?i)https?://\\S+","[link omitted]");
            if(description.length()>5000)description=description.substring(0,5000);
            put(out,"synopsis",description);
        }
        String published=str(sn,"publishedAt");if(published.matches("\\d{4}-\\d{2}-\\d{2}T.*"))put(out,"release_date",published.substring(0,10));
        return new Result(out,21600000L);
    }
    synchronized void close(){closed=true;generation++;cache.clear();worker.shutdownNow();}
}
