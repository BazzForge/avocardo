package uk.co.avocardo;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import android.util.Xml;
import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.net.URI;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/** Local XMLTV guide with explicitly configured remote refresh. Never fetches logo images. */
final class TivimateGuide {
    private static final long LIMIT=32L*1024*1024, DOWNLOAD_LIMIT=128L*1024*1024;
    private static final int MAX_XML_ENTRIES=1000000;
    private static final int MAX_CHANNELS=10000, MAX_PROGRAMMES=100000;
    private static final long HOUR=3600000L, MAX_AGE=48*HOUR;
    private static final ExecutorService IO=IdleWorker.serial("avocardo-epg-guide");
    private static final int MAX_GUIDES=4;
    private static volatile Map<Integer,Index> indexes=Collections.emptyMap();
    private static volatile boolean loadRequested=false;
    private static volatile String status="no_guide";
    private static final Pattern TIME=Pattern.compile("^\\d{14} [+-]\\d{4}$");
    private static final DateTimeFormatter FORMAT=DateTimeFormatter.ofPattern("uuuuMMddHHmmss xx",Locale.ROOT).withResolverStyle(java.time.format.ResolverStyle.STRICT);

    // Fixed diagnostic codes only: never publish exception messages, response bodies or URLs.
    private static final class GuideFailure extends IOException {
        final String code;
        GuideFailure(String code){super(code);this.code=code;}
    }
    private static String failureCode(Throwable error,String phase){
        Throwable t=error;
        for(int i=0;t!=null&&i<8;i++,t=t.getCause()){
            if(t instanceof GuideFailure)return ((GuideFailure)t).code;
            if(t instanceof javax.net.ssl.SSLException)return "tls_failed";
            if(t instanceof java.net.UnknownHostException)return "dns_failed";
            if(t instanceof java.net.ConnectException)return "connection_failed";
            if(t instanceof java.net.SocketTimeoutException)return phase.equals("connect")?"connection_timeout":"download_timeout";
            if(t instanceof java.util.zip.ZipException)return "invalid_gzip";
            if(t instanceof java.io.EOFException)return "truncated_response";
            if(t instanceof SecurityException)return "network_or_storage_permission_denied";
            if(t.getCause()==t)break;
        }
        if(error instanceof org.xmlpull.v1.XmlPullParserException)return "malformed_xml";
        if(error instanceof org.json.JSONException)return "invalid_guide_index";
        if(error instanceof IOException)return phase.equals("store")?"guide_storage_failed":phase.equals("parse")?"guide_read_failed":"connection_io_failed";
        return phase.equals("store")?"guide_index_failed":phase.equals("parse")?"guide_parser_failed":"network_request_failed";
    }
    private static class Bounded extends FilterInputStream {
        long total;final long limit;Runnable onRead;
        Bounded(InputStream in){this(in,LIMIT);}
        Bounded(InputStream in,long limit){super(in);this.limit=limit;}
        private void count(int n)throws IOException{if(n>0){if((total+=n)>limit)throw new GuideFailure("guide_byte_limit_exceeded");if(onRead!=null)onRead.run();}}
        @Override public int read()throws IOException{int n=super.read();count(n<0?0:1);return n;}
        @Override public int read(byte[] b,int o,int n)throws IOException{int got=super.read(b,o,n);count(got);return got;}
        @Override public long skip(long n)throws IOException{long got=super.skip(n);if(got>0&&(total+=got)>limit)throw new GuideFailure("guide_byte_limit_exceeded");return got;}
    }
    private static final class ImportStats {
        long started=android.os.SystemClock.elapsedRealtime();
        int channelsSeen,programmesSeen,channelsRetained,programmesRetained,descriptions,logos,channelsWithProgrammes,channelsWithCurrent;
        int duplicateChannels,conflictingChannelIds,reconciledChannelAliases,duplicateProgrammes,unlinkedProgrammes;
        long expectedBytes=-1,lastProgress=0;
        String phase="Connecting";
        java.util.function.Consumer<JSONObject> progress;
        void report(boolean force){long t=android.os.SystemClock.elapsedRealtime();if(progress!=null&&(force||t-lastProgress>=500)){lastProgress=t;progress.accept(json());}}
        long earliest=Long.MAX_VALUE,latest=0,storedBytes;
        Bounded received,expanded;
        JSONObject json(){
            JSONObject j=new JSONObject();
            try{
                j.put("received_bytes",received==null?0:received.total).put("expanded_bytes",expanded==null?0:expanded.total)
                    .put("channels_read",channelsSeen).put("programmes_read",programmesSeen)
                    .put("channels_retained",channelsRetained).put("programmes_retained",programmesRetained)
                    .put("descriptions",descriptions).put("logo_links",logos).put("channels_with_programmes",channelsWithProgrammes).put("channels_with_current_programme",channelsWithCurrent)
                    .put("stored_bytes",storedBytes).put("elapsed_ms",Math.max(0,android.os.SystemClock.elapsedRealtime()-started))
                    .put("phase",phase).put("expected_bytes",expectedBytes).put("duplicate_channels",duplicateChannels).put("conflicting_channel_ids",conflictingChannelIds).put("reconciled_channel_alias_records",reconciledChannelAliases).put("duplicate_programmes",duplicateProgrammes).put("unlinked_programmes",unlinkedProgrammes);
                if(earliest!=Long.MAX_VALUE)j.put("coverage_from",earliest);
                if(latest>0)j.put("coverage_to",latest);
            }catch(Exception ignored){}
            return j;
        }
        void countIndex(Index index){
            channelsRetained=index.channels.size();programmesRetained=0;descriptions=logos=channelsWithCurrent=0;
            channelsWithProgrammes=index.programmes.size();earliest=Long.MAX_VALUE;latest=0;storedBytes=index.storedBytes;
            long now=System.currentTimeMillis();
            for(JSONObject c:index.channels.values())if(!c.optString("logo","").isEmpty())logos++;
            for(List<JSONObject> list:index.programmes.values()){
                boolean current=false;
                for(JSONObject p:list){
                    programmesRetained++;
                    if(!p.optString("desc","").isEmpty())descriptions++;
                    long start=p.optLong("start"),end=p.optLong("stop");
                    earliest=Math.min(earliest,start);latest=Math.max(latest,end);
                    if(start<=now&&now<end)current=true;
                }
                if(current)channelsWithCurrent++;
            }
        }
    }
    static String statsText(JSONObject j,boolean success){
        if(j==null||j.length()==0)return "No download statistics yet.";
        StringBuilder text=new StringBuilder();
        text.append("\nData received: ").append(mib(j.optLong("received_bytes"))).append("\nExpanded XML read: ").append(mib(j.optLong("expanded_bytes")))
            .append("\nChannels read: ").append(number(j.optLong("channels_read"))).append("\nProgramme entries read: ").append(number(j.optLong("programmes_read")));
        text.append("\nDuplicate channel records: ").append(number(j.optLong("duplicate_channels"))).append("\nConflicting channel IDs excluded: ").append(number(j.optLong("conflicting_channel_ids"))).append("\nDuplicate programmes removed: ").append(number(j.optLong("duplicate_programmes"))).append("\nUnlinked programme records excluded: ").append(number(j.optLong("unlinked_programmes")));
        if(success){
            text.append("\nEquivalent channel aliases recovered: ").append(number(j.optLong("reconciled_channel_alias_records")));
            text.append("\nChannels saved: ").append(number(j.optLong("channels_retained")))
                .append("\nProgrammes saved: ").append(number(j.optLong("programmes_retained")))
                .append("\nChannels with listings: ").append(number(j.optLong("channels_with_programmes")))
                .append("\nChannels with current programme: ").append(number(j.optLong("channels_with_current_programme")))
                .append("\nProgramme descriptions: ").append(number(j.optLong("descriptions")))
                .append("\nEligible HTTPS logo links: ").append(number(j.optLong("logo_links")))
                .append("\nLocal index size: ").append(mib(j.optLong("stored_bytes")));
            if(j.has("coverage_from")&&j.has("coverage_to"))text.append("\nListing span (UTC; gaps possible): ").append(Instant.ofEpochMilli(j.optLong("coverage_from"))).append(" to ").append(Instant.ofEpochMilli(j.optLong("coverage_to")));
        }else text.append("\nImport incomplete; previously saved guide unchanged.");
        text.append("\nElapsed: ").append(String.format(Locale.ROOT,"%.1f s",j.optLong("elapsed_ms")/1000.0));
        return text.toString();
    }
    private static String mib(long n){return String.format(Locale.ROOT,"%.2f MiB",n/1048576.0);}
    private static String number(long n){return String.format(Locale.UK,"%,d",n);}
    private static AtomicFile file(Context c,int slot){
        if(slot<1||slot>MAX_GUIDES)throw new IllegalArgumentException("Guide slot");
        return new AtomicFile(new File(c.getFilesDir(),slot==1?"tivimate-guide.json":"tivimate-guide-"+slot+".json"));
    }
    private static Map<String,String> countryAliases(){
        Map<String,String> out=new HashMap<>();
        for(String code:Locale.getISOCountries()){
            out.put(code,code);
            try{String iso3=new Locale("",code).getISO3Country();if(!iso3.isEmpty())out.put(iso3,code);}catch(MissingResourceException ignored){}
        }
        out.put("UK","GB");out.put("USA","US");out.put("U.S.A.","US");out.put("U.S.","US");out.put("U.K.","GB");
        out.put("UNITED STATES","US");out.put("UNITED STATES OF AMERICA","US");
        out.put("UNITED KINGDOM","GB");out.put("GREAT BRITAIN","GB");
        return Collections.unmodifiableMap(out);
    }
    private static final Map<String,String> COUNTRY_ALIASES=countryAliases();
    static String country(String s){
        if(s==null)return "";
        String found=COUNTRY_ALIASES.get(s.trim().toUpperCase(Locale.ROOT));
        return found==null?"":found;
    }
    static String[] splitCountry(String s){
        java.util.regex.Matcher m=Pattern.compile("^([A-Za-z.][A-Za-z. ]{1,30}?)\\s*[-–—:]\\s*(.+)$").matcher(s);
        if(m.matches()){
            String tag=country(m.group(1));
            if(!tag.isEmpty())return new String[]{tag,m.group(2).trim()};
        }
        return new String[]{"",s};
    }
    static String canonical(String s){
        String v=norm(splitCountry(s)[1]).replaceAll("(?:\\s+|\\s*\\(\\s*)(?:uhd|fhd|hd|sd|4k|8k|hevc|h265|h264|1080p|720p)\\)?$","").trim();
        v=v.replaceAll("\\s+"," ");
        if(v.matches("bbc\\s*(?:one|1)"))return "bbc one";
        if(v.matches("bbc\\s*(?:two|2)"))return "bbc two";
        if(v.matches("bbc\\s*(?:three|3)"))return "bbc three";
        if(v.matches("bbc\\s*(?:four|4)"))return "bbc four";
        return v;
    }
    private static String idCountry(String id){
        java.util.regex.Matcher m=Pattern.compile("\\.([A-Za-z]{2,3})$").matcher(id);
        return m.find()?country(m.group(1)):"";
    }
    private static String norm(String s){return s==null?"":s.trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);}
    private static String clean(String s,int max){
        if(s==null)return "";
        s=s.replaceAll("[\\r\\n\\t]+"," ").trim();
        if(s.length()>max||s.matches("(?is).*(https?://|rtsp://|://|www\\.|@|password|username|credential|token|api.?key|authorization|bearer\\s).*")||s.matches(".*[\\p{Cntrl}].*"))return "";
        return s;
    }
    private static long time(String s){
        if(s==null||!TIME.matcher(s).matches())return -1;
        try{return OffsetDateTime.parse(s,FORMAT).toInstant().toEpochMilli();}catch(Exception e){return -1;}
    }
    static boolean validHost(String s){
        return s!=null&&s.length()<=180&&s.matches("(?i)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}")&&!s.toLowerCase(Locale.ROOT).matches(".*\\.(local|lan|internal|localhost|test|invalid|example)$");
    }
    static String logo(String s){
        if(s==null||s.length()>400)return "";
        try{
            URI u=new URI(s);String p=u.getRawPath();
            if(!"https".equalsIgnoreCase(u.getScheme())||!validHost(u.getHost())||u.getUserInfo()!=null||u.getPort()!=-1||u.getRawQuery()!=null||u.getRawFragment()!=null||p==null||!p.matches("/[A-Za-z0-9_./-]+")||p.contains("..")||p.matches("(?i).*(token|password|credential|secret|/auth/|api.?key).*")||!p.matches("(?i).*\\.(png|jpg|jpeg|webp|gif|svg)$"))return "";
            return u.toASCIIString();
        }catch(Exception e){return "";}
    }
    private static final class Index {
        final long imported;
        final String country;
        final int programmeCount;
        final long storedBytes;
        final Map<String,JSONObject> channels=new HashMap<>();
        final Map<String,Set<String>> names=new HashMap<>(),canonicalNames=new HashMap<>(),idNames=new HashMap<>(),worldNames=new HashMap<>();
        final Map<String,List<JSONObject>> programmes=new HashMap<>();
        Index(JSONObject json,long storedBytes)throws Exception{
            this.storedBytes=storedBytes;
            country=TivimateGuide.country(json.optString("country",""));
            imported=json.getLong("imported");
            JSONArray cs=json.getJSONArray("channels"),ps=json.getJSONArray("programmes");
            programmeCount=ps.length();
            if(cs.length()>MAX_CHANNELS||ps.length()>MAX_PROGRAMMES)throw new GuideFailure("guide_record_limit_exceeded");
            for(int i=0;i<cs.length();i++){
                JSONObject c=cs.getJSONObject(i);String id=c.getString("id");
                if(channels.put(id,c)!=null)throw new GuideFailure("duplicate_channel_id");
                String idRegion=idCountry(id);
                if(!idRegion.isEmpty()&&(country.isEmpty()||country.equals(idRegion))){
                    String stem=id.substring(0,id.lastIndexOf('.'));
                    String key=canonical(stem).replaceAll("[^\\p{L}\\p{N}]","");
                    if(!key.isEmpty())idNames.computeIfAbsent(idRegion+"|"+key,k->new HashSet<>()).add(id);
                }
                JSONArray ds=c.getJSONArray("names");
                for(int j=0;j<ds.length();j++){
                    String display=ds.getString(j);
                    names.computeIfAbsent(norm(display),k->new HashSet<>()).add(id);
                    String world=canonical(display);
                    if(!world.isEmpty())worldNames.computeIfAbsent(world,k->new HashSet<>()).add(id);
                    String prefix=splitCountry(display)[0],suffix=idCountry(id);
                    Set<String> regions=new HashSet<>();
                    if(!country.isEmpty())regions.add(country);
                    if(!prefix.isEmpty())regions.add(prefix);
                    if(!suffix.isEmpty())regions.add(suffix);
                    if(regions.size()==1)canonicalNames.computeIfAbsent(regions.iterator().next()+"|"+canonical(display),k->new HashSet<>()).add(id);
                }
            }
            for(int i=0;i<ps.length();i++){
                JSONObject p=ps.getJSONObject(i);String id=p.getString("channel");
                if(channels.containsKey(id))programmes.computeIfAbsent(id,k->new ArrayList<>()).add(p);
            }
        }
    }
    private static void validateTotals(Map<Integer,Index> values)throws IOException{
        long bytes=0;int channels=0,programmes=0;
        for(Index v:values.values()){bytes+=v.storedBytes;channels+=v.channels.size();programmes+=v.programmeCount;}
        if(bytes>LIMIT||channels>MAX_CHANNELS||programmes>MAX_PROGRAMMES)throw new GuideFailure("combined_guide_limit_exceeded");
    }
    private static void publish(Map<Integer,Index> values){indexes=Collections.unmodifiableMap(new LinkedHashMap<>(values));status=values.isEmpty()?"no_guide":"guide_loaded";}
    static void ensureLoaded(Context c){
        if(loadRequested)return;
        synchronized(TivimateGuide.class){
            if(loadRequested)return;
            loadRequested=true;Context app=c.getApplicationContext();
            status="guide_loading";
            IO.execute(()->{
                Map<Integer,Index> loaded=new LinkedHashMap<>();boolean problem=false;
                for(int slot=1;slot<=MAX_GUIDES;slot++){
                    AtomicFile f=file(app,slot);
                    if(!f.getBaseFile().exists()&&!new File(f.getBaseFile().getPath()+".bak").exists())continue;
                    try(InputStream in=new Bounded(f.openRead());ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                        byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)bytes.write(b,0,n);
                        Index candidate=new Index(new JSONObject(new String(bytes.toByteArray(),java.nio.charset.StandardCharsets.UTF_8)),bytes.size());
                        loaded.put(slot,candidate);
                        try{validateTotals(loaded);}catch(IOException e){loaded.remove(slot);throw e;}
                    }catch(Exception e){problem=true;}
                }
                publish(loaded);if(problem)status=loaded.isEmpty()?"guide_unreadable":"guide_partially_loaded";
            });
        }
    }
    static void importFile(Context c,android.net.Uri uri,int slot,String region,java.util.function.Consumer<String> result){
        Context app=c.getApplicationContext();ensureLoaded(app);
        IO.execute(()->{
            ImportStats stats=new ImportStats();
            try(InputStream selected=app.getContentResolver().openInputStream(uri)){
                if(slot<1||slot>MAX_GUIDES||selected==null)throw new IOException("Cannot open guide");
                stats.received=new Bounded(selected,DOWNLOAD_LIMIT);
                PushbackInputStream peek=new PushbackInputStream(stats.received,2);
                byte[] first=new byte[2];int n=peek.read(first);if(n>0)peek.unread(first,0,n);
                InputStream payload=n==2&&(first[0]&255)==0x1f&&(first[1]&255)==0x8b?new GZIPInputStream(peek):peek;
                JSONObject parsed;
                stats.expanded=new Bounded(payload,DOWNLOAD_LIMIT);
                try(InputStream in=stats.expanded){parsed=parse(in,stats);}
                result.accept(store(app,parsed,slot,region,stats)+statsText(stats.json(),true));
            }catch(Exception e){result.accept("Guide not imported: "+failureCode(e,"parse")+". Existing guides unchanged."+statsText(stats.json(),false));}
        });
    }
    private static Set<String> namesOf(JSONObject channel)throws Exception{
        Set<String> out=new HashSet<>();JSONArray names=channel.getJSONArray("names");
        for(int i=0;i<names.length();i++)out.add(norm(names.getString(i)));return out;
    }
    // Different label sets may still describe one station, e.g. UK - BBC 2 UHD
    // and BBC Two HD. Require one canonical identity and consistent country
    // evidence across EVERY alias in a record. Never merge different stations.
    private static String identity(JSONObject c,String guideCountry)throws Exception{
        String idRegion=idCountry(c.getString("id"));
        Set<String> regions=new HashSet<>(),identities=new HashSet<>();
        if(!idRegion.isEmpty())regions.add(idRegion);
        if(!guideCountry.isEmpty())regions.add(guideCountry);
        JSONArray names=c.getJSONArray("names");
        for(int i=0;i<names.length();i++){
            String name=names.getString(i);
            String[] parts=splitCountry(name);
            if(!parts[0].isEmpty())regions.add(parts[0]);
            String canonicalName=canonical(name);
            if(canonicalName.isEmpty())return "";
            identities.add(canonicalName);
        }
        return regions.size()==1&&identities.size()==1?regions.iterator().next()+"|"+identities.iterator().next():"";
    }
    private static void reconcile(JSONObject parsed,ImportStats stats,String guideCountry)throws Exception{
        // Merge equal name sets or strict country-qualified canonical aliases.
        // Exclude truly conflicting IDs and their listings.
        Map<String,JSONObject> unique=new LinkedHashMap<>();
        Set<String> conflicts=new HashSet<>(),logoConflicts=new HashSet<>();
        JSONArray cs=parsed.getJSONArray("channels"),ps=parsed.getJSONArray("programmes");
        for(int i=0;i<cs.length();i++){
            JSONObject c=cs.getJSONObject(i);String id=c.getString("id");
            if(conflicts.contains(id)){stats.duplicateChannels++;continue;}
            JSONObject old=unique.get(id);
            if(old==null){unique.put(id,c);continue;}
            stats.duplicateChannels++;
            if(!namesOf(old).equals(namesOf(c))){
                String a=identity(old,guideCountry),b=identity(c,guideCountry);
                if(a.isEmpty()||!a.equals(b)){unique.remove(id);conflicts.add(id);continue;}
                JSONArray existing=old.getJSONArray("names"),incoming=c.getJSONArray("names");
                Set<String> names=namesOf(old);
                for(int j=0;j<incoming.length()&&existing.length()<20;j++)if(names.add(norm(incoming.getString(j))))existing.put(incoming.getString(j));
                stats.reconciledChannelAliases++;
            }
            String a=old.optString("logo",""),b=c.optString("logo","");
            if(!a.isEmpty()&&!b.isEmpty()&&!a.equals(b)){logoConflicts.add(id);old.remove("logo");}
            else if(!logoConflicts.contains(id)&&a.isEmpty()&&!b.isEmpty())old.put("logo",b);
        }
        stats.conflictingChannelIds=conflicts.size();
        JSONArray channels=new JSONArray(),programmes=new JSONArray();
        for(JSONObject c:unique.values())channels.put(c);
        // Keep conflicting programme titles/descriptions separate. The existing matcher
        // will reject ambiguous programme matches. Exact duplicate listings are redundant.
        Set<String> seen=new HashSet<>();
        for(int i=0;i<ps.length();i++){
            JSONObject p=ps.getJSONObject(i);
            if(!unique.containsKey(p.getString("channel"))){stats.unlinkedProgrammes++;continue;}
            String fingerprint=p.toString();
            if(!seen.add(fingerprint)){stats.duplicateProgrammes++;continue;}
            programmes.put(p);
            if(i%512==0)stats.report(false);
        }
        parsed.put("channels",channels).put("programmes",programmes);
    }
    private static String store(Context app,JSONObject parsed,int slot,String region,ImportStats stats)throws Exception{
                stats.phase="Validating and reconciling";stats.report(true);
                reconcile(parsed,stats,country(region));
                parsed.put("country",country(region));
                byte[] saved=parsed.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                if(saved.length>LIMIT)throw new GuideFailure("guide_storage_limit_exceeded");
                Index candidate=new Index(parsed,saved.length);
                if(candidate.channels.isEmpty())throw new GuideFailure("no_usable_channels");
                if(candidate.programmeCount==0)throw new GuideFailure("no_current_programmes");
                if(candidate.programmes.isEmpty())throw new GuideFailure("no_linked_programmes");
                Map<Integer,Index> next=new LinkedHashMap<>(indexes);next.put(slot,candidate);validateTotals(next);
                stats.phase="Saving guide";stats.report(true);
                AtomicFile f=file(app,slot);FileOutputStream out=null;
                try{out=f.startWrite();out.write(saved);f.finishWrite(out);out=null;}finally{if(out!=null)f.failWrite(out);}
                publish(next);stats.countIndex(candidate);
                return "Guide "+slot+" imported: "+candidate.channels.size()+" channels, "+candidate.programmeCount+" programme entries. "+next.size()+" guide slots loaded.";

    }
    static void remote(Context c,java.net.URL url,boolean allowHttp,int slot,String region,java.util.function.BooleanSupplier stillAllowed,java.util.function.Consumer<JSONObject> progress,java.util.function.BiConsumer<String,JSONObject> result){
        Context app=c.getApplicationContext();ensureLoaded(app);
        IO.execute(()->{
            java.net.HttpURLConnection conn=null;
            String phase="connect";ImportStats stats=new ImportStats();stats.progress=progress;stats.report(true);
            try{
                if(!stillAllowed.getAsBoolean()){result.accept("cancelled",stats.json());return;}
                if(!EpgPolicy.permits(url,allowHttp)){result.accept("network_policy_blocked",stats.json());return;}
                conn=(java.net.HttpURLConnection)url.openConnection();
                conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(15000);conn.setReadTimeout(15000);
                conn.setUseCaches(false);conn.setRequestProperty("Accept","application/xml,text/xml,application/gzip,*/*");
                conn.setRequestProperty("Accept-Encoding","identity");
                int code=conn.getResponseCode();
                if(code!=200){result.accept(code==401||code==403?"authentication_failed":code>=300&&code<400?"redirect_blocked":code==429?"rate_limited":"http_error_"+code,stats.json());return;}
                if(conn.getContentLengthLong()>DOWNLOAD_LIMIT){result.accept("guide_content_length_limit_exceeded",stats.json());return;}
                phase="parse";stats.phase="Downloading and processing";
                if(conn.getContentEncoding()==null||"identity".equalsIgnoreCase(conn.getContentEncoding()))stats.expectedBytes=conn.getContentLengthLong();
                stats.report(true);
                JSONObject parsed;
                try(InputStream input=conn.getInputStream()){
                    stats.received=new Bounded(input,DOWNLOAD_LIMIT);stats.received.onRead=()->stats.report(false);
                    PushbackInputStream peek=new PushbackInputStream(stats.received,2);
                    byte[] first=new byte[2];int n=peek.read(first);if(n>0)peek.unread(first,0,n);
                    InputStream payload=n==2&&(first[0]&255)==0x1f&&(first[1]&255)==0x8b?new GZIPInputStream(peek):peek;
                    stats.expanded=new Bounded(payload,DOWNLOAD_LIMIT);
                    try(InputStream bounded=stats.expanded){parsed=parse(bounded,stats);}
                }
                if(!stillAllowed.getAsBoolean()){result.accept("cancelled",stats.json());return;}
                phase="store";
                store(app,parsed,slot,region,stats);stats.phase="Complete";result.accept("success",stats.json());
            }catch(Exception e){result.accept(failureCode(e,phase),stats.json());}
            finally{if(conn!=null)conn.disconnect();}
        });
    }
    static void clear(Context c,int slot,java.util.function.Consumer<String> result){
        Context app=c.getApplicationContext();ensureLoaded(app);
        IO.execute(()->{try{file(app,slot).delete();Map<Integer,Index> next=new LinkedHashMap<>(indexes);next.remove(slot);publish(next);result.accept("Guide "+slot+" removed.");}catch(Exception e){result.accept("Could not remove guide.");}});
    }
    static void list(Context c,java.util.function.Consumer<String> result){
        ensureLoaded(c);IO.execute(()->{
            StringBuilder s=new StringBuilder();
            for(int slot=1;slot<=MAX_GUIDES;slot++){
                Index v=indexes.get(slot);
                s.append("Slot ").append(slot).append(": ");
                if(v==null)s.append("Empty or unreadable");
                else s.append(v.country.isEmpty()?"International / untagged":v.country).append(" · ").append(v.channels.size()).append(" channels · ").append(v.programmeCount).append(" programmes").append(System.currentTimeMillis()-v.imported>MAX_AGE?" · expired":"");
                s.append("\n");
            }
            result.accept(s.toString());
        });
    }
    static final class SearchHit {
        final int slot,count;
        final String id,name,details;
        SearchHit(int slot,String id,String name,int count,String details){this.slot=slot;this.id=id;this.name=name;this.count=count;this.details=details;}
        String label(){return name+" · slot "+slot+" · "+count+" listings"+details;}
    }
    static void search(Context c,String query,java.util.function.BiConsumer<List<SearchHit>,Integer> result){
        ensureLoaded(c);
        IO.execute(()->{
            List<SearchHit> found=new ArrayList<>();
            String q=canonical(query);
            if(q.length()<2||q.length()>120){result.accept(found,0);return;}
            long now=System.currentTimeMillis();
            for(Map.Entry<Integer,Index> item:indexes.entrySet()){
                Index idx=item.getValue();
                if(now-idx.imported>MAX_AGE)continue;
                for(Map.Entry<String,JSONObject> entry:idx.channels.entrySet()){
                    JSONArray names=entry.getValue().optJSONArray("names");
                    if(names==null)continue;
                    String best="";
                    for(int j=0;j<names.length();j++){
                        String name=names.optString(j),n=canonical(name);
                        if(n.equals(q)){best=name;break;}
                        if(best.isEmpty()&&n.contains(q))best=name;
                    }
                    if(best.isEmpty())continue;
                    List<JSONObject> listings=idx.programmes.get(entry.getKey());
                    int count=listings==null?0:listings.size();
                    String current="";int currentCount=0;
                    if(listings!=null)for(JSONObject p:listings)if(p.optLong("start")<=now&&now<p.optLong("stop")){currentCount++;current=p.optString("title");}
                    String detail=currentCount==1?"\nNow: "+current:currentCount>1?"\nOverlapping listings":"";
                    found.add(new SearchHit(item.getKey(),entry.getKey(),best,count,detail));
                }
            }
            found.sort(Comparator.comparingInt((SearchHit h)->canonical(h.name).equals(q)?0:1).thenComparingInt(h->h.count>0?0:1).thenComparing(h->h.name).thenComparingInt(h->h.slot));
            int total=found.size();result.accept(new ArrayList<>(found.subList(0,Math.min(60,total))),total);
        });
    }
    // A conventional external XMLTV declaration is inert metadata, not a resource
    // to resolve. Never enable PROCESS_DOCDECL or register entity replacements.
    static boolean harmlessDoctype(String raw){
        if(raw==null||raw.length()>1024)return false;
        String s=raw.trim();
        if(s.startsWith("<!DOCTYPE")&&s.endsWith(">"))s=s.substring(9,s.length()-1).trim();
        if(s.indexOf('[')>=0||s.indexOf(']')>=0||s.indexOf('<')>=0||s.indexOf('>')>=0||s.indexOf('%')>=0||s.indexOf('&')>=0)return false;
        String literal="(?:\"[^\"\\r\\n]{1,400}\"|'[^'\\r\\n]{1,400}')";
        return s.matches("tv(?:\\s+SYSTEM\\s+"+literal+"|\\s+PUBLIC\\s+"+literal+"\\s+"+literal+")?\\s*");
    }
    private static JSONObject parse(InputStream in,ImportStats stats)throws Exception{
        long now=System.currentTimeMillis();
        JSONArray channels=new JSONArray(),programmes=new JSONArray();
        XmlPullParser x=Xml.newPullParser();
        x.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        if(x.getFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL))throw new GuideFailure("unsafe_xml_parser");
        x.setInput(in,null);
        JSONObject channel=null,programme=null;JSONArray names=null;
        String field=null;StringBuilder text=null;
        boolean root=false,doctypeSeen=false;int entries=0;long retainedEstimate=0;
        for(int event=x.getEventType();event!=XmlPullParser.END_DOCUMENT;event=x.nextToken()){
            if(event==XmlPullParser.DOCDECL){
                if(root||doctypeSeen||!harmlessDoctype(x.getText()))throw new GuideFailure("unsupported_dtd_declaration");
                doctypeSeen=true;
                continue;
            }
            if(event==XmlPullParser.ENTITY_REF){
                String name=x.getName();
                if(name==null||x.getText()==null||!name.matches("(?:amp|lt|gt|apos|quot|#[0-9]+|#x[0-9a-fA-F]+)"))throw new GuideFailure("unsupported_xml_entity");
            }
            if(event==XmlPullParser.START_TAG){
                int depth=x.getDepth();String tag=x.getName();
                if(depth==1){if(!"tv".equals(tag))throw new GuideFailure("response_not_xmltv");root=true;}
                else if(depth==2){
                    channel=null;programme=null;field=null;
                    if(entries%256==0)stats.report(false);
                    if(++entries>MAX_XML_ENTRIES)throw new GuideFailure("xml_entry_limit_exceeded");
                    if("channel".equals(tag)){
                        stats.channelsSeen++;
                        String id=clean(x.getAttributeValue(null,"id"),200);
                        if(!id.isEmpty()){channel=new JSONObject().put("id",id);names=new JSONArray();channel.put("names",names);}
                    }else if("programme".equals(tag)){
                        stats.programmesSeen++;
                        String id=clean(x.getAttributeValue(null,"channel"),200);
                        long start=time(x.getAttributeValue(null,"start")),stop=time(x.getAttributeValue(null,"stop"));
                        if(!id.isEmpty()&&start>0&&stop>start&&stop-start<=24*HOUR&&stop>=now-2*HOUR&&start<=now+26*HOUR)
                            programme=new JSONObject().put("channel",id).put("start",start).put("stop",stop);
                    }
                }else if(depth==3){
                    field=null;
                    if(channel!=null&&"icon".equals(tag)&&!channel.has("logo")){
                        String src=logo(x.getAttributeValue(null,"src"));if(!src.isEmpty())channel.put("logo",src);
                    }else if(channel!=null&&"display-name".equals(tag)||programme!=null&&("title".equals(tag)||"desc".equals(tag))){
                        field=tag;text=new StringBuilder();
                    }
                }else if(field!=null){field=null;text=null;}
            }else if((event==XmlPullParser.TEXT||event==XmlPullParser.CDSECT||event==XmlPullParser.ENTITY_REF)&&field!=null&&text!=null){
                String value=x.getText();if(value!=null){if(text.length()+value.length()>2400){field=null;text=null;}else text.append(value);}
            }else if(event==XmlPullParser.END_TAG){
                if(x.getDepth()==3&&field!=null&&field.equals(x.getName())){
                    String v=clean(text.toString(),"desc".equals(field)?1200:200);
                    if(!v.isEmpty()){
                        if(channel!=null&&"display-name".equals(field)&&names.length()<20)names.put(v);
                        else if(programme!=null&&!programme.has(field))programme.put(field,v);
                    }
                    field=null;text=null;
                }else if(x.getDepth()==2){
                    if(channel!=null&&names.length()>0){if(channels.length()>=MAX_CHANNELS)throw new GuideFailure("channel_limit_exceeded");retainedEstimate+=channel.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length+1;if(retainedEstimate>LIMIT-4096)throw new GuideFailure("guide_storage_limit_exceeded");channels.put(channel);}
                    if(programme!=null&&programme.has("title")){if(programmes.length()>=MAX_PROGRAMMES)throw new GuideFailure("programme_limit_exceeded");retainedEstimate+=programme.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length+1;if(retainedEstimate>LIMIT-4096)throw new GuideFailure("guide_storage_limit_exceeded");programmes.put(programme);}
                    channel=null;programme=null;field=null;text=null;
                }
            }
        }
        if(!root)throw new GuideFailure("missing_xmltv_root");
        return new JSONObject().put("imported",now).put("channels",channels).put("programmes",programmes);
    }
    private static final class ChannelCandidate {
        final Index index; final String id; final int slot;
        ChannelCandidate(Index index,String id,int slot){this.index=index;this.id=id;this.slot=slot;}
    }
    private static int verifiedCount(List<JSONObject> list,JSONObject observed,long wall){
        if(list==null)return 0;
        String title=observed.optString("tivimate_programme_title","");
        long duration=observed.optLong("tivimate_programme_duration_ms",-1),remaining=observed.optLong("tivimate_programme_remaining_ms",-1);
        if(title.isEmpty()||duration<=0||remaining<0)return 0;
        int matches=0;
        for(JSONObject p:list){
            long a=p.optLong("start"),b=p.optLong("stop");
            if(norm(title).equals(norm(p.optString("title")))&&wall>=a-60000L&&wall<=b+60000L&&Math.abs(b-a-duration)<=60000L&&Math.abs(b-wall-remaining)<=180000L)matches++;
        }
        return matches;
    }
    static void enrich(JSONObject state,Context c,SharedPreferences prefs,String channel,long observedAt,JSONObject observed){
        try{
            if(!prefs.getBoolean("tivimate_guide_enabled",false)){state.put("tivimate_guide_status","disabled");return;}
            ensureLoaded(c);Map<Integer,Index> loaded=indexes;
            if(loaded.isEmpty()){state.put("tivimate_guide_status",status);return;}
            String id=null;Index g=null;int chosenSlot=0;int matchesCount=0,eligible=0;
            List<ChannelCandidate> candidates=new ArrayList<>();
            String alias=prefs.getString("tivimate_guide_alias","");
            String target=prefs.getString("tivimate_guide_channel_id","");
            int aliasSlot=prefs.getInt("tivimate_guide_alias_slot",1);
            boolean explicit=!alias.isEmpty()&&norm(alias).equals(norm(channel));
            String[] observedName=splitCountry(channel);
            String region=observedName[0];
            if(!region.isEmpty())state.put("tivimate_channel_country",region);
            for(Map.Entry<Integer,Index> item:loaded.entrySet()){
                Index v=item.getValue();
                if(System.currentTimeMillis()-v.imported>MAX_AGE)continue;
                eligible++;
                if(explicit){
                    if(item.getKey()==aliasSlot&&v.channels.containsKey(target)){candidates.add(new ChannelCandidate(v,target,item.getKey()));}
                    continue;
                }
                if(!region.isEmpty()&&!v.country.isEmpty()&&!region.equals(v.country))continue;
                // Exact names retain the country prefix. Stripping a prefix is allowed
                // only within a guide explicitly tagged with the same country.
                Set<String> hits=new HashSet<>();
                Set<String> exact=v.names.get(norm(channel));
                if(exact!=null)hits.addAll(exact);
                if(!region.isEmpty()&&region.equals(v.country)){
                    Set<String> local=v.names.get(norm(observedName[1]));
                    if(local!=null)hits.addAll(local);
                }
                if(!region.isEmpty()){
                    Set<String> variants=v.canonicalNames.get(region+"|"+canonical(channel));
                    if(variants!=null)hits.addAll(variants);
                    Set<String> idVariants=v.idNames.get(region+"|"+canonical(channel).replaceAll("[^\\p{L}\\p{N}]",""));
                    if(idVariants!=null)hits.addAll(idVariants);
                }
                for(String hit:hits)candidates.add(new ChannelCandidate(v,hit,item.getKey()));
            }
            if(eligible==0){state.put("tivimate_guide_status","guide_expired");return;}
            matchesCount=candidates.size();
            int withListings=0,verifiedChannels=0;
            ChannelCandidate soleVerified=null;
            for(ChannelCandidate candidate:candidates){
                List<JSONObject> listings=candidate.index.programmes.get(candidate.id);
                if(listings!=null&&!listings.isEmpty()){withListings++;}
                int verified=verifiedCount(listings,observed,observedAt);
                if(verified>0){verifiedChannels+=verified;soleVerified=candidate;}
            }
            state.put("tivimate_guide_channel_candidates",matchesCount).put("tivimate_guide_candidates_with_listings",withListings).put("tivimate_guide_verified_candidates",verifiedChannels);
            ChannelCandidate selected=matchesCount==1?candidates.get(0):verifiedChannels==1?soleVerified:null;
            if(verifiedChannels==1)state.put("tivimate_guide_match_scope",explicit?"explicit_mapping":"country_preferred");
            // No cross-country inference without an independently observed title and timing.
            if(!explicit&&verifiedChannels==0){
                int worldCandidates=0,worldVerified=0;
                ChannelCandidate worldMatch=null;
                String name=canonical(channel);
                if(!name.isEmpty())for(Map.Entry<Integer,Index> item:loaded.entrySet()){
                    Index v=item.getValue();
                    if(System.currentTimeMillis()-v.imported>MAX_AGE)continue;
                    Set<String> hits=v.worldNames.get(name);
                    if(hits==null)continue;
                    for(String hit:hits){
                        worldCandidates++;
                        int count=verifiedCount(v.programmes.get(hit),observed,observedAt);
                        if(count>0){worldVerified+=count;worldMatch=new ChannelCandidate(v,hit,item.getKey());}
                    }
                }
                state.put("tivimate_guide_world_candidates",worldCandidates).put("tivimate_guide_world_verified",worldVerified);
                if(worldVerified==1){selected=worldMatch;state.put("tivimate_guide_match_scope","worldwide_programme_verified");}
                else if(worldVerified>1){state.put("tivimate_guide_status","ambiguous_worldwide_programme");return;}
            }
            if(selected==null){state.put("tivimate_guide_status",matchesCount>1?"ambiguous_channel":explicit?"mapping_not_matched":"channel_not_matched");return;}
            g=selected.index;id=selected.id;chosenSlot=selected.slot;
            state.put("tivimate_guide_slot",chosenSlot);
            if(!g.country.isEmpty())state.put("tivimate_guide_country",g.country);
            JSONObject entry=g.channels.get(id);
            String icon=logo(entry.optString("logo",""));
            String host=prefs.getString("tivimate_public_logo_host","");
            if(prefs.getBoolean("tivimate_logo_links_enabled",false)&&validHost(host)&&!icon.isEmpty()&&host.equalsIgnoreCase(new URI(icon).getHost()))
                state.put("tivimate_channel_logo_url",icon);
            String title=observed.optString("tivimate_programme_title","");
            long duration=observed.optLong("tivimate_programme_duration_ms",-1);
            long remaining=observed.optLong("tivimate_programme_remaining_ms",-1);
            if(title.isEmpty()||duration<=0||remaining<0){state.put("tivimate_guide_status","channel_matched_programme_unverified");return;}
            JSONObject match=null,nearestTitle=null,currentListing=null;
            long nearestDelta=Long.MAX_VALUE;boolean nearestTie=false;
            int total=0,titleMatches=0,currentMatches=0,durationMatches=0,remainingMatches=0,verified=0;
            List<JSONObject> list=g.programmes.get(id);
            if(list!=null)for(JSONObject p:list){
                long a=p.getLong("start"),b=p.getLong("stop");
                total++;
                boolean current=observedAt>=a-60000L&&observedAt<=b+60000L;
                if(current){currentMatches++;currentListing=p;}
                if(!norm(title).equals(norm(p.optString("title"))))continue;
                titleMatches++;
                long delta=Math.abs(b-observedAt-remaining);
                if(delta<nearestDelta){nearestTitle=p;nearestDelta=delta;nearestTie=false;}
                else if(delta==nearestDelta)nearestTie=true;
                if(!current)continue;
                if(Math.abs(b-a-duration)>60000L)continue;
                durationMatches++;
                if(delta>180000L)continue;
                remainingMatches++;
                verified++;match=p;
            }
            JSONObject diagnostic=new JSONObject().put("channel_listings",total).put("title_matches",titleMatches).put("current_listings",currentMatches).put("title_current_duration_matches",durationMatches).put("remaining_matches",remainingMatches);
            if(currentMatches==1&&currentListing!=null){
                diagnostic.put("guide_current_title",currentListing.optString("title"));
                diagnostic.put("guide_current_start_utc",Instant.ofEpochMilli(currentListing.getLong("start")).toString());
                diagnostic.put("guide_current_end_utc",Instant.ofEpochMilli(currentListing.getLong("stop")).toString());
            }
            if(nearestTitle!=null&&!nearestTie){
                diagnostic.put("nearest_title_start_utc",Instant.ofEpochMilli(nearestTitle.getLong("start")).toString());
                diagnostic.put("nearest_title_end_utc",Instant.ofEpochMilli(nearestTitle.getLong("stop")).toString());
                diagnostic.put("nearest_title_end_delta_minutes",Math.round((nearestTitle.getLong("stop")-observedAt-remaining)/60000.0));
                diagnostic.put("nearest_title_duration_minutes",(nearestTitle.getLong("stop")-nearestTitle.getLong("start"))/60000L);
            }
            state.put("tivimate_guide_match_diagnostics",diagnostic);
            if(verified>1){state.put("tivimate_guide_status","ambiguous_programme");return;}
            if(match==null){state.put("tivimate_guide_status","programme_not_matched");return;}
            state.put("tivimate_guide_status","programme_matched");
            state.put("tivimate_programme_start_utc",Instant.ofEpochMilli(match.getLong("start")).toString());
            state.put("tivimate_programme_end_utc",Instant.ofEpochMilli(match.getLong("stop")).toString());
            state.put("tivimate_programme_clock_source","verified_xmltv");
            if(!state.has("tivimate_programme_description")&&!match.optString("desc","").isEmpty()){
                state.put("tivimate_programme_description",match.getString("desc"));
                state.put("tivimate_programme_description_source","Local XMLTV guide");
            }
        }catch(Exception e){try{state.put("tivimate_guide_status","guide_error");}catch(Exception ignored){}}
    }
}
