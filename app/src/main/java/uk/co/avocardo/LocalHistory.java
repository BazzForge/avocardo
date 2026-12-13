package uk.co.avocardo;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.DatabaseUtils;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import org.json.JSONObject;

/** Device-only history. This database is never used for uploads or backup. */
final class LocalHistory extends SQLiteOpenHelper {
    static final String ENABLED="local_history_enabled";
    private static final String ALIAS="avocardo_local_history_v1";
    private static final String BINDING="c19cf47d8a09c0aa778eb77bc32abef609de2e064d0832ad8dd6c04c612022e9";
    private static final int MAX_ROWS=50000;
    private static final long DAY_MS=86400000L;
    private static LocalHistory instance;
    private final SecureSettings prefs;
    private final AtomicLong epoch=new AtomicLong();
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(0,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(24));
    private JSONObject anchor;
    private long anchorElapsed,anchorEpoch,lastEnd=-1,lastPrune;
    private int rowsSincePrune;
    private SecretKey cached;
    private volatile boolean failed,deniedAfterFailedWrite;

    static synchronized LocalHistory open(Context context){
        if(instance==null)instance=new LocalHistory(context.getApplicationContext());
        return instance;
    }
    private LocalHistory(Context app){
        super(app,"avocardo_device_history.db",null,1);
        prefs=SecureSettings.open(app);
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onConfigure(SQLiteDatabase db){
        try(Cursor cursor=db.rawQuery("PRAGMA secure_delete=ON",null)){cursor.moveToFirst();}
    }

    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE activity (id TEXT PRIMARY KEY, day_ms INTEGER NOT NULL, sealed BLOB NOT NULL)");
        db.execSQL("CREATE INDEX activity_day ON activity(day_ms)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        throw new IllegalStateException("Unsupported local history schema");
    }

    private synchronized SecretKey key(SQLiteDatabase db,boolean create)throws Exception{
        if(cached!=null)return cached;
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(store.containsAlias(ALIAS)){
            Object existing=store.getKey(ALIAS,null);
            if(!(existing instanceof SecretKey))throw new IllegalStateException("Local history key unavailable");
            return cached=(SecretKey)existing;
        }
        if(!create||DatabaseUtils.longForQuery(db,"SELECT EXISTS(SELECT 1 FROM activity)",null)!=0)
            throw new IllegalStateException("Local history key unavailable");
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build());
        return cached=generator.generateKey();
    }

    void breakCapture(){epoch.incrementAndGet();}
    boolean failed(){return failed;}
    boolean enabled(){return !deniedAfterFailedWrite&&prefs.getBoolean(ENABLED,false);}
    synchronized boolean saveEnabled(boolean enabled){
        if(!enabled)deniedAfterFailedWrite=true;
        breakCapture();
        boolean saved=prefs.edit().putBoolean(ENABLED,enabled).commit();
        deniedAfterFailedWrite=!saved;
        if(!saved&&enabled)prefs.edit().putBoolean(ENABLED,false).apply();
        return saved;
    }

    void offer(MediaListener.Snapshot sample){
        if(!enabled())return;
        if(!ProviderConsent.historyAllowed(prefs,sample.state)){breakCapture();return;}
        long generation=epoch.get();
        JSONObject state=sample.state;
        long captured=sample.capturedElapsed;
        try{worker.execute(()->record(state,captured,generation));}
        catch(java.util.concurrent.RejectedExecutionException full){breakCapture();failed=true;}
    }

    private void record(JSONObject state,long captured,long generation){
        if(generation!=epoch.get()||!enabled())return;
        if(!ProviderConsent.historyAllowed(prefs,state)){anchor=null;return;}
        if(anchorEpoch!=generation){anchor=null;anchorEpoch=generation;}
        JSONObject point=JournalCodec.point(state);
        try{
            byte[] interval=JournalCodec.interval(anchor,point,captured-anchorElapsed,0);
            if(interval!=null)try{append(point,interval);}
                finally{Arrays.fill(interval,(byte)0);}
            anchor=point;
            anchorElapsed=captured;
            failed=false;
        }catch(Exception unavailable){
            anchor=null;
            failed=true;
        }
    }

