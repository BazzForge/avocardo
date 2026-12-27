package uk.co.avocardo;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.json.JSONObject;

/** Journal runs exclusively on the existing MQTT worker, except for bounded inbound slots.
 * Live MQTT continues even if the journal is disabled, blocked, or unsupported by HA.
 */
final class OfflineSync {
    private final SharedPreferences prefs;
    private final OfflineJournal store;
    private final String id,base;
    private final Runnable wake;
    private JournalInbox inbox;
    private MqttClient subscribed;
    private volatile String token;
    private String destination,nonce,helloRoute;
    private long boundary,lastHello=-1,lastRecord=-1,lastCapture=-1,anchorElapsed=-1;
    private JSONObject anchor;
    private long lastStatsElapsed=-1, lastPausedCheck=-1;
    private String statsDestination;
    private boolean confirmed;
    private boolean queueKnownEmpty;
    private long lastAcknowledgement=-1;
    long lastAcknowledgement(){return lastAcknowledgement;}
    private static volatile String status="Offline recording off";
    private static volatile long pending=-1,bytes=-1,expired=-1,lastSync=-1;
    OfflineSync(Context context,SharedPreferences prefs,String id,Runnable wake){
        this.prefs=prefs;this.id=id;this.base="avocardo/"+id+"/history/v1";this.wake=wake;
        store=new OfflineJournal(context);
    }
    static String dashboard(){
        String s=status;
        if(s.contains("destination changed"))s="Sync paused — connection settings changed. Review your offline recording settings.";
        else if(s.contains("queue unavailable"))s="Offline recording is unavailable. Try reopening the app.";
        else if(s.contains("enrolled history remains journal-only"))s="Recording paused. New playback won’t be added to household history until you resume.";
        else if(s.contains("journal ready")||s.contains("journal up to date"))s="Offline recording ready";
        else if(s.contains("queue full"))s="Offline storage is full. Review your saved playback before continuing.";
        else if(s.contains("queue blocked")||s.contains("sync blocked"))s="History sync paused. Check Home Assistant approval and connection settings.";
        if(pending<0)return s;
        return s+"\nWaiting to upload: "+pending+" playback records"
            +(expired>0?"\n"+expired+" older records need your attention":"")
            +"\nLast successful upload: "+(lastSync>0?new java.text.SimpleDateFormat("dd MMM HH:mm",java.util.Locale.getDefault()).format(new java.util.Date(lastSync)):"Not yet");
    }
    private boolean opted(){return prefs.getBoolean("offline_journal_enabled",false);}
    private String route(String broker,String username)throws Exception{
        return JournalCodec.destination(id,broker,username,"00000000000000000000000000000000");
    }
    private void stats(long now){
        long elapsed=SystemClock.elapsedRealtime();
        if(lastStatsElapsed>=0&&elapsed-lastStatsElapsed<15000&&java.util.Objects.equals(statsDestination,destination))return;
        lastStatsElapsed=elapsed;
        statsDestination=destination;
        try{
            OfflineJournal.Stats s=store.stats(destination,now);pending=s.count;bytes=s.bytes;expired=s.expired;lastSync=s.lastSync;
            if(s.destinationMismatch)status="Offline queue blocked: destination changed";
        }catch(Exception ignored){pending=bytes=expired=lastSync=-1;status="Offline queue unavailable";}
    }
    private void resetAnchor(){anchor=null;anchorElapsed=-1;lastCapture=-1;}
    private void load(String broker,String username)throws Exception{
        OfflineJournal.Enrollment enrollment=store.readEnrollment(id,broker,username);
        if(enrollment!=null){
            token=enrollment.token;destination=enrollment.destination;boundary=enrollment.boundary;
        }else{token=null;destination=null;boundary=0;}
    }
    void observe(MediaListener.Snapshot sample,boolean monitoring){
        long now=System.currentTimeMillis();
        try{
            boolean recording=opted();
            if(!recording){
                resetAnchor();
                if(!prefs.contains("offline_journal_requested")){
                    status="Offline recording off";lastPausedCheck=-1;return;
                }
                long elapsed=SystemClock.elapsedRealtime();
                if(!MonitoringPolicy.pausedJournalCheckDue(elapsed,lastPausedCheck))return;
                lastPausedCheck=elapsed;
                status="Offline recording paused — enrolled history remains journal-only";
                load(SecureSettings.readMqttString(prefs,"broker","").trim(),SecureSettings.readMqttString(prefs,"username",""));
                // Refresh even if the previous active check was recent.
                lastStatsElapsed=-1;stats(now);
                return;
            }
            lastPausedCheck=-1;
            load(SecureSettings.readMqttString(prefs,"broker","").trim(),SecureSettings.readMqttString(prefs,"username",""));stats(now);
            if(token==null){status="Waiting for Home Assistant approval";resetAnchor();return;}
            status=confirmed?"Offline journal ready":"Recording locally — waiting for sync";
            if(!monitoring||sample==null||!MonitoringPolicy.freshCapture(sample.state.has("captured_at_ms"),sample.capturedElapsed,SystemClock.elapsedRealtime())){resetAnchor();return;}
            if(sample.capturedElapsed==lastCapture)return;
            lastCapture=sample.capturedElapsed;
            if(!ProviderConsent.historyAllowed(prefs,sample.state)){resetAnchor();return;}
            JSONObject point=JournalCodec.point(sample.state);
            if(point==null){anchor=null;anchorElapsed=-1;return;}
            if(anchor!=null){
                long elapsed=sample.capturedElapsed-anchorElapsed;
                byte[] raw=JournalCodec.interval(anchor,point,elapsed,boundary);
                if(raw!=null){
                    // Persist a confirmed interval, even online; HA owns only journal accounting after enrollment.
                    try{store.enqueue(destination,raw,now);if(queueKnownEmpty){queueKnownEmpty=false;lastRecord=-1;}}finally{Arrays.fill(raw,(byte)0);}
                }
            }
            anchor=point;anchorElapsed=sample.capturedElapsed;stats(now);
        }catch(OfflineJournal.Full e){status="Offline queue full — review required";resetAnchor();}
        catch(Exception e){status="Offline queue blocked — check destination, encryption and storage";resetAnchor();}
    }
    private void listen(MqttClient client)throws Exception{
        if(subscribed==client)return;
        disconnected();
        // Each subscription captures only its own inbox, even if the old client
        // invokes a callback after disconnect or a partial subscribe failure.
        JournalInbox generation=new JournalInbox();
        inbox=generation;
        client.subscribe(base+"/welcome",1,(topic,message)->{
            if(generation.offer(false,message.getPayload(),message.isRetained()))wake.run();
        });
        client.subscribe(base+"/+/ack",1,(topic,message)->{
            String t=token;
            if(t!=null&&topic.equals(base+"/"+t+"/ack")&&generation.offer(true,message.getPayload(),message.isRetained()))wake.run();
        });
        subscribed=client;
    }
    void disconnected(){
        if(inbox!=null){inbox.close();inbox=null;}
        subscribed=null;confirmed=false;queueKnownEmpty=false;nonce=null;lastHello=lastRecord=-1;
    }
    void sync(MqttClient client,String broker,String username){
        if(!opted()||!prefs.getBoolean("mqtt_enabled",false)||client==null||!client.isConnected())return;
        if(!broker.equals(SecureSettings.readMqttString(prefs,"broker","").trim())||!username.equals(SecureSettings.readMqttString(prefs,"username","")))return;
        try{
            // Bind the handshake and queue to the authenticated connection's route.
            load(broker,username);
            String connectedRoute=route(broker,username);
            listen(client);
            long elapsed=SystemClock.elapsedRealtime(),now=System.currentTimeMillis();
            byte[] response=inbox.take(false);
            if(response!=null&&nonce!=null){
                JSONObject o=new JSONObject(new String(response,StandardCharsets.UTF_8));
                String received=o.optString("enrollment");
                long b=o.optLong("boundary_ms",0);
                if(o.length()==5&&o.optInt("v")==1&&"enrolled".equals(o.optString("status"))&&nonce.equals(o.optString("nonce"))&&JournalCodec.id(received)&&b>0&&b<=now+5000&&connectedRoute.equals(helloRoute)){
                    if(token!=null&&(!token.equals(received)||boundary!=b))throw new OfflineJournal.Blocked("Server enrollment changed");
                    String bound=JournalCodec.destination(id,broker,username,received);
                    store.bind(bound,received,b);
                    if(token==null){resetAnchor();}
                    token=received;destination=bound;boundary=b;confirmed=true;nonce=null;
                }
            }
            if(!confirmed){
                if(lastHello<0||elapsed-lastHello>=15000){
                    nonce=UUID.randomUUID().toString().replace("-","");helloRoute=connectedRoute;lastHello=elapsed;
                    client.publish(base+"/hello",new JSONObject().put("v",1).put("nonce",nonce).toString().getBytes(StandardCharsets.UTF_8),1,false);
                }
                status="Waiting for compatible Home Assistant History";return;
            }
            byte[] receipt=inbox.take(true);
            if(receipt!=null&&store.acknowledge(destination,receipt,now)){lastRecord=-1;lastStatsElapsed=-1;lastAcknowledgement=elapsed;}
            if(!queueKnownEmpty&&(lastRecord<0||elapsed-lastRecord>=10000)){
                OfflineJournal.Pending next=store.first(destination,now);
                if(next!=null){
                    try{
                        lastRecord=elapsed;client.publish(base+"/"+token+"/record",next.payload,1,false);
                        status="Synchronising history";
                    }finally{next.wipe();}
                }else{queueKnownEmpty=true;status="Offline journal up to date";}
            }
            stats(now);
        }catch(Exception e){status="Offline sync blocked — check History approval, broker ACL and queue";disconnected();}
    }
    void close(){disconnected();store.close();}
}

