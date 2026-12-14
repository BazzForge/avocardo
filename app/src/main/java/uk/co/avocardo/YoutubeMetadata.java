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
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final YoutubeLookup lookup=new YoutubeLookup();
    private final WeightedCache<String,Entry> cache=new WeightedCache<>(24,2L*1024*1024,e->512L+(e.art==null?0:e.art.length));
    private String pending="";
    private boolean closed=false;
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
    private byte[] sessionUriArtwork(JSONObject s,String uri){
        if(!uri.equals(sessionUri)){clearSessionUri();sessionUri=uri;}
        if(sessionEntry!=null&&sessionEntry.expires>System.currentTimeMillis()){
            put(s,"thumbnail_status",sessionEntry.art==null?"session_uri_unavailable":"session_uri_matched");
            if(sessionEntry.art!=null)put(s,"artwork_source","SmartTube session URL");
            return sessionEntry.art;
        }
        put(s,"thumbnail_status","session_uri_pending");
        if(closed||!pending.isEmpty())return null;
        pending=uri;long epoch=sessionEpoch;
        worker.execute(()->{
            byte[] image=MetadataEnricher.art(uri,null,null);
            synchronized(YoutubeMetadata.this){
                if(!closed&&epoch==sessionEpoch&&uri.equals(sessionUri))sessionEntry=new Entry(image);
                pending="";
            }
        });
        return null;
    }
    synchronized byte[] artwork(JSONObject s,byte[] local,SharedPreferences prefs,String sessionUrl){
        boolean eligible="SmartTube".equals(str(s,"app"))&&("playing".equals(str(s,"state"))||"paused".equals(str(s,"state")))&&ProviderConsent.enabled(prefs,"smarttube_session_thumbnail",false);
        String uri=eligible?SmartTubeArtworkUri.canonical(sessionUrl,str(s,"video_id")):"";
        if(local!=null||uri.isEmpty())clearSessionUri();
        else return sessionUriArtwork(s,uri);
        if(!YoutubeLookup.externalLookupsAllowed()){
            cache.clear();
            put(s,"metadata_status","local_only");
            put(s,"thumbnail_status",local!=null?"session_artwork":"external_lookup_paused");
            return local;
        }
        lookup.enrich(s,prefs);
        if(local!=null){put(s,"thumbnail_status","session_artwork");return local;}
        String id=str(s,"video_id");
        if(!id.matches(ID)){put(s,"thumbnail_status","video_id_unavailable");return null;}
        if(!prefs.getBoolean("youtube_thumbnail_enabled",false)){put(s,"thumbnail_status","disabled");return null;}
        Entry e=cache.get(id);
        if(e!=null&&e.expires>System.currentTimeMillis()){
            put(s,"thumbnail_status",e.art==null?"unavailable":"matched");
            if(e.art!=null)put(s,"artwork_source","YouTube thumbnail");
            return e.art;
        }
        put(s,"thumbnail_status","lookup_pending");
        if(closed||!pending.isEmpty())return null;
        pending=id;
        worker.execute(()->{
            // No user-controlled URL, redirects, cookies, or credentials.
            byte[] art=YoutubeLookup.externalLookupsAllowed()?MetadataEnricher.art("https://i.ytimg.com/vi/"+id+"/hqdefault.jpg",null,null):null;
            synchronized(YoutubeMetadata.this){
                if(!closed)cache.put(id,new Entry(art));
                pending="";
            }
        });
        return null;
    }
    synchronized void resetSessionArtwork(){clearSessionUri();}
    synchronized void close(){closed=true;clearSessionUri();lookup.close();cache.clear();worker.shutdownNow();}
}
