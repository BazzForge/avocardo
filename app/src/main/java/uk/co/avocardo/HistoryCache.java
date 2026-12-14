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

/** One bounded, encrypted unfiltered current-week household snapshot.
 * No separate device history is ever added to household accounting. */
final class HistoryCache {
    static final String AUTO="history_auto_download";
    private static final String ALIAS="avocardo_household_history_v1";
    private static final int MAX=1048576;
    static Map<String,String> week(){Map<String,String> q=new LinkedHashMap<>();q.put("period","week");return q;}
    static boolean isWeek(Map<String,String> q){return q.size()==1&&"week".equals(q.get("period"));}
    static String route(Context context)throws Exception{
        SecureSettings prefs=SecureSettings.open(context);
        if(!prefs.ready()||!prefs.getBoolean("mqtt_enabled",false))throw new IllegalStateException("MQTT unavailable");
        synchronized(prefs){
            return JournalCodec.digest(new JSONArray(Arrays.asList(MqttBridge.deviceId(prefs),prefs.getString("broker","").trim(),
                prefs.getString("username",""),prefs.getString("password",""))).toString().getBytes(StandardCharsets.UTF_8));
        }
    }
    private static AtomicFile file(Context c){return new AtomicFile(new File(c.getNoBackupFilesDir(),"avocardo_week_history.enc"));}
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
    private static final HistorySnapshotPolicy ordering=new HistorySnapshotPolicy();
    static HistorySnapshotPolicy.Ticket begin(){return ordering.begin(System.currentTimeMillis());}
    static synchronized void clear(Context c){ordering.clear();file(c).delete();}
    static synchronized void save(Context c,String binding,JSONObject report,HistorySnapshotPolicy.Ticket ticket)throws Exception{
        HistorySnapshotPolicy.checkCancelled();
        if(!ordering.maySave(ticket))return;
        if(!binding.equals(route(c)))throw new IllegalStateException("MQTT route changed");
        byte[] plain=new JSONObject().put("saved_ms",System.currentTimeMillis()).put("request_started_ms",ticket.startedMs).put("report",report).toString().getBytes(StandardCharsets.UTF_8);
        if(plain.length>MAX){Arrays.fill(plain,(byte)0);throw new IllegalArgumentException("History snapshot too large");}
        AtomicFile file=file(c);FileOutputStream out=null;
        try{
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,key(!file.getBaseFile().exists()));
            cipher.updateAAD(binding.getBytes(StandardCharsets.UTF_8));
            byte[] sealed=cipher.doFinal(plain);
            if(cipher.getIV().length!=12)throw new IllegalStateException("Invalid IV");
            out=file.startWrite();out.write(cipher.getIV());out.write(sealed);
            HistorySnapshotPolicy.checkCancelled();
            if(!binding.equals(route(c)))throw new IllegalStateException("MQTT route changed");
            file.finishWrite(out);out=null;ordering.saved(ticket);
        }finally{if(out!=null)file.failWrite(out);Arrays.fill(plain,(byte)0);}
    }
    static synchronized JSONObject load(Context c,String binding)throws Exception{
        AtomicFile file=file(c);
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
        cipher.updateAAD(binding.getBytes(StandardCharsets.UTF_8));
        byte[] plain=cipher.doFinal(sealed,12,sealed.length-12);
        try{
            JSONObject envelope=new JSONObject(new String(plain,StandardCharsets.UTF_8));
            JSONObject report=envelope.getJSONObject("report");
            ZoneId zone=ZoneId.of(report.getString("zone"));
            LocalDate today=LocalDate.now(zone),end=LocalDate.parse(report.getString("to"));
            if(end.isAfter(today)||!end.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).equals(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))))return null;
            HistorySnapshotPolicy.checkCancelled();
            if(!binding.equals(route(c)))return null;
            return report.put("cached_ms",envelope.getLong("saved_ms")).put("request_started_ms",envelope.optLong("request_started_ms",0));
        }finally{Arrays.fill(plain,(byte)0);}
    }
    static JSONObject fetch(Context c,Map<String,String> query)throws Exception{
        HistorySnapshotPolicy.checkCancelled();
        String binding=route(c);
        JSONObject report=null;
        HistorySnapshotPolicy.Ticket ticket=begin();
        try{
            report=MqttBridge.readHousehold(query);
            HistorySnapshotPolicy.checkCancelled();
            if(!binding.equals(route(c)))throw new IllegalStateException("MQTT route changed");
            if(isWeek(query))try{save(c,binding,report,ticket);}catch(Exception failure){HistorySnapshotPolicy.rethrowCancellation(failure);report.put("cache_unavailable",true);}
            report.put("downloaded_ms",System.currentTimeMillis()).put("request_started_ms",ticket.startedMs);
        }catch(Exception failure){
            HistorySnapshotPolicy.rethrowCancellation(failure);
            if(!isWeek(query))throw failure;
            report=load(c,binding);
            if(report==null)throw failure;
        }
        if(!binding.equals(route(c)))throw new IllegalStateException("MQTT route changed");
        JSONObject merged;
        try{merged=mergePending(c,binding,report,query);}catch(Exception failure){
            HistorySnapshotPolicy.rethrowCancellation(failure);
            merged=report.put("pending_unavailable",true);
        }
        // Even the degraded result must belong to the current account.
        HistorySnapshotPolicy.checkCancelled();
        if(!binding.equals(route(c)))throw new IllegalStateException("MQTT route changed");
        return merged;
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
        if(isWeek(query)&&base.has("cached_ms"))last=today;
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
