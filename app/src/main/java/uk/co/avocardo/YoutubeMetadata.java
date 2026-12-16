package uk.co.avocardo;

import android.content.SharedPreferences;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Bundle;
import org.json.JSONObject;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local session normalization; optional, fixed-host thumbnail fetch, never a title search. */
final class YoutubeMetadata {
    private final ExecutorService worker=IdleWorker.serial("avocardo-youtube-art");
    private final YoutubeLookup lookup=new YoutubeLookup();
    private final WeightedCache<String,Entry> cache=new WeightedCache<>(24,2L*1024*1024,e->512L+(e.art==null?0:e.art.length));
    private String pending="";
    private boolean closed=false;
    private String directTarget="";
    private long directEpoch,lastPrune=-1;
    private void directTarget(String target){
        if(!directTarget.equals(target)){directTarget=target;directEpoch++;}
        if(target.isEmpty())cache.clear();
    }
    private static boolean thumbnailAllowed(SharedPreferences prefs,String key){
        return prefs.getBoolean("monitor",true)&&prefs.getBoolean("monitor_smarttube",true)&&ProviderConsent.enabled(prefs,key,false);
    }
    static boolean requestCurrent(boolean closed,long requestedEpoch,long currentEpoch,String requested,String target,boolean allowed){
        return !closed&&allowed&&requestedEpoch==currentEpoch&&!requested.isEmpty()&&requested.equals(target);
    }
    private static final String ID="[A-Za-z0-9_-]{11}";
    private static final class Entry {
        final byte[] art; final long expires;
        Entry(byte[] art){this.art=art;expires=System.currentTimeMillis()+(art==null?120000L:21600000L);}
    }
    static boolean supported(String app){return "SmartTube".equals(app)||"YouTube (test)".equals(app);}
    private static void put(JSONObject s,String key,Object val){try{s.put(key,val==null?JSONObject.NULL:val);}catch(Exception ignored){}}
    private static String str(JSONObject s,String key){return s.isNull(key)?"":s.optString(key,"").trim();}
    // Accept only explicit media IDs and exact recognised YouTube URL forms.
    static String videoId(String raw,boolean allowBare){
        if(raw==null||raw.length()>2048)return null;
        String s=raw.trim();
        if(allowBare&&s.matches(ID))return s;
        try{
            URI u=new URI(s);
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getUserInfo()!=null||u.getHost()==null||(u.getPort()!=-1&&u.getPort()!=443))return null;
            String host=u.getHost().toLowerCase(Locale.ROOT),path=u.getRawPath();
            if(path==null)return null;
            if(host.equals("youtu.be")&&path.matches("/"+ID))return path.substring(1);
            if(host.equals("youtube.com")||host.equals("www.youtube.com")||host.equals("m.youtube.com")||host.equals("music.youtube.com")){
                if(path.matches("/(shorts|live|embed)/"+ID))return path.substring(path.lastIndexOf('/')+1);
                if(path.equals("/watch")&&u.getRawQuery()!=null){
                    String found=null;
                    for(String pair:u.getRawQuery().split("&"))if(pair.startsWith("v=")){
                        String val=pair.substring(2);
                        if(!val.matches(ID)||(found!=null&&!found.equals(val)))return null;
                        found=val;
                    }
                    return found;
                }
            }
            if((host.equals("i.ytimg.com")||host.equals("img.youtube.com"))&&path.matches("/(vi|vi_webp)/"+ID+"/[A-Za-z0-9_-]+\\.(jpg|webp|png)"))return path.split("/")[2];
        }catch(Exception ignored){}
        return null;
    }
    private static void add(LinkedHashSet<String> ids,String s,boolean bare){String id=videoId(s,bare);if(id!=null)ids.add(id);}
    private static String metadata(MediaMetadata m,String key){try{return m==null?null:m.getString(key);}catch(Exception e){return null;}}
    private static void extras(LinkedHashSet<String> ids,Bundle b){
        if(b==null)return;
        for(String k:new String[]{"videoId","video_id","VIDEO_ID","youtube_video_id","media_id","mediaId","android.media.metadata.MEDIA_ID"})try{add(ids,b.getString(k),true);}catch(Exception ignored){}
        for(String k:new String[]{"videoUrl","video_url","watchUrl","watch_url","media_uri","android.media.metadata.MEDIA_URI"})try{add(ids,b.getString(k),false);}catch(Exception ignored){}
    }
    static void normalize(JSONObject s,MediaController c,MediaMetadata m,PlaybackState p){
        put(s,"content_type","video");
        put(s,"metadata_source","Android media session");
        put(s,"metadata_status","local_only");
        String channel=str(s,"artist");
        if(channel.isEmpty())channel=str(s,"subtitle");
        if(!channel.isEmpty())put(s,"channel_name",channel);
        String description=str(s,"description");
        if(!description.isEmpty()&&!description.startsWith("[URI or credential-like"))put(s,"synopsis",description);
        LinkedHashSet<String> ids=new LinkedHashSet<>();
        add(ids,metadata(m,MediaMetadata.METADATA_KEY_MEDIA_ID),true);
        for(String key:new String[]{"videoId","video_id","youtube_video_id","VIDEO_ID"})add(ids,metadata(m,key),true);
        for(String key:new String[]{MediaMetadata.METADATA_KEY_MEDIA_URI,MediaMetadata.METADATA_KEY_ART_URI,MediaMetadata.METADATA_KEY_ALBUM_ART_URI,MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI})add(ids,metadata(m,key),false);
        try{extras(ids,c.getExtras());}catch(Exception ignored){}
        if(p!=null)try{extras(ids,p.getExtras());}catch(Exception ignored){}
        if(ids.size()==1){
            String id=ids.iterator().next();if("SmartTube".equals(str(s,"app")))put(s,"history_video_id",id);put(s,"video_id",id);put(s,"video_url","https://www.youtube.com/watch?v="+id);
            put(s,"video_id_status","identified");
        }else put(s,"video_id_status",ids.isEmpty()?"not_exposed":"conflicting_ids");
    }
    static String sessionArtworkUri(JSONObject s,MediaMetadata m){
        if(!"SmartTube".equals(str(s,"app"))||!"identified".equals(str(s,"video_id_status")))return "";
        for(String key:new String[]{MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,MediaMetadata.METADATA_KEY_ALBUM_ART_URI,MediaMetadata.METADATA_KEY_ART_URI}){
            String uri=SmartTubeArtworkUri.canonical(metadata(m,key),str(s,"video_id"));
            if(!uri.isEmpty())return uri;
        }
        return "";
    }
    private long sessionEpoch=0;
    private String sessionUri="";
    private Entry sessionEntry;
    private void clearSessionUri(){if(!sessionUri.isEmpty()){sessionEpoch++;sessionUri="";sessionEntry=null;}}
    private byte[] sessionUriArtwork(JSONObject s,String uri,boolean exactId,SharedPreferences prefs){
        String prefix=exactId?"video_id":"session_uri";
        if(!uri.equals(sessionUri)){clearSessionUri();sessionUri=uri;}
        if(sessionEntry!=null&&sessionEntry.expires>System.currentTimeMillis()){
            put(s,"thumbnail_status",prefix+(sessionEntry.art==null?"_unavailable":"_matched"));
            if(sessionEntry.art!=null)put(s,"artwork_source",exactId?"SmartTube video ID URL":"SmartTube session URL");
            return sessionEntry.art;
        }
        // Do not retain an expired image while a replacement is pending.
        sessionEntry=null;
        put(s,"thumbnail_status",prefix+"_pending");
        if(closed||!pending.isEmpty())return null;
        pending=uri;long epoch=sessionEpoch;
        worker.execute(()->{
            try{
                synchronized(YoutubeMetadata.this){
                    if(!requestCurrent(closed,epoch,sessionEpoch,uri,sessionUri,thumbnailAllowed(prefs,"smarttube_session_thumbnail")))return;
                }
                byte[] image=MetadataEnricher.art(uri,null,null);
                synchronized(YoutubeMetadata.this){
                    if(requestCurrent(closed,epoch,sessionEpoch,uri,sessionUri,thumbnailAllowed(prefs,"smarttube_session_thumbnail")))sessionEntry=new Entry(image);
                }
            }finally{synchronized(YoutubeMetadata.this){pending="";}}
        });
        return null;
    }
    // The direct thumbnail option is independent of title/metadata API consent.
    synchronized byte[] artwork(JSONObject s,byte[] local,SharedPreferences prefs,String sessionUrl){
        boolean eligible="SmartTube".equals(str(s,"app"))&&"identified".equals(str(s,"video_id_status"))&&("playing".equals(str(s,"state"))||"paused".equals(str(s,"state")));
        String id=str(s,"video_id");
        String uri=eligible&&thumbnailAllowed(prefs,"smarttube_session_thumbnail")?SmartTubeArtworkUri.canonical(sessionUrl,id):"";
        String direct=local==null&&eligible&&thumbnailAllowed(prefs,"smarttube_id_thumbnail")?SmartTubeArtworkUri.exactIdThumbnail(id):"";
        directTarget(direct);
        long now=android.os.SystemClock.elapsedRealtime();
        if(MonitoringPolicy.due(now,lastPrune,60000L)){lastPrune=now;long wall=System.currentTimeMillis();cache.removeIf(e->e.expires<=wall);}
        if(local!=null){clearSessionUri();put(s,"thumbnail_status","session_artwork");return local;}
        // Prefer the restored exact-ID method when selected. The independently
        // consented session URI remains available if the direct image fails.
        if(!direct.isEmpty()){
            Entry cached=cache.get(direct);
            if(cached!=null&&cached.expires>System.currentTimeMillis()){
                if(cached.art!=null){clearSessionUri();put(s,"thumbnail_status","video_id_matched");put(s,"artwork_source","SmartTube video ID URL");return cached.art;}
                if(!uri.isEmpty()&&!uri.equals(direct))return sessionUriArtwork(s,uri,false,prefs);
                clearSessionUri();put(s,"thumbnail_status","video_id_unavailable");return null;
            }
            clearSessionUri();put(s,"thumbnail_status","video_id_pending");
            if(!closed&&pending.isEmpty()){
                pending=direct;long epoch=directEpoch;
                worker.execute(()->{
                    try{
                        synchronized(YoutubeMetadata.this){
                            if(!requestCurrent(closed,epoch,directEpoch,direct,directTarget,thumbnailAllowed(prefs,"smarttube_id_thumbnail")))return;
                        }
                        byte[] image=MetadataEnricher.art(direct,null,null);
                        synchronized(YoutubeMetadata.this){
                            if(requestCurrent(closed,epoch,directEpoch,direct,directTarget,thumbnailAllowed(prefs,"smarttube_id_thumbnail")))cache.put(direct,new Entry(image));
                        }
                    }finally{synchronized(YoutubeMetadata.this){pending="";}}
                });
            }
            return null;
        }
        cache.clear();
        if(!uri.isEmpty())return sessionUriArtwork(s,uri,false,prefs);
        clearSessionUri();
        put(s,"thumbnail_status","external_lookup_paused");
        return null;
    }
    synchronized void resetSessionArtwork(){clearSessionUri();directTarget("");lastPrune=-1;}
    synchronized void close(){closed=true;clearSessionUri();lookup.close();cache.clear();worker.shutdownNow();}
}
