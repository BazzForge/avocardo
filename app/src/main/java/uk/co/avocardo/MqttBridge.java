package uk.co.avocardo;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import java.util.concurrent.atomic.AtomicBoolean;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.json.JSONObject;
import org.json.JSONArray;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

final class MqttBridge {
    private static volatile MqttBridge active;
    private final SharedPreferences prefs;
    private final ScheduledThreadPoolExecutor worker=createWorker();
    private static ScheduledThreadPoolExecutor createWorker(){
        ScheduledThreadPoolExecutor executor=new ScheduledThreadPoolExecutor(1);
        executor.setRemoveOnCancelPolicy(true);
        executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        executor.setContinueExistingPeriodicTasksAfterShutdownPolicy(false);
        return executor;
    }
    private final AtomicBoolean closed=new AtomicBoolean(false),kickPending=new AtomicBoolean(false),routeChanged=new AtomicBoolean(false),waitingForCapture=new AtomicBoolean(false);
    private final ConnectivityManager connectivity;
    private final MqttNetworkAccess networkAccess;
    private boolean networkRulePaused;
    private volatile MqttNetworkPolicy.Decision networkRuleDecision=MqttNetworkPolicy.Decision.UNRESTRICTED;
    private static final java.util.concurrent.atomic.AtomicLong networkRulePauses=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong networkRuleResumes=new java.util.concurrent.atomic.AtomicLong();
    private final Context appContext;
    private final android.os.PowerManager power;
    private final boolean handheld;
    private final MqttStandbyRecovery standbyRecovery=new MqttStandbyRecovery();
    private volatile boolean slowFallback;
    // Auto-history already admits at most one job. Let its idle thread retire.
    private final ExecutorService historyWorker=new ThreadPoolExecutor(0,1,30L,TimeUnit.SECONDS,
        new ArrayBlockingQueue<Runnable>(1),r->new Thread(r,"avocardo-history-sync"));
    private final AtomicBoolean historyDownload=new AtomicBoolean(false);
    private long lastHistoryDownload=-1;
    private volatile boolean historyRefreshPending;
    private volatile long lastHistoryAck=-1;
    private boolean callbackRegistered=false;
    private long lastRouteRecovery=-1,lastCaptureRefresh=-1;
    private static volatile int networkEvents=0;
    private static volatile boolean networkCallbackActive=false;
    private void usableRoute(){
        if(closed.get())return;
        routeChanged.set(true);
        // A resumed network can arrive before the next media capture after sleep.
        // Ask the existing listener for a fresh observation, never fabricate one.
        MediaListener.refreshCapture();
        kick();
    }
    private final ConnectivityManager.NetworkCallback networkCallback=new ConnectivityManager.NetworkCallback(){
        // Network callbacks are serialized by the platform. Track a real blocked
        // to unblocked transition, not the initial "unblocked" callback on arrival.
        private Network blockedNetwork,capabilityNetwork;
        private boolean vpnRoute,wifiRoute;
        @Override public void onCapabilitiesChanged(Network network,android.net.NetworkCapabilities caps){
            boolean vpn=caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN);
            boolean wifi=caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI);
            boolean changed=network.equals(capabilityNetwork)&&(vpn!=vpnRoute||wifi!=wifiRoute);
            capabilityNetwork=network;vpnRoute=vpn;wifiRoute=wifi;
            if(changed&&prefs.getBoolean(MqttNetworkPolicy.RESTRICT,false))usableRoute();
        }
        @Override public void onAvailable(Network network){networkEvents++;blockedNetwork=null;usableRoute();}
        @Override public void onLost(Network network){networkEvents++;if(network.equals(blockedNetwork))blockedNetwork=null;kick();}
        @Override public void onBlockedStatusChanged(Network network,boolean blocked){
            if(blocked){blockedNetwork=network;return;}
            if(network.equals(blockedNetwork)){blockedNetwork=null;networkEvents++;usableRoute();}
        }
    };
    private void kick(){
        if(closed.get()||!kickPending.compareAndSet(false,true))return;
        try{worker.execute(()->{kickPending.set(false);if(!closed.get())cycle();});}catch(RejectedExecutionException ignored){kickPending.set(false);}
    }
    private final String id, base;
    private final OfflineSync journal;
    private volatile MediaListener.Snapshot snapshot;
    private volatile boolean enabled=false;
    private volatile MqttClient client,retiringClient;
    private int retiredCleanupFailures;
    private long retiredCleanupDue;
    private final DiscoveryRecovery discoveryRecovery=new DiscoveryRecovery();
    private volatile boolean locatorSubscribed;
    private volatile boolean availabilityOnline;
    private boolean staleAdvertised,staleEpisodeActive;
    private long idleResumeDeadline=-1;
    private ScheduledFuture<?> idleResumeCheck;
    private Boolean locatorDiscovered;
    private final android.os.Handler locatorHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private List<String> configuration;
    private byte[] lastArtwork,lastPlexShow,lastPlexSeason;
    private boolean artworkSent=false;
    private String lastState="", lastSemantic="";
    private MediaListener.Snapshot encodedSnapshot;
    private String encodedState="",encodedSemantic="";
    private long nextRetry=0;
    private int failures=0;
    private boolean noNetworkPreviously=false;
    private static volatile int connectionCount=0;
    private static final java.util.concurrent.atomic.AtomicLong connectAttempts=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong transportLosses=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong cycleFailures=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong preservedRoutes=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong staleEpisodes=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong suspendStaleEpisodes=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong missingCaptureEpisodes=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong idleResumeGraces=new java.util.concurrent.atomic.AtomicLong(),idleResumeRecovered=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong artworkClearsSkipped=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong bridgePublishes=new java.util.concurrent.atomic.AtomicLong(),bridgePayloadBytes=new java.util.concurrent.atomic.AtomicLong(),bridgeArtworkPublishes=new java.util.concurrent.atomic.AtomicLong(),bridgeAvailabilityPublishes=new java.util.concurrent.atomic.AtomicLong(),bridgeDiscoveryPublishes=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong noNetworkDisconnects=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong statePublishes=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong discoveryRuns=new java.util.concurrent.atomic.AtomicLong();
    private static volatile long lastSentWall=0;
    private static volatile String lastError="";
    private static volatile String lastTransportLoss="None",lastCycleFailure="None";
    private static volatile long lastTransportLossWall=0,lastCycleFailureWall=0;
    private static final java.util.concurrent.atomic.AtomicLong discoverySkipped=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong workerCycles=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong standbyLossHolds=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong standbyDeferredReconnects=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong standbyHistoryDeferrals=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong forcedClientCloses=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong clientCleanupFailures=new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong cleanupRetries=new java.util.concurrent.atomic.AtomicLong(),cleanupRecoveries=new java.util.concurrent.atomic.AtomicLong();
    private static volatile String lastCleanupFailure="None";
    private static volatile long lastCleanupFailureWall;
    private long lastPublish=0;
    // No exception messages, stack traces, endpoints, credentials or device IDs.
    // Standard exception categories and Paho numeric codes survive recovery.
    static String safeFailure(Throwable failure){
        if(failure==null)return "Unknown";
        StringBuilder category=new StringBuilder();
        for(int depth=0;failure!=null&&depth<4;depth++){
            if(depth>0)category.append(" / ");
            if(failure instanceof MqttException)category.append("MQTT ").append(((MqttException)failure).getReasonCode());
            else if(failure instanceof java.net.SocketTimeoutException)category.append("SocketTimeoutException");
            else if(failure instanceof java.net.ConnectException)category.append("ConnectException");
            else if(failure instanceof java.net.UnknownHostException)category.append("UnknownHostException");
            else if(failure instanceof java.net.SocketException)category.append("SocketException");
            else if(failure instanceof java.io.EOFException)category.append("EOFException");
            else if(failure instanceof javax.net.ssl.SSLException)category.append("SSLException");
            else if(failure instanceof java.io.IOException)category.append("IOException");
            else if(failure instanceof SecurityException)category.append("SecurityException");
            else category.append("OtherException");
            Throwable next=failure.getCause();
            if(next==failure)break;
            failure=next;
        }
        return category.toString();
    }
    MqttBridge(Context context){
        appContext=context.getApplicationContext();
        power=context.getSystemService(android.os.PowerManager.class);
        android.content.pm.PackageManager pm=context.getPackageManager();
        handheld=pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN)
            &&!pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
            &&!pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TELEVISION);
        prefs=SecureSettings.open(context);
        id=deviceId(prefs);
        base="avocardo/"+id;
        journal=new OfflineSync(context,prefs,id,this::kick);
        connectivity=context.getSystemService(ConnectivityManager.class);
        networkAccess=new MqttNetworkAccess(context,this::kick);
        if(connectivity!=null)try{connectivity.registerDefaultNetworkCallback(networkCallback);callbackRegistered=true;networkCallbackActive=true;}catch(Exception ignored){}
        active=this;
        worker.execute(this::scheduledCycle);
    }
    private static boolean emptyIdle(MediaListener.Snapshot value){
        return value!=null&&MqttStandbyRecovery.emptyIdle(value.state.optString("state"),value.state.optInt("session_count",-1));
    }
    private boolean standbyIdle(MediaListener.Snapshot value){
        try{return handheld&&power!=null&&!power.isInteractive()&&emptyIdle(value);}
        catch(RuntimeException unavailable){return false;}
    }
    private void scheduledCycle(){
        if(closed.get())return;
        cycle();
        if(closed.get())return;
        long delay=3000L;
        boolean standby=false;
        try{
            long now=android.os.SystemClock.elapsedRealtime();
            MediaListener.Snapshot s=snapshot;
            if(enabled&&s!=null&&s.state.has("captured_at_ms")&&now>=s.capturedElapsed){
                standby=standbyIdle(s);
                MqttClient current=client;
                boolean healthyIdle=handheld&&power!=null&&power.isInteractive()&&emptyIdle(s)
                    &&callbackRegistered&&current!=null&&current.isConnected()&&availabilityOnline;
                delay=MqttStandbyRecovery.fallbackDelay(standby,healthyIdle,prefs.getBoolean("offline_journal_enabled",false),
                    now-s.capturedElapsed,availabilityOnline,now-lastPublish,Math.max(0,nextRetry-now),standbyRecovery.remaining(now),blankIdle(s));
            }
        }catch(RuntimeException unavailable){delay=3000L;}
        // Only a standby-to-foreground transition needs the extra immediate
        // kick; an already interactive empty capture must not negate pacing.
        slowFallback=standby&&delay>3000L;
        // Exactly one fallback chain on the existing worker. Network, birth,
        // journal and playback events may kick an independent immediate cycle.
        try{worker.schedule(this::scheduledCycle,delay,TimeUnit.MILLISECONDS);}
        catch(RejectedExecutionException ignored){}
    }
    static String deviceId(SharedPreferences prefs){
        synchronized(prefs){
            String stored=prefs.getString("device_id",null);
            if(validDeviceId(stored))return stored;
            String generated="ac_"+UUID.randomUUID().toString().replace("-","").substring(0,16);
            if(!prefs.edit().putString("device_id",generated).commit())
                throw new IllegalStateException("MQTT device ID could not be saved");
            return generated;
        }
    }
    static boolean validDeviceId(String id){
        return id!=null&&id.matches("(?:ac|mb)_[0-9a-f]{16}");
    }
    String identity(){return id;}
    static void appendHealth(JSONObject o){
        try{o.put("monitoring_mqtt_connections",connectionCount).put("monitoring_mqtt_network_events",networkEvents)
            .put("monitoring_mqtt_network_callback",networkCallbackActive).put("monitoring_mqtt_last_error",lastError);}catch(Exception ignored){}
    }
    static void networkRuleChanged(){MqttBridge a=active;if(a!=null)a.kick();}
    static String networkRuleStatus(){MqttBridge a=active;return a==null?"Worker unavailable":a.networkRuleDecision.label;}
    private boolean routeAllowed(){return networkAccess.decision(prefs).allowed;}
    private boolean pauseForNetwork(){
        MqttNetworkPolicy.Decision decision=networkAccess.decision(prefs);
        networkRuleDecision=decision;
        if(decision.allowed)return false;
        if(!networkRulePaused){networkRulePaused=true;networkRulePauses.incrementAndGet();}
        if(client!=null)disconnect(false);
        lastError="";
        MediaListener.mqttStatus="Offline · network restriction · "+decision.label;
        return true;
    }
    static JSONObject performanceCounters(){
        JSONObject o=new JSONObject();
        try{
            o.put("connect_attempts",connectAttempts.get()).put("transport_losses",transportLosses.get())
                .put("cycle_failures",cycleFailures.get()).put("preserved_routes",preservedRoutes.get())
                .put("stale_episodes",staleEpisodes.get()).put("suspend_stale_episodes",suspendStaleEpisodes.get())
                .put("missing_capture_episodes",missingCaptureEpisodes.get()).put("no_network_disconnects",noNetworkDisconnects.get())
                .put("idle_resume_graces",idleResumeGraces.get()).put("idle_resume_recovered",idleResumeRecovered.get()).put("artwork_clears_skipped",artworkClearsSkipped.get())
                .put("bridge_publishes",bridgePublishes.get()).put("bridge_payload_bytes",bridgePayloadBytes.get()).put("bridge_artwork_publishes",bridgeArtworkPublishes.get()).put("bridge_availability_publishes",bridgeAvailabilityPublishes.get()).put("bridge_discovery_publishes",bridgeDiscoveryPublishes.get())
                .put("state_publishes",statePublishes.get()).put("discovery_runs",discoveryRuns.get())
                .put("last_error",lastError.isEmpty()?"None":lastError)
                .put("last_transport_loss",lastTransportLoss).put("last_transport_loss_utc_ms",lastTransportLossWall)
                .put("last_cycle_failure",lastCycleFailure).put("last_cycle_failure_utc_ms",lastCycleFailureWall)
                .put("discovery_skipped",discoverySkipped.get())
                .put("worker_cycles",workerCycles.get()).put("standby_loss_holds",standbyLossHolds.get())
                .put("standby_deferred_reconnects",standbyDeferredReconnects.get())
                .put("standby_history_deferrals",standbyHistoryDeferrals.get())
                .put("network_rule_pauses",networkRulePauses.get()).put("network_rule_resumes",networkRuleResumes.get())
                .put("network_rule_status",networkRuleStatus())
                .put("forced_client_closes",forcedClientCloses.get()).put("client_cleanup_failures",clientCleanupFailures.get())
                .put("client_cleanup_retries",cleanupRetries.get()).put("client_cleanup_recoveries",cleanupRecoveries.get())
                .put("last_client_cleanup_failure",lastCleanupFailure).put("last_client_cleanup_failure_utc_ms",lastCleanupFailureWall);
            MqttBridge a=active;MqttClient c=a==null?null:a.client;
            o.put("transport_connected",c!=null&&c.isConnected()).put("availability_online",a!=null&&a.availabilityOnline)
                .put("client_retirement_pending",a!=null&&a.retiringClient!=null);
        }catch(Exception ignored){}
        return o;
    }
    static JSONObject diagnostics(){JSONObject o=new JSONObject();try{o.put("status",MediaListener.mqttStatus);o.put("connections_this_process",connectionCount);o.put("last_successful_state_publish_ms",lastSentWall==0?JSONObject.NULL:lastSentWall);o.put("last_error",lastError);}catch(Exception ignored){}return o;}
    void offer(MediaListener.Snapshot value,boolean on){
        if(closed.get())return;
        MediaListener.Snapshot previous=snapshot;boolean wasEnabled=enabled;
        snapshot=value;enabled=on;
        boolean freshRequested=MonitoringPolicy.wakeAfterCapture(waitingForCapture,on,value!=null&&value.state.has("captured_at_ms"));
        // Do not make every idle capture an MQTT cycle. A transition, a new
        // fresh sample awaiting recovery, or wake from a slow fallback is immediate.
        if(freshRequested||wasEnabled!=on||emptyIdle(previous)!=emptyIdle(value)
            ||slowFallback&&!standbyIdle(value))kick();
    }
    private static boolean explicitlyBlankIdle(JSONObject s){
        return MqttStandbyRecovery.emptyIdle(s.optString("state"),s.optInt("session_count",-1))
            &&s.optString("app","").isEmpty()&&s.optString("title","").isEmpty()
            &&!s.optBoolean("artwork_available")&&!s.optBoolean("plex_show_artwork_available")&&!s.optBoolean("plex_season_artwork_available");
    }
    private static boolean blankIdle(MediaListener.Snapshot s){
        return s!=null&&explicitlyBlankIdle(s.state)&&s.artwork==null&&s.plexShowArtwork==null&&s.plexSeasonArtwork==null;
    }
    private boolean knownBlankIdle(MediaListener.Snapshot stale){
        if(stale==null||!artworkSent||lastArtwork!=null||lastPlexShow!=null||lastPlexSeason!=null
            ||stale.artwork!=null||stale.plexShowArtwork!=null||stale.plexSeasonArtwork!=null||lastState.isEmpty())return false;
        try{return explicitlyBlankIdle(stale.state)&&explicitlyBlankIdle(new JSONObject(lastState));}
        catch(Exception unavailable){return false;}
    }
    private void cancelIdleResume(){
        idleResumeDeadline=-1;
        if(idleResumeCheck!=null){idleResumeCheck.cancel(false);idleResumeCheck=null;}
    }
    private void clearStaleArtwork(String topic,byte[] previous)throws Exception{
        if(MonitoringPolicy.needsPlaceholder(artworkSent,previous))send(base+topic,MediaListener.placeholder(),true);
        else artworkClearsSkipped.incrementAndGet();
    }
    private void awaitFreshCapture(long now,MediaListener.Snapshot stale)throws Exception{
        waitingForCapture.set(true);
        long awake=android.os.SystemClock.uptimeMillis();
        boolean suspended=stale!=null&&MonitoringPolicy.staleAfterSuspend(stale.state.has("captured_at_ms"),stale.capturedElapsed,stale.capturedUptime,now,awake);
        boolean first=!staleEpisodeActive;
        if(first){
            staleEpisodeActive=true;staleEpisodes.incrementAndGet();
            if(stale==null||!stale.state.has("captured_at_ms"))missingCaptureEpisodes.incrementAndGet();
            else if(suspended)suspendStaleEpisodes.incrementAndGet();
        }
        // Do not repeat a refresh just because Android suspended the CPU.
        if(MonitoringPolicy.captureRefreshDue(awake,lastCaptureRefresh)){
            lastCaptureRefresh=awake;MediaListener.refreshCapture();
        }
        // Request first, then give a known empty, already advertised handset
        // one bounded opportunity to recover after suspend. No stale state is sent.
        boolean eligible=MonitoringPolicy.idleResumeEligible(standbyIdle(stale),suspended,knownBlankIdle(stale),client!=null&&client.isConnected()&&availabilityOnline&&!staleAdvertised,MediaListener.listenerReady);
        if(first&&eligible){
            idleResumeDeadline=now+MonitoringPolicy.IDLE_RESUME_GRACE_MS;
            idleResumeGraces.incrementAndGet();
            // One cancellable, worker-confined deadline; no repeating timer or wake lock.
            idleResumeCheck=worker.schedule(()->{idleResumeCheck=null;if(!closed.get()&&idleResumeDeadline>=0)cycle();},MonitoringPolicy.IDLE_RESUME_GRACE_MS,TimeUnit.MILLISECONDS);
        }
        if(eligible&&MonitoringPolicy.idleResumePending(now,idleResumeDeadline)){
            MediaListener.mqttStatus="Waiting briefly for fresh idle capture";return;
        }
        cancelIdleResume();
        // Stale playback is not a transport failure. Mark the device offline
        // and clear retained playback once, without tearing down its socket.
        if(client!=null&&client.isConnected()&&!staleAdvertised){
            availabilityOnline=false;
            send(base+"/availability","offline",true);
            send(base+"/state","{}",true);
            clearStaleArtwork("/artwork",lastArtwork);
            clearStaleArtwork("/plex_show_artwork",lastPlexShow);
            clearStaleArtwork("/plex_season_artwork",lastPlexSeason);
            staleAdvertised=true;
            // All three retained slots are now confirmed blank on this socket.
            artworkSent=true;lastArtwork=null;lastPlexShow=null;lastPlexSeason=null;lastState="";lastSemantic="";
            encodedSnapshot=null;encodedState="";encodedSemantic="";
        }
        MediaListener.mqttStatus="Waiting for fresh media capture";
    }
    void close(){
        if(!closed.compareAndSet(false,true))return;
        enabled=false;
        snapshot=null;
        historyWorker.shutdownNow();
        if(active==this)active=null;
        if(callbackRegistered){try{connectivity.unregisterNetworkCallback(networkCallback);}catch(Exception ignored){}callbackRegistered=false;networkCallbackActive=false;}
        worker.execute(()->{try{disconnect(true);retryRetiring(true);}finally{networkAccess.stop();lastArtwork=null;lastPlexShow=null;lastPlexSeason=null;lastState="";lastSemantic="";encodedSnapshot=null;encodedState="";encodedSemantic="";configuration=null;((SecureSettings)prefs).clearMqttCredentials();journal.close();}});worker.shutdown();
    }
    // Household reads reuse the active authenticated MQTT connection.
    static JSONObject readHousehold(java.util.Map<String,String> query)throws Exception{
        MqttBridge bridge=active;
        if(bridge==null||bridge.closed.get())throw new java.io.IOException("MQTT unavailable");
        return bridge.requestHistory(query);
    }
    private JSONObject requestHistory(java.util.Map<String,String> query)throws Exception{
        String nonce=UUID.randomUUID().toString().replace("-","");
        String request=base+"/history/query/"+nonce;
        String response=base+"/history/result/"+nonce;
        CompletableFuture<JSONObject> result=new CompletableFuture<>();
        java.util.concurrent.atomic.AtomicReference<MqttClient> subscribed=new java.util.concurrent.atomic.AtomicReference<>();
        Future<?> sending=worker.submit(()->{
            try{
                if(result.isDone()||client==null||!client.isConnected()||!publishingAllowed(configuration))
                    throw new java.io.IOException("MQTT unavailable");
                MqttClient connection=client;
                subscribed.set(connection);
                connection.subscribe(response,1,(topic,message)->{
                    try{
                        byte[] data=message.getPayload();
                        if(message.isRetained()||data.length>1048576||result.isDone())return;
                        JSONObject body=new JSONObject(new String(data,StandardCharsets.UTF_8));
                        if(query.size()==1&&query.containsKey("display_ids")){
                            if(!"video_display".equals(body.optString("scope"))||body.optJSONObject("titles")==null)
                                throw new java.io.IOException("Invalid display response");
                        }else if(!"household".equals(body.optString("scope"))||body.optJSONObject("daily")==null
                            ||body.optJSONObject("breakdowns")==null||body.optJSONArray("recent")==null)
                            throw new java.io.IOException("Invalid household response");
                        result.complete(body);
                    }catch(Exception failure){result.completeExceptionally(failure);}
                });
                if(!result.isDone()&&routeAllowed())connection.publish(request,new JSONObject(query).toString().getBytes(StandardCharsets.UTF_8),1,false);
            }catch(Exception failure){result.completeExceptionally(failure);}
        });
        try{return result.get(15,TimeUnit.SECONDS);}
        finally{
            result.cancel(false);sending.cancel(false);
            // Remove an unsent cancelled query rather than retaining it until the MQTT worker catches up.
            if(sending instanceof Runnable)worker.remove((Runnable)sending);
            try{worker.execute(()->{MqttClient connection=subscribed.get();if(connection!=null&&connection==client&&connection.isConnected()&&routeAllowed())try{connection.unsubscribe(response);}catch(Exception ignored){}});}
            catch(RejectedExecutionException ignored){}
        }
    }
    private void autoHistory(boolean fresh,long now,boolean standby){
        long ack=journal.lastAcknowledgement();
        if(fresh)historyRefreshPending=true;
        if(!prefs.getBoolean(HistoryCache.AUTO,true)||!HistorySnapshotPolicy.downloadDue(historyRefreshPending,now,lastHistoryDownload,ack,lastHistoryAck))return;
        if(prefs.getBoolean(HistoryCache.ACK_ONLY,false)&&!HistorySnapshotPolicy.ackDownloadDue(now,lastHistoryDownload,ack,lastHistoryAck))return;
        if(!MqttStandbyRecovery.historyAllowed(standby,now,lastHistoryDownload,ack,lastHistoryAck)){
            if(fresh)standbyHistoryDeferrals.incrementAndGet();
            return; // Keep pending; foreground, acknowledgement and normal fallback still run.
        }
        if(!historyDownload.compareAndSet(false,true))return;
        historyRefreshPending=false;
        lastHistoryDownload=now;
        try{historyWorker.execute(()->{
            boolean complete=false;
            try{
                if(!closed.get()&&active==this){
                    complete=HistorySnapshotPolicy.batchComplete(HistoryCache.syncAll(appContext,true));
                    if(complete)lastHistoryAck=ack;
                }
            }catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
            catch(Exception ignored){}
            finally{
                // A busy or incomplete batch must not consume the reconnect signal.
                // Keep the existing download cooldown; do not loop or discard old copies.
                if(!complete&&!closed.get()&&active==this)historyRefreshPending=true;
                historyDownload.set(false);
            }
        });}catch(RejectedExecutionException ignored){if(!closed.get()&&active==this)historyRefreshPending=true;historyDownload.set(false);}
    }
    // Retention is separate from live artwork and is off until acknowledged locally.
    private byte[] historyArtSource;
    private String historyArtEncoded="",lastHistoryThumbnail="";
    private String smartTubeHistoryThumbnail(MediaListener.Snapshot s){
        String source=s.state.optString("artwork_source");
        if(!"SmartTube".equals(s.state.optString("app"))||!"playing".equals(s.state.optString("state"))||
           !s.state.optBoolean("history_recording_allowed",false)||
           !ProviderConsent.enabled(prefs,"smarttube_history_artwork",false)||
           !("Android media session".equals(source)||"Android media notification".equals(source))||s.artwork==null){
            historyArtSource=null;historyArtEncoded="";return "";
        }
        if(Arrays.equals(historyArtSource,s.artwork))return historyArtEncoded;
        historyArtSource=s.artwork;historyArtEncoded="";
        android.graphics.Bitmap bitmap=null,scaled=null;
        try{
            bitmap=android.graphics.BitmapFactory.decodeByteArray(s.artwork,0,s.artwork.length);
            if(bitmap==null||bitmap.getWidth()<1.25*bitmap.getHeight())return "";
            double ratio=Math.min(1,192.0/bitmap.getWidth());
            scaled=android.graphics.Bitmap.createScaledBitmap(bitmap,Math.max(1,(int)(bitmap.getWidth()*ratio)),Math.max(1,(int)(bitmap.getHeight()*ratio)),true);
            for(int quality:new int[]{70,55,40}){
                java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
                if(scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG,quality,out)&&out.size()<=8192){
                    historyArtEncoded=android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);break;
                }
            }
        }catch(Exception ignored){}
        finally{if(scaled!=null&&scaled!=bitmap)scaled.recycle();if(bitmap!=null)bitmap.recycle();}
        return historyArtEncoded;
    }
    private void send(String topic,String content,boolean retain)throws Exception{send(topic,content.getBytes(StandardCharsets.UTF_8),retain);}
    private void send(String topic,byte[] bytes,boolean retain)throws Exception{
        if(!routeAllowed())throw new java.io.IOException("MQTT network restriction");
        client.publish(topic,bytes,1,retain);
        bridgePublishes.incrementAndGet();bridgePayloadBytes.addAndGet(bytes.length);
        if(topic.startsWith("homeassistant/"))bridgeDiscoveryPublishes.incrementAndGet();
        else if(topic.equals(base+"/availability"))bridgeAvailabilityPublishes.incrementAndGet();
        else if(topic.equals(base+"/artwork")||topic.equals(base+"/plex_show_artwork")||topic.equals(base+"/plex_season_artwork"))bridgeArtworkPublishes.incrementAndGet();
    }
    private JSONObject common(String key,String name)throws Exception{
        return new JSONObject().put("name",name).put("unique_id",id+"_"+key).put("availability_topic",base+"/availability")
            .put("device",new JSONObject().put("identifiers",new JSONArray().put(id)).put("name",prefs.getString("device_name",android.os.Build.MODEL)+" AvoCARDo").put("manufacturer",android.os.Build.MANUFACTURER).put("model",android.os.Build.MODEL).put("sw_version",BuildConfig.VERSION_NAME));
    }
    private void discovery()throws Exception{
        String[] keys={"state","app","title","subtitle","description","artist","album","genre","duration_ms","position_ms","progress_pct","session_count","artwork_available","content_type","series_name","season_number","episode_number","episode_title","film_title","remaining_ms","buffered_position_ms","metadata_status","metadata_source","metadata_license","match_confidence","artwork_source","synopsis","director","cast","release_date","rating","metadata_url","plex_rating_key","tmdb_id","tvmaze_id","channel_name","video_id","video_url","video_id_status","thumbnail_status"};
        {
            String[] extended=Arrays.copyOf(keys,keys.length+16);
            extended[keys.length]="tivimate_reader_status";extended[keys.length+1]="tivimate_last_channel";extended[keys.length+2]="tivimate_observed_at";
            extended[keys.length+3]="tivimate_channel_number";
            extended[keys.length+4]="tivimate_programme_title";
            extended[keys.length+5]="tivimate_programme_description";
            extended[keys.length+6]="tivimate_programme_start";
            extended[keys.length+7]="tivimate_programme_end";
            extended[keys.length+8]="tivimate_programme_duration_ms";
            extended[keys.length+9]="tivimate_programme_position_ms";
            extended[keys.length+10]="tivimate_programme_remaining_ms";
            extended[keys.length+11]="tivimate_programme_progress_pct";
            extended[keys.length+12]="tivimate_next_programme";
            extended[keys.length+13]="tivimate_programme_progress_status";
            extended[keys.length+14]="tivimate_guide_status";
            extended[keys.length+15]="tivimate_channel_logo_url";
            keys=extended;
        }
        for(String key:keys){boolean numeric=key.endsWith("_ms")||key.endsWith("progress_pct")||key.equals("tivimate_channel_number");
            String template=numeric?"{{ value_json."+key+" if value_json is defined and value_json."+key+" is defined and value_json."+key+" is number else 'None' }}":"{{ value_json."+key+" | string | truncate(250, true, '') if value_json is defined and value_json."+key+" is defined and value_json."+key+" is not none else 'unknown' }}";
            JSONObject c=common(key,key.replace('_',' ')).put("state_topic",base+"/state").put("value_template",template);
            if(key.equals("state"))c.put("json_attributes_topic",base+"/state");
            if(key.endsWith("_ms"))c.put("unit_of_measurement","ms");if(key.equals("progress_pct"))c.put("unit_of_measurement","%");
            send("homeassistant/sensor/"+id+"/"+key+"/config",c.toString(),true);
        }
        JSONObject image=common("artwork","Artwork").put("image_topic",base+"/artwork").put("content_type","image/jpeg");
        send("homeassistant/image/"+id+"/artwork/config",image.toString(),true);
        for(String kind:new String[]{"plex_show_artwork","plex_season_artwork"}){
            JSONObject poster=common(kind,kind.replace('_',' ')).put("image_topic",base+"/"+kind).put("content_type","image/jpeg");
            send("homeassistant/image/"+id+"/"+kind+"/config",poster.toString(),true);
        }
        discoveryRecovery.completed(android.os.SystemClock.elapsedRealtime());
    }
    private String locatorTopic(){return base+"/command/find_remote";}
    private boolean locatorAllowed(){
        return prefs.getBoolean(RemoteLocator.PREF,false)&&RemoteLocator.supported(appContext);
    }
    private void reconcileLocator(boolean refresh){
        boolean wanted=locatorAllowed();
        try{
            if(wanted&&!locatorSubscribed){client.subscribe(locatorTopic(),1);locatorSubscribed=true;}
            if(!wanted&&locatorSubscribed){locatorSubscribed=false;client.unsubscribe(locatorTopic());}
            if(refresh||locatorDiscovered==null||locatorDiscovered!=locatorSubscribed){
                String topic="homeassistant/button/"+id+"/find_remote/config";
                String body=locatorSubscribed?common("find_remote","Find remote").put("command_topic",locatorTopic()).put("payload_press",RemoteLocator.PAYLOAD).put("qos",1).put("retain",false).put("icon","mdi:remote-tv").toString():"";
                send(topic,body,true);locatorDiscovered=locatorSubscribed;
            }
        }catch(Exception e){RemoteLocator.status="MQTT locator setup unavailable: "+e.getClass().getSimpleName();}
    }
    private void locatorCommand(MqttClient source,String topic,MqttMessage message){
        if(!locatorTopic().equals(topic)||!RemoteLocator.validMessage(message.getPayload(),message.isRetained(),message.isDuplicate())||closed.get())return;
        try{worker.execute(()->{
            if(client!=source||!locatorSubscribed||!availabilityOnline||!publishingAllowed(configuration)||!locatorAllowed())return;
            locatorHandler.post(()->{
                if(client==source&&locatorSubscribed&&availabilityOnline&&publishingAllowed(configuration)&&locatorAllowed())RemoteLocator.launch(appContext);
            });
        });}catch(RejectedExecutionException ignored){}
    }
    private void connect(String uri,String username,String password)throws Exception{
        if(retiringClient!=null)throw new java.io.IOException("Previous MQTT client retirement pending");
        if(!routeAllowed())throw new java.io.IOException("MQTT network restriction");
        connectAttempts.incrementAndGet();
        availabilityOnline=false;staleAdvertised=false;
        client=new MqttClient(uri,id,new MemoryPersistence());client.setTimeToWait(6000);
        // Paho notices dead sockets independently of our heartbeat. Wake the
        // existing serialized worker immediately; do not start a second client.
        final MqttClient source=client;
        client.setCallback(new MqttCallback(){
            @Override public void connectionLost(Throwable cause){if(client==source&&retiringClient!=source&&!closed.get()){
                lastTransportLoss=safeFailure(cause);lastTransportLossWall=System.currentTimeMillis();
                transportLosses.incrementAndGet();kick();
            }}
            @Override public void messageArrived(String topic,MqttMessage message){
                if(client!=source||closed.get())return;
                if(MonitoringPolicy.haBirth(topic,message.getPayload(),message.isRetained())){
                    discoveryRecovery.signalBirth();kick();
                }else locatorCommand(source,topic,message);
            }
            @Override public void deliveryComplete(IMqttDeliveryToken token){}
        });
        MqttConnectOptions options=new MqttConnectOptions();options.setCleanSession(true);options.setConnectionTimeout(5);options.setKeepAliveInterval(MonitoringPolicy.MQTT_KEEPALIVE_SECONDS);
        if(!username.isEmpty()){options.setUserName(username);options.setPassword(password.toCharArray());}
        if(uri.startsWith("ssl://"))options.setHttpsHostnameVerificationEnabled(true);
        options.setWill(base+"/availability","offline".getBytes(StandardCharsets.UTF_8),1,true);
        client.connect(options);standbyRecovery.connected(android.os.SystemClock.uptimeMillis());connectionCount++;historyRefreshPending=true;artworkSent=false;lastState="";lastSemantic="";lastPublish=0;
        // Optional standard HA birth topic. Custom birth topics or restricted
        // broker ACLs retain the periodic discovery fallback.
        try{client.subscribe("homeassistant/status",1);discoveryRecovery.subscription(true);}
        catch(MqttException ignored){discoveryRecovery.subscription(false);}
    }
    // Do not decrypt connection credentials while publication is disabled.
    // Offline journal observation is independent and remains before this gate.
    static List<String> connectionSettings(SharedPreferences prefs,boolean enabled){
        synchronized(prefs){
            if(!enabled||!prefs.getBoolean("mqtt_enabled",false)||!prefs.getBoolean("monitor",true)){
                if(prefs instanceof SecureSettings)((SecureSettings)prefs).clearMqttCredentials();
                return null;
            }
            String broker=SecureSettings.readMqttString(prefs,"broker","").trim();
            if(broker.isEmpty())return null;
            return Arrays.asList(broker,SecureSettings.readMqttString(prefs,"username",""),
                SecureSettings.readMqttString(prefs,"password",""),prefs.getString("device_name",""));
        }
    }
    private boolean publishingAllowed(List<String> expected){
        synchronized(prefs){
            return !closed.get()&&enabled&&id.equals(prefs.getString("device_id",null))
                &&prefs.getBoolean("mqtt_enabled",false)&&prefs.getBoolean("monitor",true)
                &&routeAllowed()&&expected!=null
                &&(prefs instanceof SecureSettings&&((SecureSettings)prefs).cachedMqttSettingsMatch(expected)
                    ||expected.equals(connectionSettings(prefs,enabled)));
        }
    }
    // Never require validated Internet: local MQTT on Ethernet, Wi-Fi or VPN
    // remains supported. Suppress futile socket work only when Android reports
    // no default AND no available networks. Unknown state fails open.
    @SuppressWarnings("deprecation")
    private boolean definitelyOffline(){
        if(connectivity==null)return false;
        try{
            if(connectivity.getActiveNetwork()!=null)return false;
            Network[] networks=connectivity.getAllNetworks();
            return MonitoringPolicy.definitelyOffline(false,networks==null?-1:networks.length);
        }catch(RuntimeException unavailable){return false;}
    }
    private void noteTransportLoss(){
        if(standbyRecovery.lost(android.os.SystemClock.elapsedRealtime(),standbyIdle(snapshot)))
            standbyLossHolds.incrementAndGet();
    }
    private void cycle(){
        if(closed.get())return;
        workerCycles.incrementAndGet();
        try{
            retryRetiring(false);
            if(!((SecureSettings)prefs).ready()){
                disconnect(false);networkAccess.stop();
                MediaListener.mqttStatus=((SecureSettings)prefs).retryPending()
                    ?"Secure credential storage temporarily unavailable — retry pending":"Secure credential storage unavailable";
                return;
            }
            if(!id.equals(prefs.getString("device_id",null))){disconnect(true);return;}
            // Retire dead Paho clients immediately, even if the last capture is
            // stale or a new connection must wait for its existing retry deadline.
            if(client!=null&&!client.isConnected()){noteTransportLoss();disconnect(false);}
            journal.observe(snapshot,enabled&&prefs.getBoolean("monitor",true));
            boolean mqttActive=enabled&&prefs.getBoolean("monitor",true)&&prefs.getBoolean("mqtt_enabled",false);
            boolean restricted=mqttActive&&prefs.getBoolean(MqttNetworkPolicy.RESTRICT,false);
            networkAccess.configure(restricted&&MqttNetworkPolicy.validName(prefs.getString(MqttNetworkPolicy.HOME,"")));
            if(mqttActive){
                if(pauseForNetwork())return;
                if(networkRulePaused){
                    networkRulePaused=false;networkRuleResumes.incrementAndGet();
                    nextRetry=0;failures=0;standbyRecovery.releaseHold();
                }
            }else{
                networkRulePaused=false;
                networkRuleDecision=MqttNetworkPolicy.Decision.UNRESTRICTED;
            }
            // Observe and persist journal intervals first, even with radios off.
            // Skip credential decryption and connection attempts during a known
            // outage, without changing the destination or deleting any queue.
            if(enabled&&prefs.getBoolean("monitor",true)&&prefs.getBoolean("mqtt_enabled",false)){
                if(definitelyOffline()){
                    noNetworkPreviously=true;
                    if(client!=null){noNetworkDisconnects.incrementAndGet();disconnect(false);}
                    lastError="No available network";
                    MediaListener.mqttStatus="Offline · waiting for network";
                    return;
                }
                if(noNetworkPreviously){
                    // Periodic fallback if the platform missed its network callback.
                    noNetworkPreviously=false;nextRetry=0;failures=0;standbyRecovery.releaseHold();
                }
            }else noNetworkPreviously=false;
            // Keep journal observation and network policy independent of retirement.
            // A client whose close was rejected must not be replaced yet.
            if(retiringClient!=null){MediaListener.mqttStatus="Waiting for previous MQTT client cleanup";return;}
            List<String> config=connectionSettings(prefs,enabled);
            if(config==null){
                disconnect(true);configuration=null;discoveryRecovery.reset();standbyRecovery.reset();failures=0;nextRetry=0;waitingForCapture.set(false);lastCaptureRefresh=-1;staleEpisodeActive=false;
                MediaListener.mqttStatus=enabled&&prefs.getBoolean("mqtt_enabled",false)&&prefs.getBoolean("monitor",true)?"Set broker address":"Disabled";
                return;
            }
            String uri=config.get(0),user=config.get(1),pass=config.get(2);
            if(!ConnectionChecks.validBroker(uri)){disconnect(true);MediaListener.mqttStatus="Use a valid ssl:// or tcp:// broker address with port";return;}
            if(!config.equals(configuration)){disconnect(true);configuration=config;discoveryRecovery.reset();standbyRecovery.reset();failures=0;nextRetry=0;lastHistoryDownload=-1;historyRefreshPending=true;}
            if(retiringClient!=null){MediaListener.mqttStatus="Waiting for previous MQTT client cleanup";return;}
            MediaListener.Snapshot s=snapshot;
            long now=android.os.SystemClock.elapsedRealtime();
            if(s==null||!MonitoringPolicy.freshCapture(s.state.has("captured_at_ms"),s.capturedElapsed,now)){awaitFreshCapture(now,s);return;}
            waitingForCapture.set(false);
            if(MonitoringPolicy.consumeRouteRecovery(routeChanged,now,lastRouteRecovery)){
                // Android can report route/unblock events while the existing
                // TCP connection remains healthy. Only expedite a lost connection.
                lastRouteRecovery=now;
                if(MonitoringPolicy.retryForRoute(client!=null&&client.isConnected())){nextRetry=0;standbyRecovery.releaseHold();}
                else preservedRoutes.incrementAndGet();
            }
            boolean fresh=client==null||!client.isConnected();
            if(fresh){
                if(now<nextRetry)return;
                // Standby holds apply only to a fresh, explicitly empty idle
                // handset capture. Active media and foreground recovery bypass
                // them; genuine failed connection backoff is still authoritative.
                if(standbyRecovery.defer(now,standbyIdle(s))){
                    if(standbyRecovery.firstDeferral())standbyDeferredReconnects.incrementAndGet();
                    MediaListener.mqttStatus="Idle standby · waiting to reconnect";
                    return;
                }
                // Never establish a new transport solely from cached passwords.
                // Revalidate with the current key and consent/configuration.
                ((SecureSettings)prefs).clearMqttCredentials();
                if(!config.equals(connectionSettings(prefs,enabled))){disconnect(true);return;}
                disconnect(false);if(retiringClient!=null||pauseForNetwork())return;connect(uri,user,pass);
            }
            if(!publishingAllowed(config)){if(!pauseForNetwork())disconnect(true);return;}
            // HA discovery is retained. A short-lived transport reconnect to the
            // same configured destination does not require resending every entity.
            // First connection, changed configuration, incomplete discovery,
            // a fresh HA birth or a bounded fallback refresh the retained set. The
            // fallback is 30 min without a subscription, 60 min with one, and
            // 120 min only after observing a real non-retained HA birth.
            long discoveryNow=android.os.SystemClock.elapsedRealtime();
            boolean refreshDiscovery=discoveryRecovery.due(discoveryNow);
            if(refreshDiscovery){
                boolean birth=discoveryRecovery.begin();
                if(birth){artworkSent=false;availabilityOnline=false;lastState="";lastSemantic="";}
                discoveryRuns.incrementAndGet();discovery();
            }
            else if(fresh)discoverySkipped.incrementAndGet();
            reconcileLocator(refreshDiscovery);
            // Connection/discovery can block: read a fresh sample again before publishing.
            s=snapshot;now=android.os.SystemClock.elapsedRealtime();
            if(!publishingAllowed(config)){if(!pauseForNetwork())disconnect(true);return;}
            if(s==null||!MonitoringPolicy.freshCapture(s.state.has("captured_at_ms"),s.capturedElapsed,now)){awaitFreshCapture(now,s);return;}
            waitingForCapture.set(false);lastCaptureRefresh=-1;staleEpisodeActive=false;
            if(idleResumeDeadline>=0&&availabilityOnline&&!staleAdvertised)idleResumeRecovered.incrementAndGet();
            cancelIdleResume();
            String thumbnail=smartTubeHistoryThumbnail(s);
            // Cache semantic encoding for unchanged snapshots; construct the
            // outbound JSON only when a state publication is actually needed.
            if(encodedSnapshot!=s||!thumbnail.equals(lastHistoryThumbnail)){
                lastHistoryThumbnail=thumbnail;
                JSONObject state=new JSONObject(s.state.toString());if(!thumbnail.isEmpty())state.put("history_thumbnail_jpeg",thumbnail);
                state.remove("captured_at_ms");encodedState=state.toString();
                for(String k:new String[]{"position_ms","remaining_ms","buffered_position_ms","progress_pct","tivimate_programme_position_ms","tivimate_programme_remaining_ms","tivimate_programme_progress_pct"})state.remove(k);
                encodedSemantic=state.toString();encodedSnapshot=s;
            }
            String canonical=encodedState,signature=encodedSemantic;
            // On a media identity change, hide all previous artwork before replacing
            // any retained image. The final state restores availability after the
            // image sends. No new topic, timer, or image encoding is required.
            boolean showChanged=!artworkSent||!Arrays.equals(lastPlexShow,s.plexShowArtwork);
            boolean seasonChanged=!artworkSent||!Arrays.equals(lastPlexSeason,s.plexSeasonArtwork);
            boolean mainChanged=!artworkSent||!Arrays.equals(lastArtwork,s.artwork);
            boolean guard=ArtworkTransitionPolicy.needsGuard(availabilityOnline,artworkSent,showChanged||seasonChanged||mainChanged,lastState,s.state);
            if(guard){
                JSONObject transition=ArtworkTransitionPolicy.hidden(s.state);
                if(!thumbnail.isEmpty())transition.put("history_thumbnail_jpeg",thumbnail);
                send(base+"/state",transition.toString(),true);statePublishes.incrementAndGet();
            }
            // Publish poster bytes before advertising availability; deduplicate unchanged images.
            if(showChanged){send(base+"/plex_show_artwork",s.plexShowArtwork==null?MediaListener.placeholder():s.plexShowArtwork,true);lastPlexShow=s.plexShowArtwork;}
            if(seasonChanged){send(base+"/plex_season_artwork",s.plexSeasonArtwork==null?MediaListener.placeholder():s.plexSeasonArtwork,true);lastPlexSeason=s.plexSeasonArtwork;}
            if(mainChanged){send(base+"/artwork",s.artwork==null?MediaListener.placeholder():s.artwork,true);lastArtwork=s.artwork;artworkSent=true;}
            if(guard||MonitoringPolicy.publishState(fresh,availabilityOnline,!signature.equals(lastSemantic),!canonical.equals(lastState),now,lastPublish,blankIdle(s))){
                String outbound=s.state.toString();
                if(!thumbnail.isEmpty()){JSONObject withThumbnail=new JSONObject(outbound);withThumbnail.put("history_thumbnail_jpeg",thumbnail);outbound=withThumbnail.toString();}
                send(base+"/state",outbound,true);statePublishes.incrementAndGet();lastState=canonical;lastSemantic=signature;lastPublish=now;lastSentWall=System.currentTimeMillis();
            }
            if(!availabilityOnline){send(base+"/availability","online",true);availabilityOnline=true;staleAdvertised=false;}
            if(publishingAllowed(config)){journal.sync(client,uri,user);autoHistory(fresh,now,standbyIdle(s));}
            if(client!=null&&client.isConnected())standbyRecovery.healthy(android.os.SystemClock.uptimeMillis());
            failures=0;nextRetry=0;lastError="";
            MediaListener.mqttStatus="Connected · "+base+" · last state "+(lastSentWall==0?"—":Math.max(0,(System.currentTimeMillis()-lastSentWall)/1000)+"s ago");
        }catch(Exception e){if(enabled&&prefs.getBoolean("mqtt_enabled",false)&&prefs.getBoolean("monitor",true)&&pauseForNetwork())return;cycleFailures.incrementAndGet();failures=Math.min(100,failures+1);long delay=MonitoringPolicy.mqttRetryDelay(failures);nextRetry=android.os.SystemClock.elapsedRealtime()+delay;lastError=safeFailure(e);lastCycleFailure=lastError;lastCycleFailureWall=System.currentTimeMillis();MediaListener.mqttStatus="Retrying · "+lastError+" · backoff "+delay/1000+"s";if(client!=null&&!client.isConnected())noteTransportLoss();disconnect(false);}
    }
    private void disconnect(boolean clear){
        cancelIdleResume();
        discoveryRecovery.subscription(false);
        availabilityOnline=false;staleAdvertised=false;
        locatorSubscribed=false;locatorDiscovered=null;
        locatorHandler.removeCallbacksAndMessages(null);
        journal.disconnected();
        encodedSnapshot=null;encodedState="";encodedSemantic="";lastArtwork=null;lastPlexShow=null;lastPlexSeason=null;
        standbyRecovery.disconnected();
        if(client==null)return;
        MqttClient retiring=client;
        retiringClient=retiring;
        try{if(retiring.isConnected()&&!routeAllowed()){retiring.disconnectForcibly(0,1000,false);}else if(retiring.isConnected()){send(base+"/availability","offline",true);if(clear){send(base+"/state","{}",true);send(base+"/artwork",MediaListener.placeholder(),true);send(base+"/plex_show_artwork",MediaListener.placeholder(),true);send(base+"/plex_season_artwork",MediaListener.placeholder(),true);}retiring.disconnect(1000);}}catch(Exception ignored){try{if(routeAllowed())retiring.disconnectForcibly();else retiring.disconnectForcibly(0,1000,false);}catch(Exception ignored2){}}
        finally{
            client=null;
            retiredCleanupFailures=0;retiredCleanupDue=0;
            retryRetiring(true);
        }
    }
    // Paho 1.2.5 may reject both close forms while CONNECTING. Do not
    // discard that client or create a simultaneous replacement on this bridge.
    // A retry is only attempted by the existing worker; no reconnect or
    // DISCONNECT packet is sent by retirement, including off the approved route.
    private void retryRetiring(boolean immediately){
        MqttClient retiring=retiringClient;
        if(retiring==null)return;
        long now=android.os.SystemClock.elapsedRealtime();
        if(!immediately&&now<retiredCleanupDue)return;
        if(retiredCleanupFailures>0)cleanupRetries.incrementAndGet();
        try{
            try{retiring.close();}
            catch(Exception normalCloseFailed){
                // A timed-out connect can finish after the original failure.
                if(retiring.isConnected())retiring.disconnectForcibly(0,1000,false);
                retiring.close(true);forcedClientCloses.incrementAndGet();
            }
            if(retiredCleanupFailures>0)cleanupRecoveries.incrementAndGet();
            retiringClient=null;retiredCleanupFailures=0;retiredCleanupDue=0;
        }catch(Exception failure){
            clientCleanupFailures.incrementAndGet();
            lastCleanupFailure=safeFailure(failure);lastCleanupFailureWall=System.currentTimeMillis();
            retiredCleanupFailures=Math.min(100,retiredCleanupFailures+1);
            retiredCleanupDue=android.os.SystemClock.elapsedRealtime()+MonitoringPolicy.retiredClientRetryDelay(retiredCleanupFailures);
        }
    }
}

