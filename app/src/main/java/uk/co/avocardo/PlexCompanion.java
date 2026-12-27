package uk.co.avocardo;

import android.content.SharedPreferences;
import android.os.SystemClock;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import android.util.Xml;
import java.io.*;
import java.net.*;
import java.util.UUID;
import java.util.concurrent.*;

/** Experimental, consented, read-only loopback video timeline. No token or remote host. */
final class PlexCompanion implements AutoCloseable {
    static final String KEY="plex_companion_enabled";
    private final ExecutorService executor=IdleWorker.serial("avocardo-plex-companion");
    private final String client=UUID.randomUUID().toString();
    private volatile String status="awaiting_probe";
    private volatile Frame verified;
    private Frame prior;
    private boolean busy,closed;
    private long next, generation;
    private int command;
    static boolean enabled(SharedPreferences p) {
        return p.getBoolean("monitor",true)&&p.getBoolean("monitor_plex",true)&&ProviderConsent.enabled(p,KEY,false);
    }
    static final class Frame {
        String player,server,key,title,series,kind,state;
        int season=-1,episode=-1;
        long position=-1,duration=-1,at;
        boolean complete() {
            return validId(player)&&validId(server)&&key!=null&&key.matches("[0-9]{1,12}")
                && label(title)&&("movie".equals(kind)||"episode".equals(kind)&&label(series)&&season>=0&&episode>=0)
                && duration>0&&duration<=86400000L&&position>=0&&position<=duration;
        }
        boolean same(Frame f) {
            return f!=null&&player.equals(f.player)&&server.equals(f.server)&&key.equals(f.key)
                &&kind.equals(f.kind)&&title.equals(f.title)&&java.util.Objects.equals(series,f.series)
                &&season==f.season&&episode==f.episode&&Math.abs(duration-f.duration)<=2000;
        }
    }
    static boolean validId(String s){return s!=null&&s.matches("[A-Za-z0-9_.:-]{1,160}");}
    static boolean label(String s){return s!=null&&!s.trim().isEmpty()&&s.length()<=240&&!PlexOverlayPolicy.sensitive(s);}
    static boolean advancing(Frame a,Frame b){
        return b!=null&&a!=null&&a.complete()&&b.complete()&&b.same(a)&&"playing".equals(a.state)
            &&"playing".equals(b.state)&&PlexOverlayPolicy.advancing(a.position,b.position,b.at-a.at);
    }
    private static long number(String v){try{return v!=null&&v.matches("[0-9]{1,12}")?Long.parseLong(v):-1;}catch(Exception e){return -1;}}
    private static int index(String v){long n=number(v);return n>=0&&n<=99999?(int)n:-1;}
    private static String attr(XmlPullParser x,String k){return x.getAttributeValue(null,k);}
    private static XmlPullParser parser(byte[] bytes)throws Exception{
        String xml=new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
        if(xml.toUpperCase(java.util.Locale.ROOT).contains("<!DOCTYPE")||xml.indexOf('\0')>=0)throw new IOException("unsafe_xml");
        XmlPullParser x=Xml.newPullParser();
        x.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        x.setInput(new StringReader(xml));return x;
    }
    private byte[] request(String path,String target)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL("http://127.0.0.1:32500"+path).openConnection(Proxy.NO_PROXY);
        long deadline=SystemClock.elapsedRealtime()+3000;
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(800);c.setReadTimeout(1000);
            c.setUseCaches(false);c.setRequestProperty("Accept","application/xml");
            c.setRequestProperty("X-Plex-Client-Identifier",client);
            c.setRequestProperty("X-Plex-Product","AvoCARDo");
            c.setRequestProperty("X-Plex-Version","1");
            if(target!=null)c.setRequestProperty("X-Plex-Target-Client-Identifier",target);
            int response=c.getResponseCode();
            if(response!=200)throw new IOException("http_"+response);
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];int n;
                while((n=in.read(buf))!=-1){if(SystemClock.elapsedRealtime()>deadline)throw new IOException("response_limit");if(out.size()+n>131072)throw new IOException("response_limit");out.write(buf,0,n);}
                return out.toByteArray();
            }
        }finally{c.disconnect();}
    }
    private String identity()throws Exception{
        XmlPullParser x=parser(request("/resources",null));String id=null;int count=0;
        for(int e=x.next();e!=XmlPullParser.END_DOCUMENT;e=x.next()){
            if(e==XmlPullParser.START_TAG&&"Player".equals(x.getName())){
                count++;String product=attr(x,"product");
                if(product!=null&&product.toLowerCase(java.util.Locale.ROOT).contains("plex"))id=attr(x,"machineIdentifier");
            }
        }
        if(count!=1||!validId(id))throw new IOException("identity_unavailable");
        return id;
    }
    private Frame poll()throws Exception{
        String id=identity();
        XmlPullParser x=parser(request("/player/timeline/poll?wait=0&includeMetadata=1&commandID="+(++command),id));
        Frame f=null;int videos=0,children=0,depth=-1;boolean bound=false;
        for(int e=x.next();e!=XmlPullParser.END_DOCUMENT;e=x.next()){
            if(e==XmlPullParser.START_TAG){
                if(x.getDepth()==1){
                    bound=id.equals(attr(x,"machineIdentifier"))&&!"true".equalsIgnoreCase(attr(x,"disconnected"))&&!"1".equals(attr(x,"disconnected"));
                }else if(x.getDepth()==2&&"timeline".equalsIgnoreCase(x.getName())&&"video".equals(attr(x,"type"))&&!"stopped".equals(attr(x,"state"))){
                    videos++;f=new Frame();depth=x.getDepth();children=0;
                    f.player=id;f.server=attr(x,"machineIdentifier");f.key=attr(x,"ratingKey");
                    String path=attr(x,"key");
                    if(path!=null&&path.matches("/library/metadata/[0-9]{1,12}")){
                        String k=path.substring("/library/metadata/".length());
                        if(f.key!=null&&!f.key.equals(k))throw new IOException("conflicting_key");
                        f.key=k;
                    }
                    f.state=attr(x,"state");f.position=number(attr(x,"time"));f.duration=number(attr(x,"duration"));
                    f.kind=attr(x,"itemType");labels(x,f);
                }else if(f!=null&&depth>0&&x.getDepth()==depth+1&&("Video".equals(x.getName())||"Metadata".equals(x.getName()))){
                    if(++children>1)throw new IOException("ambiguous_metadata");
                    String k=attr(x,"ratingKey");
                    if(k!=null&&f.key!=null&&!k.equals(f.key))throw new IOException("conflicting_key");
                    if(f.key==null)f.key=k;
                    f.kind=attr(x,"type");labels(x,f);
                    if(f.duration<0)f.duration=number(attr(x,"duration"));
                }
            }else if(e==XmlPullParser.END_TAG&&x.getDepth()==depth){depth=-1;}
        }
        if(!bound||videos!=1||f==null)throw new IOException("no_unique_video");
        f.at=SystemClock.elapsedRealtime();return f;
    }
    private static void labels(XmlPullParser x,Frame f){
        f.title=attr(x,"title");f.series=attr(x,"grandparentTitle");
        f.season=index(attr(x,"parentIndex"));f.episode=index(attr(x,"index"));
    }
    synchronized void observe(boolean eligible,long now){
        if(!eligible){if(!"inactive".equals(status)||busy){generation++;prior=null;verified=null;next=0;status="inactive";}return;}
        if(closed||busy||now<next)return;
        busy=true;next=now+3000;final long epoch=generation;
        executor.execute(()->{
            Frame f=null;String outcome="unavailable";
            try{f=poll();outcome=f.complete()?"awaiting_progress":"metadata_incomplete";}
            catch(java.net.ConnectException e){outcome="connection_refused";}
            catch(java.net.SocketTimeoutException e){outcome="timeout";}
            catch(IOException e){String m=e.getMessage();if(m!=null&&m.matches("(http_[0-9]{3}|identity_unavailable|no_unique_video|conflicting_key|ambiguous_metadata|response_limit|unsafe_xml)"))outcome=m;}
            catch(Exception ignored){}
            synchronized(this){
                busy=false;
                if(closed||epoch!=generation)return;
                if(f!=null&&f.complete()&&(advancing(prior,f)
                    ||verified!=null&&f.same(verified)&&"paused".equals(f.state)&&Math.abs(f.position-verified.position)<=5000)){
                    verified=f;status="verified";
                }else{verified=null;status=outcome;}
                prior=f!=null&&f.complete()?f:null;
                if(f==null)next=SystemClock.elapsedRealtime()+30000;
            }
            MediaListener.refreshCapture();
        });
    }
    boolean append(JSONObject s,long now){
        Frame f=verified;
        try{
            s.put("plex_companion_status",status);
            if(f==null||now<f.at||now-f.at>7000||!"idle".equals(s.optString("state"))||s.optInt("session_count")!=0)return false;
            s.put("app","Plex").put("package","com.plexapp.android").put("session_count",1)
                .put("title",f.title).put("content_type",f.kind).put("state",f.state)
                .put("position_ms",f.position).put("duration_ms",f.duration).put("remaining_ms",f.duration-f.position)
                .put("progress_pct",Math.round(1000.0*f.position/f.duration)/10.0).put("speed","playing".equals(f.state)?1:0)
                .put("metadata_source","Plex Companion (local)").put("playback_evidence","plex_companion_timeline");
            if("episode".equals(f.kind))s.put("episode_title",f.title).put("series_name",f.series).put("season_number",f.season).put("episode_number",f.episode);
            return true;
        }catch(Exception ignored){return false;}
    }
    public synchronized void close(){closed=true;generation++;verified=null;prior=null;executor.shutdownNow();}
}
