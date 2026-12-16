package uk.co.avocardo;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.text.Html;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

final class MetadataEnricher {
    private final SharedPreferences prefs;
    private final ExecutorService worker=IdleWorker.serial("avocardo-metadata");
    private final WeightedCache<String,Result> cache=new WeightedCache<>(32,4L*1024*1024,r->r.weight);
    private String config="";
    private int generation=0;
    private String pending="";
    private boolean closed=false;
    private long lastPrune=-1;
    // Piggyback expiry on existing captures. Never schedule a separate wakeup.
    synchronized void maintain(boolean enabled){
        if(!enabled){if(!config.isEmpty()||cache.size()>0){generation++;config="";cache.clear();}lastPrune=-1;return;}
        long now=android.os.SystemClock.elapsedRealtime();
        if(!MonitoringPolicy.due(now,lastPrune,60000L))return;
        lastPrune=now;
        long wall=System.currentTimeMillis();cache.removeIf(r->r.expires<=wall);
    }
    private static final Pattern SEASON=Pattern.compile("(?i)^season\\s+(\\d{1,3})$");
    private static final Pattern PLEX_ID=Pattern.compile("(?:^|/)library/metadata/([0-9]{1,12})(?=$|[/?#])");
    static final class Result {
        final JSONObject data; final byte[] art,showArt,seasonArt; final long expires,weight;
        Result(JSONObject data,byte[] art,long ttl){this(data,art,null,null,ttl);}
        Result(JSONObject data,byte[] art,byte[] showArt,byte[] seasonArt,long ttl){this.data=data;this.art=art;this.showArt=showArt;this.seasonArt=seasonArt;expires=System.currentTimeMillis()+ttl;weight=1024L+2L*data.toString().length()+(art==null?0:art.length)+(showArt==null?0:showArt.length)+(seasonArt==null?0:seasonArt.length);}
    }
    MetadataEnricher(Context c){prefs=SecureSettings.open(c);}
    synchronized void close(){closed=true;generation++;config="";pending="";cache.clear();worker.shutdownNow();}
    private static void put(JSONObject o,String k,Object v){try{o.put(k,v==null?JSONObject.NULL:v);}catch(Exception ignored){}}
    private static String str(JSONObject o,String k){return o==null||o.isNull(k)?"":o.optString(k,"").trim();}
    private static String norm(String s){return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
    private static boolean eq(String a,String b){return !norm(a).isEmpty()&&norm(a).equals(norm(b));}
    static String plexId(String raw){if(raw==null)return null; Matcher m=PLEX_ID.matcher(raw);return m.find()?m.group(1):null;}
    static boolean validPlexUrl(String s){try{URI u=new URI(s);return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null&&u.getQuery()==null&&u.getFragment()==null&&(u.getPath().isEmpty()||"/".equals(u.getPath()));}catch(Exception e){return false;}}
    static void normalizePlex(JSONObject s,String id){
        String title=str(s,"title"),series=str(s,"subtitle");if(series.isEmpty())series=str(s,"artist");
        Matcher m=SEASON.matcher(str(s,"album"));
        put(s,"metadata_source","Android media session");put(s,"metadata_status","local_only");
        if(id!=null)put(s,"plex_rating_key",id);
        if(m.matches()&&!series.isEmpty()&&!eq(series,title)){
            put(s,"content_type","episode");put(s,"series_name",series);put(s,"episode_title",title);put(s,"season_number",Integer.parseInt(m.group(1)));
        }else if(!title.isEmpty()&&series.isEmpty()&&str(s,"album").isEmpty()){
            put(s,"content_type","film_candidate");put(s,"film_title",title);
        }else put(s,"content_type","unknown");
    }
    static String[] providerCredentials(SharedPreferences prefs,boolean external,boolean plex){
        synchronized(prefs){
            return new String[]{external?prefs.getString("tmdb_token","").trim():"",
                plex?prefs.getString("plex_url","").trim():"",
                plex?prefs.getString("plex_token","").trim():""};
        }
    }
    static boolean mazeEnabled(SharedPreferences prefs){
        return ProviderConsent.enabled(prefs,"tvmaze_enabled",true)
            &&(!ProviderConsent.legacyProfile()||prefs.getBoolean("metadata_enabled",false));
    }
    byte[] enrich(JSONObject s,byte[] art,String id){return enrich(s,art,id,null);}
    synchronized byte[] enrich(JSONObject s,byte[] art,String id,byte[][] plexPosters){
        boolean vod="TiviMate".equals(str(s,"app"))&&"vod".equals(str(s,"tivimate_mode"));
        boolean localPlex="Plex".equals(str(s,"app"))&&"local_overlay_progress".equals(str(s,"playback_evidence"));
        boolean external=ProviderConsent.enabled(prefs,"metadata_enabled",false),maze=mazeEnabled(prefs),plex=ProviderConsent.enabled(prefs,"plex_enabled",false);
        boolean vodMetadata=prefs.getBoolean("tivimate_vod_metadata_enabled",true);
        if(localPlex&&(!ProviderConsent.enabled(prefs,"plex_reader_enabled",false)||!prefs.getBoolean("monitor_plex",true)||(!external&&!maze)))return art;
        if(vod){
            if((!external&&!maze)||!vodMetadata||!prefs.getBoolean("monitor_tivimate",true)){
                put(s,"metadata_status","vod_metadata_disabled");return art;
            }
            if(!"film_candidate".equals(str(s,"content_type"))&&!"episode_candidate".equals(str(s,"content_type")))return art;
        }
        if(!external&&!maze&&!plex){
            if(!config.isEmpty()){config="";generation++;cache.clear();}
            return art;
        }
        String[] credentials=providerCredentials(prefs,external,plex&&!vod);
        String tm=credentials[0],pu=credentials[1],pt=credentials[2];
        String cfg=external+"|"+maze+"|"+plex+"|"+vodMetadata+"|"+tm+"|"+pu+"|"+pt;
        if(!cfg.equals(config)){config=cfg;generation++;cache.clear();}
        // Keep the in-flight slot occupied across setting changes. Old results
        // are discarded by generation; no obsolete requests can accumulate.
        if(!external&&!maze&&!plex)return art;
        if(str(s,"title").isEmpty())return art;
        String key=(localPlex?"plex_overlay|":"")+str(s,"app")+"|"+str(s,"content_type")+"|"+str(s,"series_name")+"|"+str(s,"season_number")+"|"+str(s,"episode_number")+"|"+str(s,"title")+"|"+str(s,"release_year")+"|"+str(s,"series_year")+"|"+str(s,"series_country")+"|"+id+"|"+(s.optLong("duration_ms",0)/60000);
        Result r=cache.get(key);
        if(r!=null&&r.expires>System.currentTimeMillis()){
            for(Iterator<String> it=r.data.keys();it.hasNext();){String k=it.next();if(!r.data.isNull(k))put(s,k,r.data.opt(k));}
            if(art==null&&r.art!=null){art=r.art;put(s,"artwork_source",str(r.data,"metadata_source"));}
            if(plexPosters!=null&&"Plex server".equals(str(r.data,"metadata_source"))&&"episode".equals(str(r.data,"content_type"))){plexPosters[0]=r.showArt;plexPosters[1]=r.seasonArt;}
            return art;
        }
        put(s,"metadata_status","lookup_pending");
        if(!pending.isEmpty()||closed)return art;
        pending=key;int gen=generation;JSONObject input;
        try{input=new JSONObject(s.toString());}catch(Exception e){pending="";return art;}
        worker.execute(()->{
            Result result;
            try{
                synchronized(MetadataEnricher.this){if(closed||gen!=generation)throw new java.io.IOException("Lookup superseded");}
                if(!((SecureSettings)prefs).ready()||!prefs.getBoolean("monitor",true)||!prefs.getBoolean(vod?"monitor_tivimate":"monitor_plex",true))throw new java.io.IOException("Monitoring disabled");
                // Recheck the queued request against current settings before opening a connection.
                if(external!=ProviderConsent.enabled(prefs,"metadata_enabled",false)||plex!=ProviderConsent.enabled(prefs,"plex_enabled",false)
                    ||maze!=mazeEnabled(prefs)
                    ||!Arrays.equals(credentials,providerCredentials(prefs,external,plex&&!vod)))
                    throw new java.io.IOException("Provider configuration changed");
                if(vod&&((!ProviderConsent.enabled(prefs,"metadata_enabled",false)&&!mazeEnabled(prefs))||!prefs.getBoolean("tivimate_vod_metadata_enabled",true)||!ProviderConsent.enabled(prefs,"tivimate_reader_enabled",false)||!prefs.getBoolean("tivimate_vod_reader_enabled",true)))throw new java.io.IOException("VOD lookup disabled");
                if(localPlex&&!ProviderConsent.enabled(prefs,"plex_reader_enabled",false))throw new java.io.IOException("Plex reader disabled");
                result=localPlex?vodEpisode(input,external,maze,tm):lookup(input,vod?null:id,external,maze,tm,plex&&!vod,pu,pt,gen);
            }
            catch(Exception e){result=message("lookup_error",120000);}
            synchronized(MetadataEnricher.this){if(gen==generation&&!closed)cache.put(key,result);pending="";}
        });
        return art;
    }
    private static Result message(String status,long ttl){JSONObject o=new JSONObject();put(o,"metadata_status",status);return new Result(o,null,ttl);}
    private Result lookup(JSONObject s,String id,boolean external,boolean maze,String tm,boolean plex,String pu,String pt,int gen)throws Exception{
        if("TiviMate".equals(str(s,"app"))&&"episode_candidate".equals(str(s,"content_type")))return vodEpisode(s,external,maze,tm);
        boolean attempted=false,failed=false;
        if(plex&&id!=null&&validPlexUrl(pu)&&!pt.isEmpty()){
            attempted=true;try{Result r=plex(s,id,pu,pt,gen);if(r!=null)return r;}catch(Exception e){failed=true;}
        }
        if(external&&!tm.isEmpty()){
            attempted=true;try{Result r=tmdb(s,tm);if(r!=null)return r;}catch(Exception e){failed=true;}
        }
        if(maze&&"episode".equals(str(s,"content_type"))){
            attempted=true;try{Result r=tvmaze(s);if(r!=null)return r;}catch(Exception e){failed=true;}
        }
        return message(failed?"lookup_error":attempted?"no_unambiguous_match":"provider_or_id_required",120000);
    }
    private static byte[] request(String url,String header,String token,int limit)throws Exception{
        URL u=new URL(url);if(!"https".equalsIgnoreCase(u.getProtocol()))throw new IOException("HTTPS required");
        HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-store, no-cache");c.setConnectTimeout(5000);c.setReadTimeout(6000);c.setRequestProperty("Accept","application/json, image/*");c.setRequestProperty("User-Agent","AvoCARDo/0.2.0");
        if(header!=null)c.setRequestProperty(header,token);
        try{if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Lookup cancelled");if(out.size()+n>limit)throw new IOException("Response too large");out.write(b,0,n);}return out.toByteArray();}}finally{c.disconnect();}
    }
    private static String enc(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
    static JSONObject json(String url,String h,String t)throws Exception{return new JSONObject(new String(request(url,h,t,4*1024*1024),StandardCharsets.UTF_8));}
    private static JSONObject tm(String path,String token)throws Exception{
        boolean key=token.matches("[a-fA-F0-9]{32}");String url="https://api.themoviedb.org/3"+path+(path.contains("?")?"&":"?")+"language=en-GB"+(key?"&api_key="+enc(token):"");
        return json(url,key?null:"Authorization",key?null:"Bearer "+token);
    }
    private static JSONArray array(JSONObject o,String key){JSONArray a=o==null?null:o.optJSONArray(key);return a==null?new JSONArray():a;}
    private static JSONObject result(String source,String url){JSONObject o=new JSONObject();put(o,"metadata_source",source);put(o,"metadata_url",url);put(o,"metadata_status","matched");return o;}
    private static void copy(JSONObject out,String target,JSONObject from,String key){String v=str(from,key);if(!v.isEmpty())put(out,target,v);}
    private static void synopsis(JSONObject out,JSONObject from,String key){String v=str(from,key);if(!v.isEmpty())put(out,"synopsis",Html.fromHtml(v,Html.FROM_HTML_MODE_LEGACY).toString().trim());}
    private static String names(JSONArray list,String key,String filterKey,String filter,int limit){ArrayList<String> n=new ArrayList<>();for(int i=0;i<list.length()&&n.size()<limit;i++){JSONObject o=list.optJSONObject(i);if(o==null||(filterKey!=null&&!filter.equals(str(o,filterKey))))continue;String v=str(o,key);if(!v.isEmpty()&&!n.contains(v))n.add(v);}return String.join(", ",n);}
    private static void textIf(JSONObject o,String key,String val){if(!val.isEmpty())put(o,key,val);}
    private static void tmSeriesGenres(JSONObject out,int id,String token){
        try{JSONObject series=tm("/tv/"+id,token);if(series.optInt("id")==id)textIf(out,"genre",names(array(series,"genres"),"name",null,null,8));}catch(Exception ignored){}
    }
    private static void tmCredits(JSONObject out,JSONObject credits){if(credits==null)return;textIf(out,"director",names(array(credits,"crew"),"name","job","Director",5));textIf(out,"cast",names(array(credits,"cast"),"name",null,null,12));}
    static byte[] art(String url,String h,String token){
        if(url==null||url.isEmpty())return null;
        android.graphics.Bitmap decoded=null;
        try{
            byte[] bytes=request(url,h,token,4*1024*1024);
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
            if(opts.outWidth<=0||opts.outHeight<=0||opts.outWidth>10000||opts.outHeight>10000)return null;
            opts.inJustDecodeBounds=false;
            // Android decoders round inSampleSize down to a power of two.
            // Choose that power explicitly so neither decoded dimension exceeds 1280.
            int size=Math.max(opts.outWidth,opts.outHeight),sample=1;
            while((size+sample-1)/sample>1280)sample*=2;
            opts.inSampleSize=sample;
            decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
            return MediaListener.jpeg(decoded);
        }catch(Exception e){return null;}
        finally{if(decoded!=null&&!decoded.isRecycled())decoded.recycle();}
    }
    // History only uses public artwork already retained with the server report.
    // No credentials, redirects, arbitrary hosts, query strings or remote title searches.
    private static final Pattern HISTORY_POSTER=Pattern.compile("https://image\\.tmdb\\.org/t/p/(?:w[0-9]+|original)/[A-Za-z0-9._-]+|https://static\\.tvmaze\\.com/uploads/images/[A-Za-z0-9_./-]+\\.(?:jpg|jpeg|png)");
    static boolean validHistoryPoster(String url){
        return url!=null&&url.length()<=300&&!url.contains("..")&&HISTORY_POSTER.matcher(url).matches();
    }
    static int[] fittedSize(int width,int height,int limit){
        if(width<1||height<1||limit<1)throw new IllegalArgumentException("Invalid image dimensions");
        double scale=Math.min(1.0,limit/(double)Math.max(width,height));
        return new int[]{Math.max(1,(int)Math.round(width*scale)),Math.max(1,(int)Math.round(height*scale))};
    }
    static android.graphics.Bitmap historyPoster(String url){
        if((!validHistoryPoster(url)&&!SmartTubeDisplay.validThumbnail(url))||Thread.currentThread().isInterrupted())return null;
        android.graphics.Bitmap decoded=null;
        try{
            byte[] bytes=request(url,null,null,1024*1024);
            if(Thread.currentThread().isInterrupted())return null;
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
            if(opts.outWidth<1||opts.outHeight<1||opts.outWidth>10000||opts.outHeight>10000)return null;
            opts.inJustDecodeBounds=false;
            int size=Math.max(opts.outWidth,opts.outHeight),sample=1;
            while((size+sample-1)/sample>384)sample*=2;
            opts.inSampleSize=sample;
            decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
            if(decoded==null||Thread.currentThread().isInterrupted())return null;
            int[] fit=fittedSize(decoded.getWidth(),decoded.getHeight(),320);
            android.graphics.Bitmap result=android.graphics.Bitmap.createScaledBitmap(decoded,fit[0],fit[1],true);
            if(result==decoded)decoded=null;
            return result;
        }catch(Exception ignored){return null;}
        finally{if(decoded!=null&&!decoded.isRecycled())decoded.recycle();}
    }
    private static String imagePath(String path){return path.matches("/[A-Za-z0-9._-]+")?"https://image.tmdb.org/t/p/w500"+path:"";}
    private static Result finish(JSONObject o,String image,String header,String token){
        // Export only public, matched provider artwork. Never a Plex origin/token.
        if(header==null&&token==null&&image!=null&&(
            ("TMDB".equals(str(o,"metadata_source"))&&image.matches("https://image\\.tmdb\\.org/t/p/(?:w[0-9]+|original)/[A-Za-z0-9._-]+"))||
            ("TVmaze".equals(str(o,"metadata_source"))&&image.matches("https://static\\.tvmaze\\.com/uploads/images/[A-Za-z0-9_./-]+\\.(?:jpg|jpeg|png)"))))
            put(o,"poster_url",image);
        return new Result(o,art(image,header,token),6*60*60*1000L);
    }

    // Dedicated VOD episode matcher. Plex matching remains unchanged.
    private static Result vodEpisode(JSONObject s,boolean external,boolean maze,String token){
        boolean attempted=false,failed=false;
        if(external&&!token.isEmpty()){
            attempted=true;try{Result r=vodTmdbEpisode(s,token);if(r!=null)return r;}catch(Exception e){failed=true;}
        }
        if(maze){
            attempted=true;try{Result r=vodMazeEpisode(s);if(r!=null)return r;}catch(Exception e){failed=true;}
        }
        return message(failed?"lookup_error":attempted?"no_unambiguous_match":"provider_or_id_required",120000);
    }
    private static boolean episodeRuntime(JSONObject s,JSONObject ep){
        int runtime=ep.optInt("runtime",0);double observed=s.optLong("duration_ms",0)/60000.0;
        return observed>0&&(runtime<=0||Math.abs(runtime-observed)<=12);
    }
    private static boolean vodEpisodeTitle(JSONObject s,JSONObject ep){
        String title=str(s,"episode_title");
        return !title.isEmpty()&&eq(title,str(ep,"name"));
    }
    private static boolean seriesYear(JSONObject s,JSONObject show,String key){
        int year=s.optInt("series_year",0);
        return year==0||str(show,key).startsWith(year+"-");
    }
    private static boolean tmdbCountry(JSONObject s,JSONObject show){
        String country=str(s,"series_country");if(country.isEmpty())return true;
        JSONArray countries=array(show,"origin_country");
        for(int i=0;i<countries.length();i++)if(country.equalsIgnoreCase(countries.optString(i)))return true;
        return false;
    }
    private static Result vodTmdbEpisode(JSONObject s,String token)throws Exception{
        String series=str(s,"series_name");
        int season=s.optInt("season_number",-1),number=s.optInt("episode_number",-1),year=s.optInt("series_year",0);
        if(series.isEmpty()||season<0||number<1||str(s,"episode_title").isEmpty())return null;
        JSONArray hits=array(tm("/search/tv?query="+enc(series)+(year>0?"&first_air_date_year="+year:""),token),"results");
        JSONObject found=null,show=null;int foundId=0,queried=0;HashSet<Integer> seen=new HashSet<>();
        for(int i=0;i<hits.length();i++){
            JSONObject h=hits.optJSONObject(i);
            if(h==null||(!eq(series,str(h,"name"))&&!eq(series,str(h,"original_name")))||!seriesYear(s,h,"first_air_date")||!tmdbCountry(s,h))continue;
            int sid=h.optInt("id");if(sid<=0||!seen.add(sid))continue;
            if(++queried>5)return null;
            JSONObject seasonData=tm("/tv/"+sid+"/season/"+season,token);
            JSONArray episodes=array(seasonData,"episodes");
            for(int j=0;j<episodes.length();j++){
                JSONObject ep=episodes.optJSONObject(j);
                if(ep==null||ep.optInt("season_number",-1)!=season||ep.optInt("episode_number",-1)!=number||!vodEpisodeTitle(s,ep)||!episodeRuntime(s,ep))continue;
                if(found!=null)return null;found=ep;foundId=sid;show=h;
            }
        }
        if(found==null)return null;
        JSONObject detail=tm("/tv/"+foundId+"/season/"+season+"/episode/"+number+"?append_to_response=credits",token);
        if(detail.optInt("season_number",-1)!=season||detail.optInt("episode_number",-1)!=number||!vodEpisodeTitle(s,detail)||!episodeRuntime(s,detail))return null;
        JSONObject out=result("TMDB","https://www.themoviedb.org/tv/"+foundId+"/season/"+season+"/episode/"+number);
        put(out,"content_type","episode");put(out,"match_confidence","exact series + season + episode number + episode title; year/country when supplied");
        put(out,"tmdb_id",foundId);tmSeriesGenres(out,foundId,token);copy(out,"episode_title",detail,"name");synopsis(out,detail,"overview");copy(out,"release_date",detail,"air_date");
        if(detail.optDouble("vote_average",0)>0)put(out,"rating",detail.optDouble("vote_average"));
        tmCredits(out,detail.optJSONObject("credits"));
        String image=imagePath(str(detail,"still_path"));if(image.isEmpty())image=imagePath(str(show,"poster_path"));
        return finish(out,image,null,null);
    }
    private static boolean mazeCountry(JSONObject s,JSONObject show){
        String country=str(s,"series_country");if(country.isEmpty())return true;
        for(String key:new String[]{"network","webChannel"}){
            JSONObject network=show.optJSONObject(key);if(network==null)continue;
            if(country.equalsIgnoreCase(str(network.optJSONObject("country"),"code")))return true;
        }
        return false;
    }
    private static Result vodMazeEpisode(JSONObject s)throws Exception{
        String series=str(s,"series_name");int season=s.optInt("season_number",-1),number=s.optInt("episode_number",-1);
        if(series.isEmpty()||season<0||number<1||str(s,"episode_title").isEmpty())return null;
        JSONArray hits=mazeArray("/search/shows?q="+enc(series));JSONObject found=null,show=null;
        HashSet<Integer> seen=new HashSet<>();int queried=0;
        for(int i=0;i<hits.length();i++){
            JSONObject item=hits.optJSONObject(i),h=item==null?null:item.optJSONObject("show");
            if(h==null||!eq(series,str(h,"name"))||!seriesYear(s,h,"premiered")||!mazeCountry(s,h))continue;
            int sid=h.optInt("id");if(sid<=0||!seen.add(sid))continue;if(++queried>5)return null;
            JSONArray eps=mazeArray("/shows/"+sid+"/episodes?specials=1");
            for(int j=0;j<eps.length();j++){
                JSONObject ep=eps.optJSONObject(j);
                if(ep==null||ep.optInt("season",-1)!=season||ep.optInt("number",-1)!=number||!vodEpisodeTitle(s,ep)||!episodeRuntime(s,ep))continue;
                if(found!=null)return null;found=ep;show=h;
            }
        }
        if(found==null)return null;
        JSONObject out=result("TVmaze","https://www.tvmaze.com/episodes/"+found.optInt("id"));
        put(out,"content_type","episode");put(out,"match_confidence","exact series + season + episode number + episode title; year/country when supplied");
        put(out,"tvmaze_id",show.optInt("id"));put(out,"metadata_license","CC BY-SA");copy(out,"episode_title",found,"name");
        synopsis(out,found,"summary");copy(out,"release_date",found,"airdate");
        JSONArray genres=array(show,"genres");ArrayList<String> g=new ArrayList<>();for(int i=0;i<genres.length();i++)g.add(genres.optString(i));textIf(out,"genre",String.join(", ",g));
        JSONObject rating=found.optJSONObject("rating");if(rating!=null&&rating.optDouble("average",0)>0)put(out,"rating",rating.optDouble("average"));
        JSONObject img=found.optJSONObject("image");if(img==null)img=show.optJSONObject("image");String url=str(img,"medium");if(!url.startsWith("https://static.tvmaze.com/"))url="";
        return finish(out,url,null,null);
    }

    private static Result tmdb(JSONObject s,String token)throws Exception{
        String type=str(s,"content_type"),title=str(s,"title");
        if("episode".equals(type)){
            String series=str(s,"series_name");int season=s.optInt("season_number",-1);if(season<0)return null;
            JSONArray hits=array(tm("/search/tv?query="+enc(series),token),"results");
            JSONObject found=null;int foundId=0;
            int queried=0;
            for(int i=0;i<hits.length();i++){JSONObject h=hits.optJSONObject(i);if(h==null||!eq(series,str(h,"name"))&&!eq(series,str(h,"original_name")))continue;if(++queried>5)return null;int sid=h.optInt("id");if(sid<=0)continue;
                JSONObject seasonData;try{seasonData=tm("/tv/"+sid+"/season/"+season,token);}catch(Exception e){throw e;}
                JSONArray episodes=array(seasonData,"episodes");for(int j=0;j<episodes.length();j++){JSONObject ep=episodes.optJSONObject(j);if(ep!=null&&eq(title,str(ep,"name"))){if(found!=null)return null;found=ep;foundId=sid;}}
            }
            if(found==null||found.optInt("episode_number",-1)<0)return null;
            int episode=found.optInt("episode_number");JSONObject detail=tm("/tv/"+foundId+"/season/"+season+"/episode/"+episode+"?append_to_response=credits",token);
            JSONObject out=result("TMDB","https://www.themoviedb.org/tv/"+foundId+"/season/"+season+"/episode/"+episode);
            put(out,"match_confidence","exact series + season + episode title");put(out,"tmdb_id",foundId);tmSeriesGenres(out,foundId,token);put(out,"episode_number",episode);synopsis(out,detail,"overview");copy(out,"release_date",detail,"air_date");if(detail.optDouble("vote_average",0)>0)put(out,"rating",detail.optDouble("vote_average"));tmCredits(out,detail.optJSONObject("credits"));
            return finish(out,imagePath(str(detail,"still_path")),null,null);
        }
        if(!"film_candidate".equals(type))return null;
        boolean vod="TiviMate".equals(str(s,"app"))&&"vod".equals(str(s,"tivimate_mode"));
        int year=s.optInt("release_year",0);
        if(vod&&(year<1900||year>2099))return null;
        JSONObject match=null;
        if(vod){
            match=VodFilmMatcher.select(title,year,s.optLong("duration_ms",0),new VodFilmMatcher.Provider<JSONObject>(){
                public java.util.List<VodFilmMatcher.Hit> search(String q,int y)throws Exception{
                    JSONObject response=tm("/search/movie?include_adult=false&query="+enc(q)+"&year="+y,token);
                    if(response.optInt("total_pages",-1)<0||response.optInt("total_pages",-1)>1)return null;
                    JSONArray hits=response.optJSONArray("results");
                    if(hits==null)return null;
                    java.util.List<VodFilmMatcher.Hit> result=new java.util.ArrayList<>();
                    for(int i=0;i<hits.length();i++){
                        JSONObject h=hits.optJSONObject(i);
                        if(h==null)return null;
                        result.add(new VodFilmMatcher.Hit(h.optInt("id"),str(h,"title"),str(h,"original_title")));
                    }
                    return result;
                }
                public VodFilmMatcher.Detail<JSONObject> detail(int id)throws Exception{
                    JSONObject d=tm("/movie/"+id+"?append_to_response=credits",token);
                    return new VodFilmMatcher.Detail<>(new VodFilmMatcher.Hit(d.optInt("id"),str(d,"title"),str(d,"original_title")),str(d,"release_date"),d.optInt("runtime",0),d);
                }
            });
        }else{
        JSONArray hits=array(tm("/search/movie?include_adult=false&query="+enc(title),token),"results");
        int queried=0;double mins=s.optLong("duration_ms",0)/60000.0;
        for(int i=0;i<hits.length();i++){JSONObject h=hits.optJSONObject(i);if(h==null||!eq(title,str(h,"title"))&&!eq(title,str(h,"original_title")))continue;if(++queried>5)return null;int mid=h.optInt("id");if(mid<=0)continue;
            JSONObject d=tm("/movie/"+mid+"?append_to_response=credits",token);
            int runtime=d.optInt("runtime",0);if(mins<=0||runtime<=0||Math.abs(runtime-mins)>12)continue;if(match!=null)return null;match=d;
        }
        }
        if(match==null)return null;int mid=match.optInt("id");JSONObject out=result("TMDB","https://www.themoviedb.org/movie/"+mid);put(out,"match_confidence",vod?"exact title + release year + runtime within 12 minutes":"exact title + runtime within 12 minutes");put(out,"content_type","film");put(out,"tmdb_id",mid);synopsis(out,match,"overview");copy(out,"release_date",match,"release_date");textIf(out,"genre",names(array(match,"genres"),"name",null,null,8));if(match.optDouble("vote_average",0)>0)put(out,"rating",match.optDouble("vote_average"));tmCredits(out,match.optJSONObject("credits"));return finish(out,imagePath(str(match,"poster_path")),null,null);
    }
    private static JSONArray mazeArray(String path)throws Exception{return new JSONArray(new String(request("https://api.tvmaze.com"+path,null,null,4*1024*1024),StandardCharsets.UTF_8));}
    private static Result tvmaze(JSONObject s)throws Exception{
        String series=str(s,"series_name"),title=str(s,"title");int season=s.optInt("season_number",-1);if(season<0)return null;
        JSONArray hits=mazeArray("/search/shows?q="+enc(series));JSONObject found=null,show=null;int queried=0;
        for(int i=0;i<hits.length();i++){JSONObject item=hits.optJSONObject(i),h=item==null?null:item.optJSONObject("show");if(h==null||!eq(series,str(h,"name")))continue;if(++queried>5)return null;int sid=h.optInt("id");if(sid<=0)continue;JSONArray eps=mazeArray("/shows/"+sid+"/episodes?specials=1");
            for(int j=0;j<eps.length();j++){JSONObject ep=eps.optJSONObject(j);if(ep!=null&&ep.optInt("season",-1)==season&&!ep.isNull("number")&&eq(title,str(ep,"name"))){if(found!=null)return null;found=ep;show=h;}}
        }
        if(found==null)return null;int eid=found.optInt("id");JSONObject out=result("TVmaze","https://www.tvmaze.com/episodes/"+eid);put(out,"match_confidence","exact series + season + episode title");put(out,"episode_number",found.optInt("number"));put(out,"tvmaze_id",show.optInt("id"));put(out,"metadata_license","CC BY-SA");synopsis(out,found,"summary");copy(out,"release_date",found,"airdate");JSONArray genres=array(show,"genres");ArrayList<String> g=new ArrayList<>();for(int i=0;i<genres.length();i++)g.add(genres.optString(i));textIf(out,"genre",String.join(", ",g));JSONObject rating=found.optJSONObject("rating");if(rating!=null&&rating.optDouble("average",0)>0)put(out,"rating",rating.optDouble("average"));JSONObject img=found.optJSONObject("image");if(img==null)img=show.optJSONObject("image");String url=str(img,"medium");if(!url.startsWith("https://static.tvmaze.com/"))url="";return finish(out,url,null,null);
    }
    // Reuse bounded, credential-generation-scoped artwork entries across episodes.
    // The existing weighted cache accounts for all retained image bytes.
    private byte[] plexPoster(String root,String token,String path,int gen){
        if(!validPlexThumb(path))return null;
        String key="plex-poster|"+path;
        synchronized(this){if(closed||gen!=generation)return null;Result cached=cache.get(key);if(cached!=null&&cached.expires>System.currentTimeMillis())return cached.art;}
        byte[] image=art(root+path,"X-Plex-Token",token);
        synchronized(this){if(closed||gen!=generation)return null;cache.put(key,new Result(new JSONObject(),image,image==null?120000:6*60*60*1000L));}
        return image;
    }
    static boolean validPlexThumb(String path){return path!=null&&path.matches("/library/metadata/[0-9]+/(thumb|art)(/[0-9]+)?");}
    private Result plex(JSONObject s,String id,String origin,String token,int gen)throws Exception{
        String root=origin.replaceAll("/+$","");JSONObject box=json(root+"/library/metadata/"+id,"X-Plex-Token",token).optJSONObject("MediaContainer");
        JSONObject d=array(box,"Metadata").optJSONObject(0);if(d==null||!id.equals(str(d,"ratingKey"))||!eq(str(s,"title"),str(d,"title")))return null;
        String type=str(d,"type");if("episode".equals(type)){if(!eq(str(s,"series_name"),str(d,"grandparentTitle"))||s.optInt("season_number",-1)!=d.optInt("parentIndex",-2))return null;}else if(!"movie".equals(type)||"episode".equals(str(s,"content_type")))return null;
        JSONObject out=result("Plex server","");out.remove("metadata_url");put(out,"match_confidence","matching server rating key and title");put(out,"content_type","episode".equals(type)?"episode":"film");if("episode".equals(type)&&!d.isNull("index"))put(out,"episode_number",d.optInt("index"));copy(out,"release_date",d,"originallyAvailableAt");synopsis(out,d,"summary");textIf(out,"director",names(array(d,"Director"),"tag",null,null,5));textIf(out,"cast",names(array(d,"Role"),"tag",null,null,12));String genre=names(array(d,"Genre"),"tag",null,null,8);
        if(genre.isEmpty()&&"episode".equals(type)){
            String showId=str(d,"grandparentRatingKey");
            if(showId.matches("[0-9]{1,16}"))try{
                JSONObject showBox=json(root+"/library/metadata/"+showId,"X-Plex-Token",token).optJSONObject("MediaContainer");
                JSONObject show=array(showBox,"Metadata").optJSONObject(0);
                if(show!=null&&showId.equals(str(show,"ratingKey"))&&"show".equals(str(show,"type"))&&eq(str(s,"series_name"),str(show,"title")))genre=names(array(show,"Genre"),"tag",null,null,8);
            }catch(Exception ignored){}
        }
        textIf(out,"genre",genre);if(d.optDouble("rating",0)>0)put(out,"rating",d.optDouble("rating"));String thumb=str(d,"thumb");String url=validPlexThumb(thumb)?root+thumb:"";
        byte[] episodeArt=art(url,"X-Plex-Token",token),showArt=null,seasonArt=null;
        if("episode".equals(type)){
            showArt=plexPoster(root,token,str(d,"grandparentThumb"),gen);
            seasonArt=plexPoster(root,token,str(d,"parentThumb"),gen);
        }
        return new Result(out,episodeArt,showArt,seasonArt,6*60*60*1000L);
    }
}