    private void append(JSONObject point,byte[] interval)throws Exception{
        long from=anchor.getLong("captured_at_ms"),end=point.getLong("captured_at_ms");
        SQLiteDatabase db=getWritableDatabase();
        SecretKey key=key(db,true);
        if(lastEnd<0){
            try(Cursor cursor=db.rawQuery("SELECT id,day_ms,sealed FROM activity ORDER BY day_ms DESC,rowid DESC LIMIT 1",null)){
                lastEnd=cursor.moveToFirst()?decode(cursor,key).getJSONObject("after").getLong("captured_at_ms"):0;
            }
        }
        if(from<lastEnd)return;
        String id=new JSONObject(new String(interval,StandardCharsets.UTF_8)).getString("id");
        long day=utcDay(from);
        byte[] sealed=JournalCodec.seal(key,BINDING,id,day,day+DAY_MS,interval);
        ContentValues row=new ContentValues();
        row.put("id",id);
        row.put("day_ms",day);
        row.put("sealed",sealed);
        long now=System.currentTimeMillis();
        boolean prune=now-lastPrune>3600000L||rowsSincePrune>=128;
        db.beginTransaction();
        try{
            if(prune){
                db.delete("activity","day_ms<?",new String[]{Long.toString(utcDay(now-JournalCodec.MAX_AGE_MS-DAY_MS))});
                db.execSQL("DELETE FROM activity WHERE rowid IN (SELECT rowid FROM activity ORDER BY day_ms DESC,rowid DESC LIMIT -1 OFFSET ?)",new Object[]{MAX_ROWS-128});
            }
            db.insertOrThrow("activity",null,row);
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        if(prune){lastPrune=now;rowsSincePrune=0;}
        lastEnd=end;
        rowsSincePrune++;
    }

    void clear(java.util.function.Consumer<Boolean> result){
        breakCapture();
        try{
            worker.execute(()->{
                try{
                    getWritableDatabase().delete("activity",null,null);
                    lastEnd=-1;
                    anchor=null;
                    failed=false;
                    result.accept(true);
                }catch(Exception unavailable){result.accept(false);}
            });
        }catch(java.util.concurrent.RejectedExecutionException full){result.accept(false);}
    }

    private static long utcDay(long millis){return Math.floorDiv(millis,DAY_MS)*DAY_MS;}

    private static JSONObject decode(Cursor cursor,SecretKey key)throws Exception{
        long day=cursor.getLong(1);
        byte[] plain=JournalCodec.open(key,BINDING,cursor.getString(0),day,day+DAY_MS,cursor.getBlob(2));
        try{return new JSONObject(new String(plain,StandardCharsets.UTF_8));}
        finally{Arrays.fill(plain,(byte)0);}
    }

    JSONObject read(HistoryReport report)throws Exception{
        SQLiteDatabase db=getReadableDatabase();
        if(report.start.isAfter(report.end))return report.json();
        long cutoff=Math.max(report.fromMillis(),System.currentTimeMillis()-JournalCodec.MAX_AGE_MS);
        try(Cursor cursor=db.rawQuery(
                "SELECT id,day_ms,sealed FROM activity WHERE day_ms BETWEEN ? AND ? ORDER BY day_ms,rowid",
                new String[]{Long.toString(utcDay(cutoff-JournalCodec.MAX_GAP_MS)),Long.toString(utcDay(report.untilMillis()-1))})){
            if(!cursor.moveToFirst())return report.json();
            SecretKey key=key(db,false);
            do{
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                JSONObject record=decode(cursor,key);
                JSONObject after=record.getJSONObject("after");
                JSONObject before=record.getJSONObject("before");
                long end=after.getLong("captured_at_ms"),gap=end-before.getLong("captured_at_ms");
                long credited=PlaybackAccounting.creditedMillis(gap,after.getLong("position_ms")-before.getLong("position_ms"),before.getDouble("speed"));
                if(credited>0)report.add(after,"This device",Math.max(cutoff,end-credited),end);
            }while(cursor.moveToNext());
        }
        return report.json();
    }
}
