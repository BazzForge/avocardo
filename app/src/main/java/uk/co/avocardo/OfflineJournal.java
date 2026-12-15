package uk.co.avocardo;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import org.json.JSONObject;

/** Private SQLite journal. Only encrypted payloads are written to disk.
 * The transport must provide the currently enrolled destination fingerprint.
 * No network, service, permissions or activation side effects in this class.
 */
final class OfflineJournal extends SQLiteOpenHelper {
    static final long MAX_ROWS=100000,MAX_PAYLOAD_BYTES=64L*1024*1024;
    private static final String ALIAS="avocardo_offline_journal_v1";
    static final class Full extends Exception {Full(){super("Offline queue capacity reached");}}
    static final class Blocked extends Exception {Blocked(String message){super(message);}}
    static final class Pending {
        final String id,digest;
        final long start,end;
        final byte[] payload;
        Pending(String id,long start,long end,byte[] payload)throws Exception{
            this.id=id;this.start=start;this.end=end;this.payload=payload;this.digest=JournalCodec.digest(payload);
        }
        void wipe(){Arrays.fill(payload,(byte)0);}
    }
    static final class Stats {
        final long count,bytes,expired,lastSync;
        final boolean destinationMismatch;
        Stats(long count,long bytes,long expired,long lastSync,boolean mismatch){
            this.count=count;this.bytes=bytes;this.expired=expired;this.lastSync=lastSync;destinationMismatch=mismatch;
        }
    }
    OfflineJournal(Context context){super(context.getApplicationContext(),"avocardo_offline_journal.db",null,2);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE pending (seq INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT NOT NULL UNIQUE, destination TEXT NOT NULL, start_ms INTEGER NOT NULL, end_ms INTEGER NOT NULL, sealed BLOB NOT NULL)");
        db.execSQL("CREATE TABLE journal_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
        installCounters(db);
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        if(oldVersion==1&&newVersion==2){installCounters(db);return;}
        throw new IllegalStateException("Unsupported journal schema");
    }
    // SQLiteOpenHelper wraps creation and migration in a transaction.
    // Counters contain only ciphertext sizes and counts, never media or keys.
    private static void installCounters(SQLiteDatabase db){
        db.execSQL("CREATE TABLE journal_totals (id INTEGER PRIMARY KEY CHECK(id=1), rows INTEGER NOT NULL CHECK(rows>=0), bytes INTEGER NOT NULL CHECK(bytes>=0))");
        db.execSQL("INSERT INTO journal_totals SELECT 1,COUNT(*),COALESCE(SUM(length(sealed)),0) FROM pending");
        db.execSQL("CREATE TRIGGER journal_count_insert AFTER INSERT ON pending BEGIN UPDATE journal_totals SET rows=rows+1,bytes=bytes+length(NEW.sealed) WHERE id=1; END");
        db.execSQL("CREATE TRIGGER journal_count_delete AFTER DELETE ON pending BEGIN UPDATE journal_totals SET rows=rows-1,bytes=bytes-length(OLD.sealed) WHERE id=1; END");
        db.execSQL("CREATE TRIGGER journal_count_update AFTER UPDATE OF sealed ON pending BEGIN UPDATE journal_totals SET bytes=bytes-length(OLD.sealed)+length(NEW.sealed) WHERE id=1; END");
        db.execSQL("CREATE INDEX journal_pending_start ON pending(start_ms)");
        db.execSQL("CREATE INDEX journal_pending_destination_start ON pending(destination,start_ms)");
    }
    private static long count(SQLiteDatabase db){return DatabaseUtils.longForQuery(db,"SELECT rows FROM journal_totals WHERE id=1",null);}
    private static long bytes(SQLiteDatabase db){return DatabaseUtils.longForQuery(db,"SELECT bytes FROM journal_totals WHERE id=1",null);}
    private static String meta(SQLiteDatabase db,String key){
        try(Cursor c=db.rawQuery("SELECT value FROM journal_meta WHERE key=?",new String[]{key})){return c.moveToFirst()?c.getString(0):null;}
    }
    private static void putMeta(SQLiteDatabase db,String key,String value){
        ContentValues v=new ContentValues();v.put("key",key);v.put("value",value);
        if(db.insertWithOnConflict("journal_meta",null,v,SQLiteDatabase.CONFLICT_REPLACE)<0)throw new IllegalStateException("Journal metadata not saved");
    }
    private SecretKey key(SQLiteDatabase db,boolean create)throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS)){
            java.security.Key k=ks.getKey(ALIAS,null);if(!(k instanceof SecretKey))throw new Blocked("Journal key unavailable");return (SecretKey)k;
        }
        if(!create||count(db)>0)throw new Blocked("Journal encryption key unavailable");
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setRandomizedEncryptionRequired(true).build());
        return generator.generateKey();
    }
    private static void verifyDestination(SQLiteDatabase db,String destination)throws Blocked{
        if(!JournalCodec.binding(destination))throw new Blocked("Invalid journal destination");
        String bound=meta(db,"destination");
        if(bound==null||!bound.equals(destination))throw new Blocked("Journal destination not enrolled");
    }
    // Called only after the explicit, server-committed activation handshake.
    synchronized void bind(String destination,String enrollment,long boundary)throws Exception{
        if(!JournalCodec.binding(destination)||!JournalCodec.id(enrollment)||boundary<=0)throw new Blocked("Invalid enrollment");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            String existing=meta(db,"destination");
            if(existing!=null&&(!existing.equals(destination)||!enrollment.equals(meta(db,"enrollment"))||!Long.toString(boundary).equals(meta(db,"boundary"))))throw new Blocked("Existing journal enrollment must be resolved first");
            if(existing==null&&count(db)>0)throw new Blocked("Unbound records require recovery");
            key(db,true);putMeta(db,"destination",destination);putMeta(db,"enrollment",enrollment);putMeta(db,"boundary",Long.toString(boundary));
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    // Read all three immutable enrollment fields from one SQLite snapshot.
    // No persistent cache: every observation and sync still checks the stored
    // destination, and queue writes and ACKs retain independent validation.
    static final class Enrollment {
        final String token,destination;
        final long boundary;
        Enrollment(String token,String destination,long boundary){
            this.token=token;this.destination=destination;this.boundary=boundary;
        }
    }
    synchronized Enrollment readEnrollment(String id,String broker,String username)throws Exception{
        String token=null,bound=null,activation=null;
        try(Cursor c=getReadableDatabase().rawQuery(
            "SELECT key,value FROM journal_meta WHERE key IN ('enrollment','destination','boundary')",null)){
            while(c.moveToNext()){
                switch(c.getString(0)){
                    case "enrollment": token=c.getString(1);break;
                    case "destination": bound=c.getString(1);break;
                    case "boundary": activation=c.getString(1);break;
                }
            }
        }
        if(token==null&&bound==null&&activation==null)return null;
        if(!JournalCodec.id(token)||!JournalCodec.binding(bound)||activation==null)
            throw new Blocked("Incomplete journal enrollment");
        String expected=JournalCodec.destination(id,broker,username,token);
        if(!bound.equals(expected))throw new Blocked("Journal destination not enrolled");
        long boundary=Long.parseLong(activation);
        if(boundary<=0)throw new Blocked("Invalid activation boundary");
        return new Enrollment(token,bound,boundary);
    }
    synchronized boolean canChangeIdentity(){
        SQLiteDatabase db=getReadableDatabase();
        return count(db)==0&&meta(db,"destination")==null&&meta(db,"enrollment")==null&&meta(db,"boundary")==null;
    }
    synchronized String enrollment(){return meta(getReadableDatabase(),"enrollment");}
    synchronized long lastSync(){String value=meta(getReadableDatabase(),"last_sync");return value==null?0:Long.parseLong(value);}
    synchronized long boundary(String destination)throws Exception{
        SQLiteDatabase db=getReadableDatabase();verifyDestination(db,destination);return Long.parseLong(meta(db,"boundary"));
    }
    synchronized void enqueue(String destination,byte[] payload,long now)throws Exception{
        if(payload==null||payload.length==0||payload.length>JournalCodec.MAX_BYTES)throw new IllegalArgumentException("Invalid journal payload");
        JSONObject o=new JSONObject(new String(payload,java.nio.charset.StandardCharsets.UTF_8));
        String id=o.getString("id");
        long start=o.getJSONObject("before").getLong("captured_at_ms"),end=o.getJSONObject("after").getLong("captured_at_ms");
        if(o.getInt("v")!=1||!JournalCodec.id(id)||start<now-JournalCodec.MAX_AGE_MS||end>now+5000||end<=start||end-start>JournalCodec.MAX_GAP_MS)throw new Blocked("Invalid record time or identity");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            verifyDestination(db,destination);
            long boundary=Long.parseLong(meta(db,"boundary"));
            String previousEnd=meta(db,"last_enqueued_end");
            if(start<boundary||previousEnd!=null&&start<Long.parseLong(previousEnd))throw new Blocked("Out of order local record");
            if(count(db)>=MAX_ROWS||bytes(db)+payload.length+28>MAX_PAYLOAD_BYTES)throw new Full();
            byte[] encrypted=JournalCodec.seal(key(db,true),destination,id,start,end,payload);
            ContentValues v=new ContentValues();v.put("id",id);v.put("destination",destination);v.put("start_ms",start);v.put("end_ms",end);v.put("sealed",encrypted);
            db.insertOrThrow("pending",null,v);
            putMeta(db,"last_enqueued_end",Long.toString(end));
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    synchronized Pending first(String destination,long now)throws Exception{
        SQLiteDatabase db=getReadableDatabase();verifyDestination(db,destination);
        return firstMatching(db,destination,now,null);
    }
    private Pending firstMatching(SQLiteDatabase db,String destination,long now,String expectedId)throws Exception{
        try(Cursor c=db.rawQuery("SELECT id,destination,start_ms,end_ms,sealed FROM pending ORDER BY seq LIMIT 1",null)){
            if(!c.moveToFirst())return null;
            String id=c.getString(0);long start=c.getLong(2),end=c.getLong(3);
            if(!destination.equals(c.getString(1)))throw new Blocked("Journal destination changed");
            // A delayed receipt for another record cannot acknowledge the FIFO
            // head. Avoid decrypting that unrelated record.
            if(expectedId!=null&&!expectedId.equals(id))return null;
            // Never silently purge expired records or skip the FIFO head.
            if(start<now-JournalCodec.MAX_AGE_MS||end>now+5000)throw new Blocked("Queued record outside retention or clock bounds");
            byte[] plain=JournalCodec.open(key(db,false),destination,id,start,end,c.getBlob(4));
            try{return new Pending(id,start,end,plain);}catch(Exception e){Arrays.fill(plain,(byte)0);throw e;}
        }
    }
    synchronized boolean acknowledge(String destination,byte[] ack,long now)throws Exception{
        JournalCodec.Receipt receipt=JournalCodec.receipt(ack);
        if(receipt==null)return false;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            verifyDestination(db,destination);
            Pending p=firstMatching(db,destination,now,receipt.id);
            if(p==null)return false;
            try{
                if(!receipt.digest.equals(p.digest))return false;
                if(db.delete("pending","id=? AND destination=?",new String[]{p.id,destination})!=1)throw new Blocked("Queue acknowledgement not persisted");
                putMeta(db,"last_sync",Long.toString(now));
                db.setTransactionSuccessful();return true;
            }finally{p.wipe();}
        }finally{db.endTransaction();}
    }
    JSONObject pendingOverview(String destination,long boundary,long watermark,String entity,HistoryReport report,boolean titles)throws Exception{
        SQLiteDatabase db=getReadableDatabase();
        verifyDestination(db,destination);
        if(boundary!=Long.parseLong(meta(db,"boundary"))||watermark<boundary)
            throw new Blocked("Snapshot enrollment mismatch");
        long now=System.currentTimeMillis();
        long first=Math.max(Math.max(report.fromMillis()-JournalCodec.MAX_GAP_MS,now-JournalCodec.MAX_AGE_MS),watermark);
        try(Cursor c=db.rawQuery("SELECT id,start_ms,end_ms,sealed FROM pending WHERE destination=? AND start_ms>=? AND start_ms<? AND end_ms<=? ORDER BY seq",
            new String[]{destination,Long.toString(first),Long.toString(report.untilMillis()),Long.toString(now+5000)})){
            if(!c.moveToFirst())return report.json();
            SecretKey k=key(db,false);
            do{
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                long start=c.getLong(1),end=c.getLong(2);
                byte[] plain=JournalCodec.open(k,destination,c.getString(0),start,end,c.getBlob(3));
                try{
                    JSONObject row=new JSONObject(new String(plain,java.nio.charset.StandardCharsets.UTF_8));
                    JSONObject a=row.getJSONObject("before"),b=row.getJSONObject("after");
                    long credited=PlaybackAccounting.creditedMillis(end-start,b.getLong("position_ms")-a.getLong("position_ms"),a.getDouble("speed"));
                    if(credited>0){
                        report.add(b,entity,end-credited,end,titles);
                    }
                }finally{Arrays.fill(plain,(byte)0);}
            }while(c.moveToNext());
        }
        return report.json();
    }
    synchronized long discardPending(String destination)throws Exception{
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            verifyDestination(db,destination);
            long count=db.delete("pending",null,null);
            // Preserve enrollment and timestamp watermark; never fall back to live accounting.
            db.setTransactionSuccessful();return count;
        }finally{db.endTransaction();}
    }
    synchronized Stats stats(String destination,long now){
        SQLiteDatabase db=getReadableDatabase();
        // One consistent snapshot, rather than four independent reads.
        // Avoid touching the pending index at all when the queue is empty.
        try(Cursor totals=db.rawQuery(
            "SELECT rows,bytes,CASE WHEN rows=0 THEN 0 ELSE (SELECT COUNT(*) FROM pending WHERE start_ms<?) END,"
            +"(SELECT value FROM journal_meta WHERE key='destination'),"
            +"(SELECT value FROM journal_meta WHERE key='last_sync') FROM journal_totals WHERE id=1",
            new String[]{Long.toString(now-JournalCodec.MAX_AGE_MS)})){
            if(!totals.moveToFirst())throw new IllegalStateException("Missing journal totals");
            String bound=totals.getString(3),sync=totals.getString(4);
            return new Stats(totals.getLong(0),totals.getLong(1),totals.getLong(2),
                sync==null?0:Long.parseLong(sync),bound!=null&&!bound.equals(destination));
        }
    }
}
