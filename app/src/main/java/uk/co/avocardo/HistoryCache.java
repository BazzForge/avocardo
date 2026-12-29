package uk.co.avocardo;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;
import org.json.JSONObject;

/** Four bounded, encrypted unfiltered household snapshots.
 * No separate device history is ever added to household accounting. */
final class HistoryCache {
    static final String AUTO="history_auto_download";
    static final String ACK_ONLY="history_ack_only";
    private static final String ALIAS="avocardo_household_history_v1";
    private static final int MAX=1048576;
    static Map<String,String> query(String period){
        if(!HistorySnapshotPolicy.cacheable(period))throw new IllegalArgumentException("Invalid history period");
        Map<String,String> q=new LinkedHashMap<>();q.put("period",period);return q;
    }
    static String cachePeriod(Map<String,String> q){
        return q.size()==1&&HistorySnapshotPolicy.cacheable(q.get("period"))?q.get("period"):null;
    }
    static boolean isWeek(Map<String,String> q){return "week".equals(cachePeriod(q));}
    // Display-only external metadata must not become a permanent offline cache.
    static Map<String,String> rawQuery(Map<String,String> q){
        Map<String,String> raw=new LinkedHashMap<>(q);
        if(cachePeriod(q)!=null&&!isWeek(q))raw.put("display_titles","0");
        return raw;
    }
    // Interactive reports use server-decorated display metadata. Never persist it.
    static Map<String,String> interactiveQuery(Map<String,String> q){
        Map<String,String> live=new LinkedHashMap<>(q);live.put("display_titles","1");return live;
    }
    static JSONObject rawSnapshot(JSONObject report)throws Exception{
        JSONObject copy=new JSONObject(report.toString());
        JSONArray recent=copy.optJSONArray("recent");
        if(recent!=null)for(int i=0;i<recent.length();i++){
            JSONObject row=recent.optJSONObject(i);if(row==null)continue;
            if("YouTube Data API".equals(row.optString("display_synopsis_source"))){
                JSONObject details=row.optJSONObject("details");if(details!=null)details.remove("synopsis");
            }
            for(String key:new String[]{"display_title","display_title_source","display_synopsis","display_synopsis_source","display_thumbnail","display_thumbnail_source","android_display_jpeg"})row.remove(key);
        }
        return copy;
    }
    static String route(Context context)throws Exception{
        return route(context,false);
    }
    // Automatic downloads use the same bounded, ciphertext-aware credentials
    // as the MQTT worker. Interactive reads still authenticate normally.
    private static String route(Context context,boolean automatic)throws Exception{
        SecureSettings prefs=SecureSettings.open(context);
        synchronized(prefs){
            if(!prefs.ready()||!prefs.getBoolean("mqtt_enabled",false))throw new IllegalStateException("MQTT unavailable");
            if(automatic&&!prefs.getBoolean("monitor",true))throw new IllegalStateException("Monitoring disabled");
            return JournalCodec.digest(new JSONArray(Arrays.asList(MqttBridge.deviceId(prefs),
                routeCredential(prefs,"broker",automatic).trim(),
                routeCredential(prefs,"username",automatic),routeCredential(prefs,"password",automatic))).toString().getBytes(StandardCharsets.UTF_8));
        }
    }
    static String routeCredential(android.content.SharedPreferences prefs,String name,boolean automatic){
        return automatic?SecureSettings.readMqttString(prefs,name,""):prefs.getString(name,"");
    }
    private static AtomicFile file(Context c,String period){
        if(!HistorySnapshotPolicy.cacheable(period))throw new IllegalArgumentException("Invalid history period");
        return new AtomicFile(new File(c.getNoBackupFilesDir(),"avocardo_"+period+"_history.enc"));
    }
    // Keep the original weekly file and authenticated binding readable after upgrade.
    private static byte[] aad(String binding,String period){
        return ("week".equals(period)?binding:binding+"|"+period).getBytes(StandardCharsets.UTF_8);
    }
    private static SecretKey key(boolean create)throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        if(!create)throw new IllegalStateException("History key unavailable");
        KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build());
        return g.generateKey();
    }
    private static final Map<String,HistorySnapshotPolicy> ordering=new LinkedHashMap<>();
    static {
        for(String period:HistorySnapshotPolicy.periods())ordering.put(period,new HistorySnapshotPolicy());
    }
    private static HistorySnapshotPolicy policy(String period){
        HistorySnapshotPolicy value=ordering.get(period);
        if(value==null)throw new IllegalArgumentException("Invalid history period");
        return value;
    }
    static synchronized HistorySnapshotPolicy.Ticket begin(String period){return policy(period).begin(System.currentTimeMillis());}
    static synchronized void clear(Context c){
        for(String period:HistorySnapshotPolicy.periods()){policy(period).clear();file(c,period).delete();}
    }
    static synchronized boolean save(Context c,String binding,String period,JSONObject report,HistorySnapshotPolicy.Ticket ticket)throws Exception{
        return save(c,binding,period,report,ticket,false);
    }
    private static synchronized boolean save(Context c,String binding,String period,JSONObject report,HistorySnapshotPolicy.Ticket ticket,boolean automatic)throws Exception{
        HistorySnapshotPolicy.checkCancelled();
        HistorySnapshotPolicy order=policy(period);
        if(!order.maySave(ticket))return false;
        if(!"household".equals(report.optString("scope")))throw new IllegalArgumentException("Invalid history report");
        LocalDate today=LocalDate.now(ZoneId.of(report.getString("zone")));
        LocalDate first=LocalDate.parse(report.getString("from")),end=LocalDate.parse(report.getString("to"));
        if(!HistorySnapshotPolicy.validRange(period,first,end,today))throw new IllegalArgumentException("Invalid history date range");
        if(!binding.equals(route(c,automatic)))throw new IllegalStateException("MQTT route changed");
        byte[] plain=new JSONObject().put("saved_ms",System.currentTimeMillis()).put("request_started_ms",ticket.startedMs).put("report",report).toString().getBytes(StandardCharsets.UTF_8);
        if(plain.length>MAX){Arrays.fill(plain,(byte)0);throw new IllegalArgumentException("History snapshot too large");}
        AtomicFile file=file(c,period);FileOutputStream out=null;
        try{
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,key(!file.getBaseFile().exists()));
            cipher.updateAAD(aad(binding,period));
            byte[] sealed=cipher.doFinal(plain);
            if(cipher.getIV().length!=12)throw new IllegalStateException("Invalid IV");
            out=file.startWrite();out.write(cipher.getIV());out.write(sealed);
            HistorySnapshotPolicy.checkCancelled();
            if(!binding.equals(route(c,automatic)))throw new IllegalStateException("MQTT route changed");
            file.finishWrite(out);out=null;order.saved(ticket);return true;
        }finally{if(out!=null)file.failWrite(out);Arrays.fill(plain,(byte)0);}
    }
    static synchronized JSONObject load(Context c,String binding,String period)throws Exception{
        AtomicFile file=file(c,period);
        HistorySnapshotPolicy.checkCancelled();
        if(!binding.equals(route(c)))return null;
        // openRead() performs AtomicFile's recovery of an interrupted previous write.
        // Checking the base path before opening would hide recoverable legacy backups.
        byte[] sealed;
        try(java.io.FileInputStream input=file.openRead()){
            sealed=HistorySnapshotPolicy.readBounded(input,MAX+28);
        }catch(java.io.FileNotFoundException absent){return null;}
        if(sealed.length<29||sealed.length>MAX+28)return null;
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Arrays.copyOf(sealed,12)));
        cipher.updateAAD(aad(binding,period));
        byte[] plain=cipher.doFinal(sealed,12,sealed.length-12);
        try{
            JSONObject envelope=new JSONObject(new String(plain,StandardCharsets.UTF_8));
            JSONObject report=envelope.getJSONObject("report");
            ZoneId zone=ZoneId.of(report.getString("zone"));
            LocalDate today=LocalDate.now(zone),end=LocalDate.parse(report.getString("to"));
            LocalDate first=LocalDate.parse(report.getString("from"));
            if(!"household".equals(report.optString("scope"))||!HistorySnapshotPolicy.validRange(period,first,end,today))return null;
            if(HistorySnapshotPolicy.previousPeriod(period,end,today))report.put("cached_previous_period",true);
            HistorySnapshotPolicy.checkCancelled();
            if(!binding.equals(route(c)))return null;
            return report.put("cached_ms",envelope.getLong("saved_ms")).put("request_started_ms",envelope.optLong("request_started_ms",0));
        }finally{Arrays.fill(plain,(byte)0);}
    }
    private static final java.util.concurrent.atomic.AtomicBoolean batchRunning=new java.util.concurrent.atomic.AtomicBoolean();
    /** One download at a time, with independent per-period ordering and a bounded total of 4 MiB. */
    static int syncAll(Context c,boolean automatic)throws Exception{
        if(!batchRunning.compareAndSet(false,true))return -1;
        try{
            String binding=route(c,automatic);
            Map<String,HistorySnapshotPolicy.Ticket> tickets=new LinkedHashMap<>();
            synchronized(HistoryCache.class){
                for(String period:HistorySnapshotPolicy.periods())tickets.put(period,begin(period));
            }
            int completed=0;
            for(Map.Entry<String,HistorySnapshotPolicy.Ticket> item:tickets.entrySet()){
                HistorySnapshotPolicy.checkCancelled();
                if(!binding.equals(route(c,automatic)))throw new IllegalStateException("MQTT route changed");
                if(automatic&&!SecureSettings.open(c).getBoolean(AUTO,true))break;
                try{
                    JSONObject report=MqttBridge.readHousehold(rawQuery(query(item.getKey())));
                    if(automatic&&!SecureSettings.open(c).getBoolean(AUTO,true))break;
                    if(save(c,binding,item.getKey(),report,item.getValue(),automatic))completed++;
                }catch(Exception failure){
                    HistorySnapshotPolicy.rethrowCancellation(failure);
                    if(!FriendlyStatus.connected(true,MediaListener.mqttStatus))break;
                }
            }
            return completed;
        }finally{batchRunning.set(false);}
    }
    static JSONObject fetch(Context c,Map<String,String> query)throws Exception{
        HistorySnapshotPolicy.checkCancelled();
        String binding=route(c),period=cachePeriod(query);
        JSONObject report=null;
        // Known offline states should not delay a valid downloaded report by a network timeout.
        // A live request is still attempted when no download exists.
        if(period!=null&&!FriendlyStatus.connected(true,MediaListener.mqttStatus)){
            try{report=load(c,binding,period);}catch(Exception failure){HistorySnapshotPolicy.rethrowCancellation(failure);}
        }
        if(report==null){
            long requestStarted=System.currentTimeMillis();
            HistorySnapshotPolicy.Ticket ticket=period==null?null:begin(period);
            try{
                report=MqttBridge.readHousehold(interactiveQuery(query));
                HistorySnapshotPolicy.checkCancelled();
                if(!binding.equals(route(c)))throw new IllegalStateException("MQTT route changed");
                if(period!=null)try{
                    if(save(c,binding,period,rawSnapshot(report),ticket))report.put("downloaded_ms",System.currentTimeMillis());
                }catch(Exception failure){HistorySnapshotPolicy.rethrowCancellation(failure);report.put("cache_unavailable",true);}
                report.put("updated_ms",System.currentTimeMillis());
                if(ticket!=null)report.put("request_started_ms",ticket.startedMs);
                else report.put("request_started_ms",requestStarted);
            }catch(Exception failure){
                HistorySnapshotPolicy.rethrowCancellation(failure);
                if(period==null)throw failure;
                report=load(c,binding,period);
                if(report==null)throw failure;
            }
        }
        if(!binding.equals(route(c)))throw new IllegalStateException("MQTT route changed");
        JSONObject merged;
        try{merged=mergePending(c,binding,report,query);}catch(Exception failure){
            HistorySnapshotPolicy.rethrowCancellation(failure);
            merged=report.put("pending_unavailable",true);
        }
        HistorySnapshotPolicy.checkCancelled();
        if(!binding.equals(route(c)))throw new IllegalStateException("MQTT route changed");
        return merged;
    }
    /** Read only a bounded, unfiltered comparison from existing encrypted downloads.
     * Never return this partial summary to a normal full-report request. */
    static JSONObject offlineComparison(Context c,Map<String,String> query)throws Exception{
        if(query.size()!=3||!"custom".equals(query.get("period"))||!query.containsKey("start")||!query.containsKey("end"))
            throw new IllegalArgumentException("Offline comparison requires unfiltered dates");
        String binding=route(c);
        for(String period:new String[]{"all","month","week","today"}){
            HistorySnapshotPolicy.checkCancelled();
            JSONObject base;
            try{base=load(c,binding,period);}catch(Exception failure){HistorySnapshotPolicy.rethrowCancellation(failure);continue;}
            if(base==null)continue;
            JSONObject summary=comparisonFromSnapshot(base,query.get("start"),query.get("end"));
            if(summary!=null&&binding.equals(route(c)))return summary;
        }
        throw new IllegalStateException("Earlier dates not downloaded");
    }

    static JSONObject comparisonFromSnapshot(JSONObject base,String start,String end)throws Exception{
        LocalDate first=LocalDate.parse(start),last=LocalDate.parse(end);
        long days=java.time.temporal.ChronoUnit.DAYS.between(first,last)+1;
        if(days<1||days>730||!"household".equals(base.optString("scope"))||base.optLong("cached_ms",0)<=0)return null;
        LocalDate from=LocalDate.parse(base.getString("from")),to=LocalDate.parse(base.getString("to"));
        String coverage=base.optString("coverage_start","");
        if(coverage.isEmpty()||"null".equals(coverage)||first.isBefore(from)||last.isAfter(to)||first.isBefore(LocalDate.parse(coverage)))return null;
        JSONObject daily=base.optJSONObject("daily");
        if(daily==null)return null;
        double total=0;
        for(LocalDate date=first;!date.isAfter(last);date=date.plusDays(1)){
            Object value=daily.opt(date.toString());
            if(!(value instanceof Number))return null;
            double seconds=((Number)value).doubleValue();
            if(!Double.isFinite(seconds)||seconds<0||seconds>1e12)return null;
            total+=seconds;
        }
        return new JSONObject().put("scope","household").put("from",start).put("to",end)
            .put("zone",base.getString("zone")).put("coverage_start",coverage).put("seconds",total)
            .put("cached_ms",base.getLong("cached_ms")).put("comparison_snapshot",true);
    }

    private static JSONObject mergePending(Context c,String route,JSONObject base,Map<String,String> query)throws Exception{
        JSONObject snapshot=base.optJSONObject("journal_snapshot");
        if(snapshot==null)return base;
        SecureSettings prefs=SecureSettings.open(c);
        String entity=snapshot.getString("entity");
        if(!entity.matches("sensor\\.[a-z0-9_]+"))throw new IllegalArgumentException("Invalid entity");
        String display=snapshot.optString("display_entity",entity);
        if(!display.matches("sensor\\.[a-z0-9_]+"))throw new IllegalArgumentException("Invalid display entity");
        long boundary=snapshot.getLong("boundary_ms"),watermark=snapshot.getLong("end_ms");
        ZoneId zone=ZoneId.of(base.getString("zone"));
        LocalDate today=LocalDate.now(zone);
        LocalDate first=LocalDate.parse(base.getString("from")),last=LocalDate.parse(base.getString("to"));
        // Preserve actual dates for an older downloaded period. Only the legacy
        // current-week report may extend to include today's pending playback.
        if(isWeek(query)&&base.has("cached_ms")&&!base.optBoolean("cached_previous_period"))last=today;
        Map<String,String> filters=new LinkedHashMap<>(query);
        filters.remove("period");filters.remove("start");filters.remove("end");
        if(entity.equals(filters.get("device")))filters.put("device",display);
        HistoryReport local=new HistoryReport("custom",first.toString(),last.toString(),filters,today,zone);
        JSONObject pending;
        OfflineJournal store=new OfflineJournal(c);
        try{
            String enrollment=store.enrollment();
            if(enrollment==null)return base;
            String proof=snapshot.optString("enrollment_sha256","");
            if(!HistorySnapshotPolicy.matchesEnrollment(proof,JournalCodec.digest(enrollment.getBytes(StandardCharsets.US_ASCII))))
                return base.put("pending_unavailable",true);
            if(HistorySnapshotPolicy.ackAfterSnapshot(store.lastSync(),base.optLong("request_started_ms",0)))base.put("snapshot_may_be_stale",true);
            String destination=JournalCodec.destination(MqttBridge.deviceId(prefs),prefs.getString("broker","").trim(),prefs.getString("username",""),enrollment);
            if(!route.equals(route(c)))throw new IllegalStateException("MQTT route changed");
            pending=store.pendingOverview(destination,boundary,watermark,display,local,base.optBoolean("title_history_enabled",false));
        }finally{store.close();}
        if(!route.equals(route(c)))throw new IllegalStateException("MQTT route changed");
        return combine(base,pending,last.toString());
    }
    static JSONObject combine(JSONObject base,JSONObject pending,String last)throws Exception{
        // Only accepts the already reconciled pending-journal report from above.
        JSONObject result=new JSONObject(base.toString());
        double extra=pending.optDouble("seconds",0);
        result.put("pending_seconds",extra).put("seconds",base.optDouble("seconds",0)+extra).put("to",last);
        // Distinct identity counts cannot be added across the household and journal.
        // Keep the household count as a minimum and withhold the full-session average.
        JSONObject statsContainer=result.optJSONObject("insights");
        if(extra>0&&statsContainer!=null){
            JSONObject stats=statsContainer.optJSONObject("viewing_stats");
            if(stats!=null){stats.put("titles_partial",true).put("series_partial",true);stats.remove("video_sessions");stats.remove("video_seconds");}
        }
        addNumbers(result.getJSONObject("daily"),pending.getJSONObject("daily"));
        combineVideoHours(result,base,pending);
        combineVideoHeatmap(result,base,pending);
        JSONObject unclassified=result.optJSONObject("unclassified"),additional=pending.optJSONObject("unclassified");
        if(unclassified!=null&&additional!=null)addNumbers(unclassified,additional);
        JSONObject breakdowns=result.getJSONObject("breakdowns"),more=pending.getJSONObject("breakdowns");
        for(java.util.Iterator<String> it=more.keys();it.hasNext();){
            String k=it.next();JSONObject target=breakdowns.optJSONObject(k);
            if(target==null){target=new JSONObject();breakdowns.put(k,target);}
            addNumbers(target,more.getJSONObject(k));
        }
        JSONObject options=result.optJSONObject("options"),add=pending.optJSONObject("options");
        if(options!=null&&add!=null)for(String k:HistoryReport.DIMENSIONS){
            TreeSet<String> labels=new TreeSet<>();for(JSONArray arr:new JSONArray[]{options.optJSONArray(k),add.optJSONArray(k)})
                if(arr!=null)for(int i=0;i<arr.length();i++)labels.add(arr.optString(i));
            options.put(k,new JSONArray(labels));
        }
        ArrayList<JSONObject> recent=new ArrayList<>();
        for(int n=0;n<2;n++){JSONArray arr=n==0?result.optJSONArray("recent"):pending.optJSONArray("recent");
            if(arr!=null)for(int i=0;i<arr.length();i++){JSONObject row=arr.optJSONObject(i);if(row!=null){if(n==1)row.put("pending",true);recent.add(row);}}}
        recent.sort((a,b)->Double.compare(b.optDouble("last_seen"),a.optDouble("last_seen")));
        result.put("recent",new JSONArray(recent.subList(0,Math.min(100,recent.size()))));
        return result;
    }
    static void combineVideoHours(JSONObject result,JSONObject base,JSONObject pending)throws Exception{
        JSONObject first=base.optJSONObject("video_hours"),extra=pending.optJSONObject("video_hours");
        if(first==null||extra==null){result.remove("video_hours");return;}
        JSONArray a=first.optJSONArray("seconds"),b=extra.optJSONArray("seconds");
        if(a==null||b==null||a.length()!=24||b.length()!=24){result.remove("video_hours");return;}
        JSONArray sum=new JSONArray();
        for(int i=0;i<24;i++){
            double x=a.optDouble(i,-1),y=b.optDouble(i,-1);
            if(!Double.isFinite(x)||!Double.isFinite(y)||x<0||y<0||!Double.isFinite(x+y)){result.remove("video_hours");return;}
            sum.put(x+y);
        }
        double x=first.optDouble("unknown_seconds",-1),y=extra.optDouble("unknown_seconds",-1);
        if(!Double.isFinite(x)||!Double.isFinite(y)||x<0||y<0||!Double.isFinite(x+y)){result.remove("video_hours");return;}
        long days=java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(result.getString("from")),LocalDate.parse(result.getString("to")))+1;
        result.put("video_hours",new JSONObject().put("seconds",sum).put("unknown_seconds",x+y).put("days",Math.max(0,days)));
    }
    static void combineVideoHeatmap(JSONObject result,JSONObject base,JSONObject pending)throws Exception{
        // Never leave the older household matrix beside totals that include pending playback.
        result.remove("video_week_hours");
        JSONObject insights=result.optJSONObject("insights");
        if(insights!=null)insights.remove("heatmap");
        double[][] a=HistoryPage.viewingHeatmap(base),b=HistoryPage.viewingHeatmap(pending);
        if(a==null||b==null||result.optJSONObject("video_hours")==null)return;
        JSONArray rows=new JSONArray();
        for(int d=0;d<7;d++){
            JSONArray row=new JSONArray();
            for(int h=0;h<24;h++){
                double sum=a[d][h]+b[d][h];
                if(!Double.isFinite(sum))return;
                row.put(sum);
            }
            rows.put(row);
        }
        result.put("video_week_hours",rows);
    }
    private static void addNumbers(JSONObject target,JSONObject source)throws Exception{
        for(java.util.Iterator<String> it=source.keys();it.hasNext();){String k=it.next();double n=source.optDouble(k,0);if(Double.isFinite(n)&&n>=0)target.put(k,target.optDouble(k,0)+n);}
    }
}
