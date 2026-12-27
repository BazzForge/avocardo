package uk.co.avocardo;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import org.json.JSONObject;
import org.json.JSONArray;

/** Public catalogue only. Never requests playlists, streams, provider credentials or per-channel searches. */
final class ChannelLogos {
    private static final int MAX=24*1024*1024, MAX_INDEX=8*1024*1024;
    private static final ExecutorService IO=IdleWorker.serial("avocardo-channel-logos");
    private static final class Catalogue {
        final Map<String,String> local,world;
        final boolean worldReady;
        Catalogue(Map<String,String> local,Map<String,String> world,boolean ready){
            this.local=Collections.unmodifiableMap(local);this.world=Collections.unmodifiableMap(world);this.worldReady=ready;
        }
    }
    private static volatile Catalogue catalogue=new Catalogue(Collections.emptyMap(),Collections.emptyMap(),false);
    private static volatile boolean loaded=false,busy=false;
    private static volatile String status="not_downloaded";
    private static volatile JSONObject report=new JSONObject();
    private static final class Stats {
        final long started=android.os.SystemClock.elapsedRealtime();
        long completedBytes=0,read=0,total=-1,stored=0,last=0;
        int processed=0,records=0,eligible=0,local=0,world=0;
        String phase="Connecting",result="refreshing";
        void update(boolean force){
            long now=android.os.SystemClock.elapsedRealtime();
            if(!force&&now-last<300)return;
            last=now;
            try{report=new JSONObject().put("phase",phase).put("result",result).put("bytes",completedBytes+read).put("stage_bytes",read).put("stage_total",total).put("processed",processed).put("records",records).put("eligible_logo_ids",eligible).put("country_names",local).put("worldwide_names",world).put("stored_bytes",stored).put("elapsed_ms",now-started);}catch(Exception ignored){}
        }
        void stage(String name,int n){phase=name;processed=0;records=n;read=0;total=-1;update(true);}
    }
    static boolean refreshing(){return busy;}
    static JSONObject progress(){return report;}
    static String progressText(Context c){
        JSONObject j=report;
        if(!busy&&j.length()==0){
            String previous=c.getSharedPreferences("logo_progress",Context.MODE_PRIVATE).getString("last","");
            try{j=new JSONObject(previous);}catch(Exception ignored){}
        }
        if(j.length()==0)return summary();
        String result=j.optString("result");
        StringBuilder s=new StringBuilder(busy?j.optString("phase"):"Result: "+result.replace('_',' '));
        s.append("\nData received: ").append(String.format(Locale.ROOT,"%.2f MiB",j.optLong("bytes")/1048576.0));
        if(busy&&j.optInt("records")>0)s.append("\nRecords processed: ").append(j.optInt("processed")).append(" / ").append(j.optInt("records"));
        else if(busy&&j.optLong("stage_total",-1)>0)s.append("\nCurrent download: ").append(Math.min(100,100*j.optLong("stage_bytes")/j.optLong("stage_total"))).append("%");
        s.append("\nEligible logo channel IDs: ").append(j.optInt("eligible_logo_ids")).append("\nCountry-specific names: ").append(j.optInt("country_names")).append("\nWorldwide names: ").append(j.optInt("worldwide_names"));
        if(j.optLong("stored_bytes")>0)s.append("\nLocal index: ").append(String.format(Locale.ROOT,"%.2f MiB",j.optLong("stored_bytes")/1048576.0));
        s.append("\nElapsed: ").append(String.format(Locale.ROOT,"%.1f s",j.optLong("elapsed_ms")/1000.0));
        if(!busy&&!"success".equals(result))s.append("\nPrevious catalogue retained. ").append(summary());
        return s.toString();
    }
    private static AtomicFile file(Context c){return new AtomicFile(new File(c.getFilesDir(),"public-channel-logos.json"));}
    private static String key(String country,String name){return country+"|"+TivimateGuide.canonical(name);}
    static String publicLogo(String raw){
        String safe=TivimateGuide.logo(raw);
        if(safe.isEmpty())return "";
        try{
            String host=new URI(safe).getHost().toLowerCase(Locale.ROOT);
            // Only these public image hosting origins are automatically accepted.
            return host.equals("i.imgur.com")||host.equals("upload.wikimedia.org")?safe:"";
        }catch(Exception e){return "";}
    }
    private static byte[] read(InputStream in,int limit)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        while((n=in.read(buf))!=-1){if(out.size()+n>limit)throw new IOException("Size limit");out.write(buf,0,n);}return out.toByteArray();
    }
    private static byte[] download(String name,Stats stats)throws Exception{
        HttpURLConnection conn=(HttpURLConnection)new URL("https://iptv-org.github.io/api/"+name).openConnection();
        try{
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(15000);conn.setReadTimeout(15000);
            conn.setRequestProperty("Accept","application/json");conn.setRequestProperty("Accept-Encoding","identity");
            if(conn.getResponseCode()!=200||conn.getContentLengthLong()>MAX)throw new IOException("Catalogue response rejected");
            stats.total=conn.getContentLengthLong();stats.update(true);
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;
                while((n=in.read(buf))!=-1){
                    if(out.size()+n>MAX)throw new IOException("Size limit");
                    out.write(buf,0,n);stats.read+=n;stats.update(false);
                }
                stats.completedBytes+=stats.read;stats.read=0;stats.total=-1;stats.update(true);return out.toByteArray();
            }
        }finally{conn.disconnect();}
    }
    private static void load(Context c){
        if(loaded)return;
        loaded=true;
        try(InputStream in=file(c).openRead()){
            JSONObject j=new JSONObject(new String(read(in,MAX_INDEX),StandardCharsets.UTF_8));
            boolean current=j.optInt("schema",0)==2;
            JSONObject local=current?j.getJSONObject("country"):j;
            Map<String,String> result=new HashMap<>(),world=new HashMap<>();
            Iterator<String> keys=local.keys();while(keys.hasNext()){String k=keys.next(),url=publicLogo(local.optString(k));if(!url.isEmpty())result.put(k,url);}
            if(current){
                JSONObject global=j.getJSONObject("worldwide");
                Iterator<String> names=global.keys();
                while(names.hasNext()){
                    String name=names.next(),ref=global.optString(name),url=result.get(ref);
                    if(url!=null&&ref.endsWith("|"+name))world.put(name,ref);
                }
            }
            catalogue=new Catalogue(result,world,current);status="ready";
        }catch(Exception e){status="not_downloaded";}
    }
    static void ensure(Context c){
        if(loaded)return;
        Context app=c.getApplicationContext();IO.execute(()->load(app));
    }
    static String summary(){return (busy?"Downloading public logo catalogue":status.replace('_',' '))+" · "+catalogue.local.size()+" country-specific channel names · "+catalogue.world.size()+" worldwide names"+(catalogue.worldReady?"":" · Refresh catalogue for worldwide matching");}
    static synchronized void refresh(Context c,java.util.function.Consumer<String> result){
        if(busy){result.accept("Logo catalogue refresh already running.");return;}
        busy=true;Context app=c.getApplicationContext();Stats stats=new Stats();stats.update(true);
        IO.execute(()->{
            try{
                load(app);
                // Parse only channel-level logos currently in use, never stream URLs.
                Map<String,String> byId=new HashMap<>();
                Map<String,Integer> scores=new HashMap<>();
                stats.stage("Downloading logo records",0);
                JSONArray logos=new JSONArray(new String(download("logos.json",stats),StandardCharsets.UTF_8));
                if(logos.length()>150000)throw new IOException("Too many logos");
                stats.stage("Processing logo records",logos.length());
                for(int i=0;i<logos.length();i++){
                    stats.processed=i+1;stats.eligible=byId.size();if(i%128==0)stats.update(false);
                    JSONObject item=logos.optJSONObject(i);if(item==null||!item.optBoolean("in_use",false)||!item.isNull("feed"))continue;
                    String id=item.optString("channel"),url=publicLogo(item.optString("url"));
                    if(id.isEmpty()||url.isEmpty())continue;
                    int score=url.toLowerCase(Locale.ROOT).endsWith(".svg")?0:1000;
                    score+=Math.min(999,Math.max(0,item.optInt("width",0)));
                    if(!scores.containsKey(id)||score>scores.get(id)){scores.put(id,score);byId.put(id,url);}
                }
                stats.eligible=byId.size();logos=null;
                stats.stage("Downloading channel names",0);
                JSONArray channels=new JSONArray(new String(download("channels.json",stats),StandardCharsets.UTF_8));
                if(channels.length()>150000)throw new IOException("Too many channels");
                Map<String,String> owners=new HashMap<>(),resultMap=new HashMap<>(),worldOwners=new HashMap<>(),worldRefs=new HashMap<>();
                Set<String> ambiguous=new HashSet<>(),worldAmbiguous=new HashSet<>();
                stats.stage("Matching channel names",channels.length());
                for(int i=0;i<channels.length();i++){
                    stats.processed=i+1;stats.local=resultMap.size();stats.world=worldRefs.size();if(i%128==0)stats.update(false);
                    JSONObject item=channels.optJSONObject(i);if(item==null||!item.isNull("closed")||item.optBoolean("is_nsfw",false))continue;
                    String id=item.optString("id"),region=TivimateGuide.country(item.optString("country"));
                    if(region.isEmpty()||id.isEmpty())continue;
                    JSONArray names=item.optJSONArray("alt_names");
                    List<String> variants=new ArrayList<>();variants.add(item.optString("name"));
                    if(names!=null)for(int n=0;n<Math.min(20,names.length());n++)variants.add(names.optString(n));
                    // Register all identities, even channels without usable logos, to reject ambiguous names.
                    for(String name:variants){
                        if(name.isEmpty()||name.length()>200)continue;
                        String n=TivimateGuide.canonical(name);
                        if(n.isEmpty())continue;
                        String k=key(region,name),previous=owners.putIfAbsent(k,id);
                        String priorWorld=worldOwners.putIfAbsent(n,id);
                        if(priorWorld!=null&&!priorWorld.equals(id)){worldAmbiguous.add(n);worldRefs.remove(n);}
                        else if(!worldAmbiguous.contains(n)&&byId.containsKey(id))worldRefs.put(n,k);
                        if(previous!=null&&!previous.equals(id)){ambiguous.add(k);resultMap.remove(k);continue;}
                        if(!ambiguous.contains(k)&&byId.containsKey(id))resultMap.put(k,byId.get(id));
                    }
                }
                worldRefs.entrySet().removeIf(e->!resultMap.containsKey(e.getValue()));
                stats.local=resultMap.size();stats.world=worldRefs.size();stats.stage("Saving catalogue",0);
                byte[] data=new JSONObject().put("schema",2).put("country",new JSONObject(resultMap)).put("worldwide",new JSONObject(worldRefs)).toString().getBytes(StandardCharsets.UTF_8);
                if(data.length>MAX_INDEX||resultMap.isEmpty())throw new IOException("Invalid catalogue index");
                AtomicFile f=file(app);FileOutputStream out=null;
                try{out=f.startWrite();out.write(data);f.finishWrite(out);out=null;}finally{if(out!=null)f.failWrite(out);}
                catalogue=new Catalogue(resultMap,worldRefs,true);status="ready";stats.stored=data.length;stats.result="success";stats.phase="Complete";stats.update(true);
                result.accept("Logo catalogue saved: "+resultMap.size()+" unambiguous country-specific names; "+worldRefs.size()+" unique worldwide names. "+String.format(Locale.ROOT,"%.2f MiB",data.length/1048576.0));
            }catch(Exception e){status="refresh_failed";stats.result="refresh_failed";stats.update(true);result.accept("Logo catalogue refresh failed. Previous catalogue retained.");}
            finally{app.getSharedPreferences("logo_progress",Context.MODE_PRIVATE).edit().putString("last",report.toString()).apply();busy=false;}
        });
    }
    static void append(JSONObject state,Context c,SharedPreferences prefs,String channel){
        try{
            if(!prefs.getBoolean("tivimate_public_catalogue_enabled",false))return;
            if(state.has("tivimate_channel_logo_url")){state.put("tivimate_channel_logo_source","Approved XMLTV host");return;}
            ensure(c);String[] parts=TivimateGuide.splitCountry(channel);
            Catalogue cat=catalogue;
            String name=TivimateGuide.canonical(parts[1]);
            state.put("tivimate_channel_logo_lookup_name",name);
            String ref=key(parts[0],parts[1]),url=cat.local.get(ref);
            String scope="country_preferred";
            if(url==null&&cat.worldReady){
                ref=cat.world.get(name);
                if(ref!=null){url=cat.local.get(ref);scope="worldwide_unique";}
            }
            if(url==null){
                state.put("tivimate_channel_logo_status",busy?"catalogue_refreshing":cat.local.isEmpty()?status:!cat.worldReady?"worldwide_catalogue_refresh_required":"logo_not_matched");
                return;
            }
            state.put("tivimate_channel_logo_country",ref.substring(0,ref.indexOf('|')));
            state.put("tivimate_channel_logo_match_scope",scope);
            state.put("tivimate_channel_logo_url",url).put("tivimate_channel_logo_status","matched").put("tivimate_channel_logo_source","Public channel catalogue");
        }catch(Exception ignored){}
    }
}
