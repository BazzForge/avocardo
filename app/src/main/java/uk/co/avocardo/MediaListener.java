package uk.co.avocardo;

import android.content.ComponentName;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import org.json.*;
import java.io.ByteArrayOutputStream;
import java.util.*;

public class MediaListener extends NotificationListenerService {
    static volatile String status = "Waiting for notification access";
    static volatile String mqttStatus = "Disabled";
    // Package names only; never publish or persist unapproved session metadata.
    private static volatile List<String> genericCandidates=Collections.emptyList();
    static List<String> discoveredGenericPackages(){return new ArrayList<>(genericCandidates);}
    private static void discoverGenericSessions(List<MediaController> sessions){
        Set<String> candidates=new TreeSet<>();
        for(MediaController c:sessions)try{
            String name=c.getPackageName();
            if(!GenericMediaPolicy.validPackage(name)||app(name)!=null)continue;
            PlaybackState p=c.getPlaybackState();
            if(p==null)continue;
            int state=p.getState();
            MediaMetadata m=c.getMetadata();
            String title=first(m,MediaMetadata.METADATA_KEY_TITLE,MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            if(GenericMediaPolicy.discoverable(name,false,title!=null&&!title.trim().isEmpty(),state==PlaybackState.STATE_PLAYING,state==PlaybackState.STATE_PAUSED,state==PlaybackState.STATE_BUFFERING))candidates.add(name);
        }catch(RuntimeException ignored){}
        genericCandidates=Collections.unmodifiableList(new ArrayList<>(candidates));
    }
    private final Runnable rebind=()->requestRecovery(this);
    private static long lastRecovery=-1;
    static boolean accessGranted(android.content.Context context){
        try{
            String list=android.provider.Settings.Secure.getString(context.getContentResolver(),"enabled_notification_listeners");
            if(list==null)return false;
            ComponentName wanted=new ComponentName(context,MediaListener.class);
            for(String entry:list.split(":"))if(wanted.equals(ComponentName.unflattenFromString(entry)))return true;
        }catch(RuntimeException unavailable){}
        return false;
    }
    static boolean recoveryAllowed(android.content.Context context){
        try{
            SecureSettings prefs=SecureSettings.open(context);
            return MonitoringPolicy.recoveryAllowed(accessGranted(context),prefs.getBoolean("monitor",true),prefs.ready());
        }catch(RuntimeException unavailable){return false;}
    }
    static synchronized boolean requestRecovery(android.content.Context context){
        if(listenerReady||!recoveryAllowed(context))return false;
        long now=SystemClock.elapsedRealtime();
        if(!MonitoringPolicy.due(now,lastRecovery,MonitoringPolicy.REBIND_MIN_MS))return false;
        lastRecovery=now;
        try{requestRebind(new ComponentName(context,MediaListener.class));return true;}
        catch(RuntimeException unavailable){return false;}
    }
    static volatile Snapshot latest = new Snapshot(new JSONObject(), null);
    // All demand changes and capture callbacks run on the existing main looper.
    // No raw session data is stored in the shared MQTT/history snapshot.
    private static final TechnicalDiagnosticsDemand technicalDemand=new TechnicalDiagnosticsDemand();
    private static JSONArray visibleTechnical;
    private static volatile long technicalCaptureAttempts=0;
    static long technicalCaptureAttempts(){return technicalCaptureAttempts;}
    static void technicalVisible(Object owner,boolean visible){
        if(technicalDemand.setVisible(owner,visible)){
            visibleTechnical=null;
            if(visible)refreshCapture();
        }
    }
    static void cancelTechnical(Object owner){
        if(technicalDemand.cancel(owner))visibleTechnical=null;
    }
    static JSONArray technicalMedia(Object owner){
        return technicalDemand.viewing(owner)?visibleTechnical:null;
    }
    static boolean requestTechnicalReport(Object owner,java.util.function.Consumer<String> completion){
        MediaListener listener=activeListener;
        if(listener==null||!listener.connected){
            completion.accept(export(latest,null,"Media listener unavailable"));return true;
        }
        if(!technicalDemand.request(owner,completion))return false;
        listener.requestCapture();
        return true;
    }
    private static void finishTechnical(JSONArray raw,String unavailable){
        visibleTechnical=technicalDemand.viewing()?raw:null;
        java.util.function.Consumer<String> completion=technicalDemand.takeReport();
        if(completion!=null){
            String report;
            try{report=export(latest,raw,unavailable);}catch(RuntimeException failure){report=null;}
            try{completion.accept(report);}catch(RuntimeException ignored){}
        }
    }
    // Bound retained diagnostic text, independently of the encrypted viewing journal.
    static final class DiagnosticHistory {
        static final int MAX_ENTRIES=100,MAX_CHARS=262144;
        private final ArrayDeque<String> entries=new ArrayDeque<>();
        private int chars;
        synchronized void add(String value){
            if(value==null||value.length()>MAX_CHARS)return;
            while(!entries.isEmpty()&&(entries.size()>=MAX_ENTRIES||chars+value.length()>MAX_CHARS)){
                chars-=entries.removeFirst().length();
            }
            entries.addLast(value);chars+=value.length();
        }
        synchronized List<String> copy(){return new ArrayList<>(entries);}
        synchronized void clear(){entries.clear();chars=0;}
    }
    private static final DiagnosticHistory history=new DiagnosticHistory();
    private String fingerprint = "";
    private java.lang.ref.WeakReference<Bitmap> cachedBitmap=new java.lang.ref.WeakReference<>(null);
    private byte[] cachedJpeg;
    private int cachedGeneration=-1;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MqttBridge mqtt;
    private LocalHistory deviceHistory;
    private MetadataEnricher enricher;
    private YoutubeMetadata youtube;
    private PlexCompanion companion;
    private long plexTransitionUntil;
    private boolean plexMusicObserved;
    private long plexMissingSince=-1;
    private boolean plexThemeWarning;
    private volatile boolean connected;
    private MediaSessionManager sessionManager;
    private boolean sessionEventsRegistered;
    private boolean handset,screenEventsRegistered,inventoryDirty=true;
    private List<MediaController> inventory=Collections.emptyList();
    private long inventoryAt=-1,lastSampleUptime=-1;
    private MediaController watchedController;
    private MediaController.Callback watchedCallback;
    private boolean callbackQueued;
    private static volatile long captureCpuMs,captureAwakeMs,captureMaxCpuMs,inventoryScans,inventoryReuses,
        callbackEvents,callbackCaptures,adaptiveIdle,adaptivePaused;
    static long captureCpuMs(){return captureCpuMs;}
    static long captureAwakeMs(){return captureAwakeMs;}
    static long captureMaxCpuMs(){return captureMaxCpuMs;}
    static long inventoryScans(){return inventoryScans;}
    static long inventoryReuses(){return inventoryReuses;}
    static long callbackEvents(){return callbackEvents;}
    static long callbackCaptures(){return callbackCaptures;}
    static long adaptiveIdle(){return adaptiveIdle;}
    static long adaptivePaused(){return adaptivePaused;}
    private final android.content.BroadcastReceiver screenEvents=new android.content.BroadcastReceiver(){
        @Override public void onReceive(android.content.Context context,android.content.Intent intent){
            inventoryDirty=true;
            if(connected)requestCapture();
        }
    };
    private boolean screenOff(){
        try{android.os.PowerManager power=getSystemService(android.os.PowerManager.class);return power!=null&&!power.isInteractive();}
        catch(RuntimeException unavailable){return false;}
    }
    private void startScreenEvents(){
        android.content.pm.PackageManager pm=getPackageManager();
        handset=pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN)
            &&!pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
            &&!pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TELEVISION);
        if(!handset||screenEventsRegistered)return;
        android.content.IntentFilter filter=new android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_ON);
        filter.addAction(android.content.Intent.ACTION_SCREEN_OFF);
        try{
            if(android.os.Build.VERSION.SDK_INT>=33)registerReceiver(screenEvents,filter,android.content.Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(screenEvents,filter);
            screenEventsRegistered=true;
        }catch(RuntimeException unavailable){screenEventsRegistered=false;}
    }
    private final Runnable callbackRefresh=()->{
        callbackQueued=false;
        if(connected&&watchedCallback!=null){callbackCaptures++;requestCapture();}
    };
    private void mediaChanged(MediaController.Callback source,boolean destroyed){
        if(!connected||source!=watchedCallback)return;
        callbackEvents++;
        if(destroyed){inventoryDirty=true;clearWatched();requestCapture();return;}
        if(!callbackQueued){
            callbackQueued=true;
            if(!handler.postDelayed(callbackRefresh,HandsetCapturePolicy.callbackDelay(SystemClock.uptimeMillis(),lastSampleUptime)))callbackQueued=false;
        }
    }
    private void clearWatched(){
        MediaController old=watchedController;MediaController.Callback callback=watchedCallback;
        watchedController=null;watchedCallback=null;
        handler.removeCallbacks(callbackRefresh);callbackQueued=false;
        if(old!=null&&callback!=null)try{old.unregisterCallback(callback);}catch(RuntimeException ignored){}
    }
    private void watch(MediaController controller){
        if(controller!=null&&watchedController!=null&&controller.getSessionToken().equals(watchedController.getSessionToken()))return;
        clearWatched();
        if(controller==null)return;
        MediaController.Callback callback=new MediaController.Callback(){
            @Override public void onMetadataChanged(MediaMetadata metadata){mediaChanged(this,false);}
            @Override public void onPlaybackStateChanged(PlaybackState state){mediaChanged(this,false);}
            @Override public void onSessionDestroyed(){mediaChanged(this,true);}
        };
        watchedController=controller;watchedCallback=callback;
        try{controller.registerCallback(callback,handler);}
        catch(RuntimeException unavailable){clearWatched();inventoryDirty=true;}
    }
    private List<MediaController> readInventory(MediaSessionManager manager,boolean eligible){
        long now=SystemClock.elapsedRealtime();
        if(HandsetCapturePolicy.reuse(eligible,watchedController!=null&&inventory.size()==1&&watchedController.getSessionToken().equals(inventory.get(0).getSessionToken()),inventoryDirty,inventory.size(),now-inventoryAt)){
            inventoryReuses++;
            return new ArrayList<>(inventory);
        }
        inventoryDirty=true;inventory=Collections.emptyList();inventoryAt=-1;
        inventoryScans++;
        List<MediaController> found=new ArrayList<>(manager.getActiveSessions(new ComponentName(this,MediaListener.class)));
        if(eligible&&found.size()==1&&HandsetCapturePolicy.knownProvider(app(found.get(0).getPackageName()))){
            inventory=Collections.singletonList(found.get(0));inventoryAt=now;inventoryDirty=false;
        }
        return found;
    }
    private long nextCaptureDelay=MonitoringPolicy.ACTIVE_CAPTURE_MS;
    private final MediaSessionManager.OnActiveSessionsChangedListener sessionEvents=this::sessionsChanged;
    private void sessionsChanged(List<MediaController> ignored){inventoryDirty=true;if(connected)requestCapture();}
    private boolean refreshQueued;
    private final Runnable refresh=this::runRefresh;
    private void runRefresh(){
        synchronized(this){refreshQueued=false;}
        if(connected){handler.removeCallbacks(tick);handler.post(tick);}
    }
    private synchronized void requestCapture(){
        if(!connected||refreshQueued)return;
        refreshQueued=true;
        if(!handler.post(refresh))refreshQueued=false;
    }
    private synchronized void cancelRefresh(){handler.removeCallbacks(refresh);refreshQueued=false;}
    static volatile boolean listenerReady=false;
    static volatile long lastCaptureElapsed=-1;
    private static volatile MediaListener activeListener;
    private static volatile int captureFailures=0;
    private static volatile long captureAttempts=0;
    static long captureAttempts(){return captureAttempts;}
    static void refreshCapture(){MediaListener a=activeListener;if(a!=null)a.requestCapture();}
    static boolean recoverStaleListener(){
        MediaListener a=activeListener;
        if(a==null||!a.connected||!recoveryAllowed(a))return false;
        try{a.requestUnbind();return true;}catch(RuntimeException unavailable){return false;}
    }
    private final Runnable tick = new Runnable() { public void run() {
        if (!connected) return;
        nextCaptureDelay=MonitoringPolicy.ACTIVE_CAPTURE_MS;
        handler.removeCallbacks(callbackRefresh);callbackQueued=false;
        captureAttempts++;
        lastSampleUptime=SystemClock.uptimeMillis();
        long cpuStart=SystemClock.currentThreadTimeMillis();
        boolean detailed=technicalDemand.needsRaw();
        if(detailed)technicalCaptureAttempts++;
        JSONArray raw=null;
        try { raw=sample(detailed); captureFailures=0; } catch (Exception e) { inventoryDirty=true;clearWatched();if(deviceHistory!=null)deviceHistory.breakCapture();captureFailures++;status = "Capture error: " + e.getClass().getSimpleName(); }
        finally{long cpu=Math.max(0,SystemClock.currentThreadTimeMillis()-cpuStart);captureCpuMs+=cpu;captureMaxCpuMs=Math.max(captureMaxCpuMs,cpu);captureAwakeMs+=Math.max(0,SystemClock.uptimeMillis()-lastSampleUptime);}
        if(detailed)finishTechnical(raw,"Fresh technical capture unavailable");
        handler.postDelayed(this,nextCaptureDelay);
    }};
    static class Snapshot {
        final JSONObject state; final byte[] artwork,plexShowArtwork,plexSeasonArtwork;
        final long capturedElapsed,capturedUptime;
        Snapshot(JSONObject state, byte[] artwork) { this(state,artwork,null,null); }
        Snapshot(JSONObject state,byte[] artwork,byte[] show,byte[] season){this.state=state;this.artwork=artwork;this.plexShowArtwork=show;this.plexSeasonArtwork=season;capturedElapsed=SystemClock.elapsedRealtime();capturedUptime=SystemClock.uptimeMillis();}
    }
    @Override public void onListenerConnected() {
        super.onListenerConnected(); handler.removeCallbacks(rebind); connected=true; activeListener=this;listenerReady=true;lastCaptureElapsed=-1;status="Monitoring ready";
        if (mqtt==null) mqtt=new MqttBridge(this);
        deviceHistory=LocalHistory.open(this);
        if (enricher==null) enricher=new MetadataEnricher(this);
        if (youtube==null) youtube=new YoutubeMetadata();
        if(companion==null)companion=new PlexCompanion();
        if(!sessionEventsRegistered){
            sessionManager=getSystemService(MediaSessionManager.class);
            if(sessionManager!=null)try{
                sessionManager.addOnActiveSessionsChangedListener(sessionEvents,new ComponentName(this,MediaListener.class),handler);
                sessionEventsRegistered=true;
            }catch(Exception ignored){sessionEventsRegistered=false;}
        }
        startScreenEvents();
        handler.removeCallbacks(tick); handler.post(tick);
    }
    @Override public void onListenerDisconnected() {
        boolean owner=MonitoringPolicy.ownsCapture(activeListener,this);
        stop();
        if(owner){status="Notification access disconnected";mqttStatus="Waiting for fresh media capture";}
        super.onListenerDisconnected();
        if(!listenerReady&&recoveryAllowed(this))handler.postDelayed(rebind,5000);
    }
    @Override public void onDestroy() { handler.removeCallbacksAndMessages(null); stop(); super.onDestroy(); }
    private void stop() { connected=false; clearWatched();inventoryDirty=true;inventory=Collections.emptyList();inventoryAt=-1;if(screenEventsRegistered)try{unregisterReceiver(screenEvents);}catch(RuntimeException ignored){}screenEventsRegistered=false;cancelRefresh(); handler.removeCallbacks(rebind); if(sessionEventsRegistered&&sessionManager!=null)try{sessionManager.removeOnActiveSessionsChangedListener(sessionEvents);}catch(Exception ignored){} sessionEventsRegistered=false;sessionManager=null; clearArtworkCache(); if(deviceHistory!=null){deviceHistory.breakCapture();deviceHistory=null;} if(MonitoringPolicy.ownsCapture(activeListener,this)){activeListener=null;listenerReady=false;lastCaptureElapsed=-1;genericCandidates=Collections.emptyList();latest=new Snapshot(new JSONObject(),null);finishTechnical(null,"Media listener unavailable");} handler.removeCallbacks(tick); if(mqtt!=null){mqtt.close(); mqtt=null;} if(enricher!=null){enricher.close();enricher=null;} if(youtube!=null){youtube.close();youtube=null;} if(companion!=null){companion.close();companion=null;} plexMusicObserved=false;plexTransitionUntil=0;plexMissingSince=-1;plexThemeWarning=false; }
    static String app(String p) {
        if(p==null)return null;
        if(p.equals("com.plexapp.android")) return "Plex";
        if("com.futo.platformplayer".equals(p)||"com.futo.platformplayer.d".equals(p)||"com.futo.platformplayer.playstore".equals(p))return "Grayjay";
        if("de.danoeh.antennapod".equals(p))return "AntennaPod";
        if("ak.alizandro.smartaudiobookplayer".equals(p))return "Smart AudioBook Player";
        if(p.equals("com.spotify.music")||p.equals("com.spotify.tv.android")) return "Spotify";
        if(p.equals("org.smarttube.stable") || p.equals("org.smarttube.beta") || p.equals("com.liskovsoft.smarttubetv") || p.equals("com.liskovsoft.smarttubetv.beta") || p.equals("com.liskovsoft.smartyoutubetv2")) return "SmartTube";
        if(p.equals("ar.tvplayer.tv") || p.equals("ar.tvplayer.mobile")) return "TiviMate";
        if(p.equals("com.google.android.youtube") || p.equals("com.google.android.youtube.tv")) return "YouTube (test)";
        return null;
    }
    static boolean appEnabled(String a,SharedPreferences prefs){
        if("Plex".equals(a))return prefs.getBoolean("monitor_plex",true);
        if("AntennaPod".equals(a))return ProviderConsent.enabled(prefs,"monitor_antennapod",false);
        if("Smart AudioBook Player".equals(a))return ProviderConsent.enabled(prefs,"monitor_audiobook",false);
        if("Spotify".equals(a))return ProviderConsent.enabled(prefs,"monitor_spotify",false);
        if("Grayjay".equals(a))return prefs.getBoolean("monitor_grayjay",false);
        if("SmartTube".equals(a))return prefs.getBoolean("monitor_smarttube",true);
        if("TiviMate".equals(a))return prefs.getBoolean("monitor_tivimate",true);
        if("YouTube (test)".equals(a))return prefs.getBoolean("youtube",false);
        return false;
    }
    private boolean allowed(String p, SharedPreferences prefs){String known=app(p);return known!=null?appEnabled(known,prefs):GenericMediaPolicy.enabled(prefs,p)&&genericCandidates.contains(p);}
    private static String providerName(String p){String known=app(p);return known==null?p:known;}
    private static void put(JSONObject o,String k,Object v) { try { o.put(k,v==null?JSONObject.NULL:v); } catch(JSONException ignored){} }
    private static final java.util.regex.Pattern URI_OR_CREDENTIAL=java.util.regex.Pattern.compile("https?://|content://|file://|rtsp://|x-plex-token|bearer\\s",java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern SECRET_KEY=java.util.regex.Pattern.compile("token|password|secret|credential|cookie|authorization|api.?key|url|uri",java.util.regex.Pattern.CASE_INSENSITIVE|java.util.regex.Pattern.DOTALL);
    static boolean redactKey(String key){return SECRET_KEY.matcher(key).find();}
    static String safe(Object value) {
        if(value==null) return null;
        String s=String.valueOf(value);
        if(URI_OR_CREDENTIAL.matcher(s).find()) return "[URI or credential-like value omitted]";
        return s.length()>2000?s.substring(0,2000):s;
    }
    private static JSONObject bundle(Bundle b) {
        JSONObject o=new JSONObject(); if(b==null)return o;
        for(String k:b.keySet()) {
            try {
                if(redactKey(k)) { put(o,k,"[redacted]"); continue; }
                Object v=b.get(k);
                if(v instanceof CharSequence) put(o,k,safe(v));
                else if(v instanceof Number || v instanceof Boolean) put(o,k,v);
                else if(v instanceof Bitmap) { Bitmap i=(Bitmap)v; put(o,k,"Bitmap "+i.getWidth()+"×"+i.getHeight()); }
                else if(v!=null) put(o,k,"["+v.getClass().getSimpleName()+"]");
            } catch(Exception ignored){}
        } return o;
    }
    private static String state(int s) { switch(s){
        case PlaybackState.STATE_PLAYING:return "playing"; case PlaybackState.STATE_PAUSED:return "paused"; case PlaybackState.STATE_BUFFERING:return "buffering";
        case PlaybackState.STATE_STOPPED:return "stopped"; case PlaybackState.STATE_CONNECTING:return "connecting"; case PlaybackState.STATE_ERROR:return "error";
        case PlaybackState.STATE_FAST_FORWARDING:return "fast_forwarding"; case PlaybackState.STATE_REWINDING:return "rewinding"; default:return "idle";
    }}
    private static int priority(MediaController c){ PlaybackState p=c.getPlaybackState(); if(p==null)return 0; int s=p.getState(); return s==3?4:s==6?3:s==2?2:1; }
    private static String first(MediaMetadata m,String... keys){ if(m!=null)for(String k:keys){String s=m.getString(k);if(s!=null&&!s.trim().isEmpty())return safe(s);}return null; }
    static byte[] jpeg(Bitmap bitmap){
        if(bitmap==null)return null;
        Bitmap scaled=null;
        try{
            int width=bitmap.getWidth(),height=bitmap.getHeight();
            if(width<1||height<1)return null;
            double ratio=Math.min(1,640.0/Math.max(width,height));
            scaled=Bitmap.createScaledBitmap(bitmap,Math.max(1,(int)(width*ratio)),Math.max(1,(int)(height*ratio)),true);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            return scaled.compress(Bitmap.CompressFormat.JPEG,82,out)?out.toByteArray():null;
        }catch(Exception ignored){return null;}
        finally{if(scaled!=null&&scaled!=bitmap)scaled.recycle();}
    }
    private static final class Placeholder {
        static final byte[] JPEG=create();
        private static byte[] create(){
            Bitmap bitmap=Bitmap.createBitmap(320,180,Bitmap.Config.ARGB_8888);
            try{new Canvas(bitmap).drawColor(Color.rgb(24,33,40));return jpeg(bitmap);}
            finally{bitmap.recycle();}
        }
    }
    static byte[] placeholder(){return Placeholder.JPEG.clone();}
    private void clearArtworkCache(){cachedBitmap.clear();cachedJpeg=null;cachedGeneration=-1;}
    private byte[] sessionArtwork(Bitmap bitmap){
        if(bitmap==null||bitmap.isRecycled()){clearArtworkCache();return null;}
        int generation=bitmap.getGenerationId();
        if(cachedBitmap.get()==bitmap&&cachedGeneration==generation&&cachedJpeg!=null)return cachedJpeg;
        byte[] next=jpeg(bitmap);
        cachedBitmap=new java.lang.ref.WeakReference<>(bitmap);cachedGeneration=generation;cachedJpeg=next;
        return next;
    }
    private static Bitmap bitmap(MediaMetadata m){ if(m!=null)for(String k:new String[]{MediaMetadata.METADATA_KEY_DISPLAY_ICON,MediaMetadata.METADATA_KEY_ART,MediaMetadata.METADATA_KEY_ALBUM_ART})try{Bitmap b=m.getBitmap(k);if(b!=null)return b;}catch(Exception ignored){}return null; }
    // Local SmartTube notification artwork only, tied to the same session and title.
    // Do not fetch remote URLs, inspect unrelated notifications or substitute app icons.
    private Bitmap smartTubeNotificationArt(MediaController controller,MediaMetadata metadata){
        try{
            String title=first(metadata,MediaMetadata.METADATA_KEY_TITLE,MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            if(title==null||title.isEmpty())return null;
            android.service.notification.StatusBarNotification[] notices=getActiveNotifications();
            if(notices==null||notices.length>64)return null;
            Bitmap found=null;
            for(android.service.notification.StatusBarNotification notice:notices){
                if(notice==null||!controller.getPackageName().equals(notice.getPackageName()))continue;
                android.app.Notification n=notice.getNotification();
                if(n==null||n.extras==null||!controller.getSessionToken().equals(n.extras.get(android.app.Notification.EXTRA_MEDIA_SESSION)))continue;
                CharSequence text=n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE);
                if(text==null||!title.equals(text.toString().trim()))continue;
                Object raw=n.extras.get(android.app.Notification.EXTRA_LARGE_ICON);
                if(!(raw instanceof Bitmap))continue;
                Bitmap b=(Bitmap)raw;
                if(b.isRecycled()||b.getWidth()<96||b.getHeight()<54||b.getWidth()<1.25*b.getHeight())continue;
                if(found!=null&&found!=b)return null;
                found=b;
            }
            return found;
        }catch(Exception ignored){return null;}
    }
    // Inspect only current Plex notifications; never retain or export a session token.
    // An active native session always wins. A notification alone is not playback evidence.
    private MediaController notificationPlexController(PlexNoticeCheck check){
        try {
            android.service.notification.StatusBarNotification[] notices=getActiveNotifications();
            if(notices==null){check.fail("read_error");return null;}
            if(notices.length>64){check.fail("scan_limit");return null;}
            MediaController selected=null;
            for(android.service.notification.StatusBarNotification notice:notices){
                if(notice==null||!"com.plexapp.android".equals(notice.getPackageName()))continue;
                android.app.Notification notification=notice.getNotification();
                Object token=notification==null||notification.extras==null?null:
                    notification.extras.get(android.app.Notification.EXTRA_MEDIA_SESSION);
                if(!(token instanceof android.media.session.MediaSession.Token)){check.noToken();continue;}
                MediaController controller=new MediaController(this,(android.media.session.MediaSession.Token)token);
                if(!"com.plexapp.android".equals(controller.getPackageName())){check.wrongOwner();continue;}
                PlaybackState playback=controller.getPlaybackState();
                MediaMetadata metadata=controller.getMetadata();
                if(playback==null){check.noState();continue;}
                boolean titled=first(metadata,MediaMetadata.METADATA_KEY_TITLE,MediaMetadata.METADATA_KEY_DISPLAY_TITLE)!=null;
                long updated=playback.getLastPositionUpdateTime();
                if(!check.accept(titled,playback.getState()==PlaybackState.STATE_PLAYING,
                    playback.getPosition(),playback.getPlaybackSpeed(),updated,SystemClock.elapsedRealtime()-updated))continue;
                if(selected!=null&&!selected.getSessionToken().equals(controller.getSessionToken())){
                    check.fail("ambiguous");return null;
                }
                selected=controller;
            }
            return selected;
        }catch(Exception ignored){check.fail("read_error");return null;}
    }
    @Override public void onNotificationPosted(android.service.notification.StatusBarNotification notice){
        if(notice!=null&&"com.plexapp.android".equals(notice.getPackageName())){inventoryDirty=true;requestCapture();}
    }
    @Override public void onNotificationRemoved(android.service.notification.StatusBarNotification notice){
        if(notice!=null&&"com.plexapp.android".equals(notice.getPackageName())){inventoryDirty=true;requestCapture();}
    }
    private JSONArray sample(boolean detailed){
        SharedPreferences prefs=SecureSettings.open(this);
        boolean enabled=prefs.getBoolean("monitor",true);
        if(enricher!=null)enricher.maintain(enabled);
        if(!enabled&&youtube!=null)youtube.resetSessionArtwork();
        if(mqtt==null||!mqtt.identity().equals(MqttBridge.deviceId(prefs))){if(mqtt!=null)mqtt.close();mqtt=new MqttBridge(this);}
        if(!enabled){ clearWatched();inventoryDirty=true;inventory=Collections.emptyList();inventoryAt=-1;genericCandidates=Collections.emptyList(); if(companion!=null)companion.observe(false,SystemClock.elapsedRealtime());plexMusicObserved=false;plexTransitionUntil=0;plexMissingSince=-1;plexThemeWarning=false; nextCaptureDelay=MonitoringPolicy.captureDelay(true,false,0,false,sessionEventsRegistered); clearArtworkCache(); if(deviceHistory!=null)deviceHistory.breakCapture(); status="Monitoring paused"; latest=new Snapshot(new JSONObject(),null); if(mqtt!=null)mqtt.offer(latest,false);return detailed?new JSONArray():null; }
        MediaSessionManager manager=(MediaSessionManager)getSystemService(MEDIA_SESSION_SERVICE);
        boolean readers=handset&&(TivimateReader.captureRequired(prefs)||PlexReader.requiresActiveCapture(prefs));
        boolean historyEnabled=handset&&(prefs.getBoolean("offline_journal_enabled",false)||prefs.getBoolean(LocalHistory.ENABLED,false));
        boolean efficiency=HandsetCapturePolicy.eligible(handset,sessionEventsRegistered,screenEventsRegistered,readers||historyEnabled,detailed);
        List<MediaController> sessions=readInventory(manager,efficiency);
        discoverGenericSessions(sessions);
        int observedSessionCount=sessions.size();
        int observedPlexSessions=0;
        for(MediaController controller:sessions)if("Plex".equals(app(controller.getPackageName())))observedPlexSessions++;
        boolean recoveredPlex=false;
        PlexNoticeCheck noticeCheck=null;
        if(observedPlexSessions==0&&prefs.getBoolean("monitor_plex",true)){
            noticeCheck=new PlexNoticeCheck();
            MediaController recovered=notificationPlexController(noticeCheck);
            if(recovered!=null){sessions.add(recovered);recoveredPlex=true;}
        }
        sessions.removeIf(c->!allowed(c.getPackageName(),prefs)); sessions.sort((a,b)->Integer.compare(priority(b),priority(a)));
        watch(efficiency&&!recoveredPlex&&observedSessionCount==1&&sessions.size()==1&&HandsetCapturePolicy.knownProvider(app(sessions.get(0).getPackageName()))?sessions.get(0):null);
        JSONArray raw=detailed?new JSONArray():null;
        JSONObject current=new JSONObject(); byte[] art=null; String plexId=null; String smartTubeArtUri="";
        put(current,"schema_version",2); put(current,"app_version",BuildConfig.VERSION_NAME); put(current,"app_version_code",BuildConfig.VERSION_CODE); put(current,"device_model",android.os.Build.MODEL); put(current,"state","idle"); put(current,"session_count",sessions.size()); put(current,"android_session_count",observedSessionCount); put(current,"android_plex_session_count",observedPlexSessions); put(current,"plex_monitor_enabled",prefs.getBoolean("monitor_plex",true));
        if(noticeCheck!=null)put(current,"plex_notification_check",noticeCheck.result());
        put(current,"plex_notification_recovery",recoveredPlex?"fresh_controller":"not_available");
        
        for(int i=0;i<sessions.size();i++){
            // Secondary sessions need metadata only for the explicit technical
            // details; the independent competing-playback check below remains.
            if(i!=0&&raw==null)continue;
            MediaController c=sessions.get(i); MediaMetadata m=c.getMetadata(); PlaybackState p=c.getPlaybackState();
            if(raw!=null){
            JSONObject d=new JSONObject(); put(d,"package",c.getPackageName()); put(d,"app",providerName(c.getPackageName()));
            JSONObject metadata=new JSONObject(); if(m!=null)for(String k:m.keySet())try{
                if(redactKey(k)){put(metadata,k,"[redacted]");continue;}
                Bitmap b=null; try{b=m.getBitmap(k);}catch(Exception ignored){}
                if(b!=null){put(metadata,k,"Bitmap "+b.getWidth()+"×"+b.getHeight());continue;}
                String s=null;try{s=m.getString(k);}catch(Exception ignored){}
                if(s!=null){put(metadata,k,safe(s));continue;}
                if(k.equals(MediaMetadata.METADATA_KEY_DURATION)||k.equals(MediaMetadata.METADATA_KEY_TRACK_NUMBER)||k.equals(MediaMetadata.METADATA_KEY_DISC_NUMBER)||k.equals(MediaMetadata.METADATA_KEY_YEAR)||k.equals(MediaMetadata.METADATA_KEY_NUM_TRACKS)||k.equals(MediaMetadata.METADATA_KEY_BT_FOLDER_TYPE)||k.equals("androidx.media3.session.EXTRAS_KEY_MEDIA_TYPE_COMPAT"))put(metadata,k,m.getLong(k));
                else put(metadata,k,"[value not exposed as text or recognised number]");
            }catch(Exception ignored){}
            put(d,"metadata",metadata); put(d,"session_extras",bundle(c.getExtras()));
            if(p!=null){put(d,"playback_state",state(p.getState()));put(d,"position_ms",p.getPosition());put(d,"buffered_position_ms",p.getBufferedPosition());put(d,"speed",p.getPlaybackSpeed());put(d,"supported_actions",p.getActions());put(d,"playback_extras",bundle(p.getExtras()));}
            raw.put(d);
            }
            if(i!=0)continue;
            if(recoveredPlex&&"Plex".equals(app(c.getPackageName())))put(current,"playback_evidence","plex_notification_session");
            put(current,"app",providerName(c.getPackageName())); put(current,"package",c.getPackageName());
            if(app(c.getPackageName())==null){put(current,"generic_media_provider",true);put(current,"content_type",GenericMediaPolicy.classify(prefs,c.getPackageName(),first(m,MediaMetadata.METADATA_KEY_GENRE)));put(current,"metadata_source","Android media session");}
            put(current,"title",first(m,MediaMetadata.METADATA_KEY_TITLE,MediaMetadata.METADATA_KEY_DISPLAY_TITLE));
            put(current,"subtitle",first(m,MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)); put(current,"description",first(m,MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION));
            if("Spotify".equals(current.optString("app")))put(current,"content_type","music");
            if("AntennaPod".equals(current.optString("app"))) {put(current,"content_type","podcast");put(current,"metadata_source","Android media session");}
            if("Smart AudioBook Player".equals(current.optString("app"))) {put(current,"content_type","audiobook");put(current,"metadata_source","Android media session");}
            if("Grayjay".equals(current.optString("app"))){put(current,"content_type","video");put(current,"metadata_source","Android media session");put(current,"channel_name",first(m,MediaMetadata.METADATA_KEY_ARTIST));}
            put(current,"artist",first(m,MediaMetadata.METADATA_KEY_ARTIST));put(current,"album",first(m,MediaMetadata.METADATA_KEY_ALBUM));put(current,"genre",first(m,MediaMetadata.METADATA_KEY_GENRE));
            Long duration=m!=null&&m.containsKey(MediaMetadata.METADATA_KEY_DURATION)&&m.getLong(MediaMetadata.METADATA_KEY_DURATION)>0?m.getLong(MediaMetadata.METADATA_KEY_DURATION):null;
            put(current,"duration_ms",duration);
            if("Plex".equals(current.optString("app"))){
                plexId=MetadataEnricher.plexId(m==null?null:m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID));
                MetadataEnricher.normalizePlex(current,plexId);
            }else if(YoutubeMetadata.supported(current.optString("app"))){YoutubeMetadata.normalize(current,c,m,p);smartTubeArtUri=YoutubeMetadata.sessionArtworkUri(current,m);}
            if(p!=null){long pos=p.getPosition();if(pos>=0&&p.getState()==PlaybackState.STATE_PLAYING&&p.getLastPositionUpdateTime()>0)pos+=(long)(Math.max(0,SystemClock.elapsedRealtime()-p.getLastPositionUpdateTime())*(double)p.getPlaybackSpeed());
                if(pos>=0&&duration!=null)pos=Math.min(pos,duration);put(current,"position_ms",pos<0?null:pos);put(current,"remaining_ms",pos>=0&&duration!=null?Math.max(0,duration-pos):null);put(current,"buffered_position_ms",p.getBufferedPosition()>=0?p.getBufferedPosition():null);put(current,"state",state(p.getState()));put(current,"speed",p.getPlaybackSpeed());put(current,"supported_actions",p.getActions());put(current,"progress_pct",pos>=0&&duration!=null?Math.round(1000.0*pos/duration)/10.0:null);}
            Bitmap sessionBitmap=bitmap(m);
            boolean notificationArt=false;
            if(sessionBitmap==null&&"SmartTube".equals(current.optString("app"))){
                sessionBitmap=smartTubeNotificationArt(c,m);notificationArt=sessionBitmap!=null;
            }
            art=sessionArtwork(sessionBitmap);put(current,"artwork_available",art!=null);
            if(art!=null)put(current,"artwork_source",notificationArt?"Android media notification":"Android media session");
        }
        if(sessions.isEmpty()){clearArtworkCache();put(current,"artwork_available",false);}
        byte[][] plexPosters=new byte[2][];
        if(enricher!=null&&"Plex".equals(current.optString("app"))) art=enricher.enrich(current,art,plexId,plexPosters);
        if(youtube!=null){if(YoutubeMetadata.supported(current.optString("app")))art=youtube.artwork(current,art,prefs,smartTubeArtUri);else youtube.resetSessionArtwork();}
        put(current,"artwork_available",art!=null);
        String artApp=current.optString("app"),artTitle=current.optString("title");
        TivimateReader.appendObservation(current,this,prefs);
        // A reader can promote or replace the observed media identity. Never
        // attribute artwork from the original Android session to another item.
        if(!artApp.equals(current.optString("app"))||!artTitle.equals(current.optString("title"))){
            art=null;current.remove("artwork_source");clearArtworkCache();put(current,"artwork_available",false);
            plexPosters[0]=null;plexPosters[1]=null;
        }
        if("TiviMate".equals(current.optString("app"))&&"vod".equals(current.optString("tivimate_mode"))&&current.has("tivimate_vod_progress_status")){
            // The observed VOD title can differ from a stale session artwork.
            // Only use artwork matched to the current VOD candidate.
            art=null;current.remove("artwork_source");
            if(enricher!=null)art=enricher.enrich(current,null,null);
            put(current,"artwork_available",art!=null);
        }
        PlexReader.append(current,prefs);

        // Diagnostics only: public audio configurations are anonymous, not Plex attribution.
        // Restrict to consented Plex foreground observations, including transitions when Companion is enabled.
        boolean competingPlayback=false;
        for(MediaController c:sessions){
            PlaybackState p=c.getPlaybackState();
            if(p!=null&&(p.getState()==PlaybackState.STATE_PLAYING||p.getState()==PlaybackState.STATE_BUFFERING||p.getState()==PlaybackState.STATE_CONNECTING))competingPlayback=true;
        }
        if(prefs.getBoolean("monitor_plex",true)&&PlexReader.recentForeground(prefs,SystemClock.elapsedRealtime())
            &&((observedPlexSessions==0&&!recoveredPlex&&!competingPlayback&&"episode_unavailable".equals(current.optString("plex_reader_status")))
                ||(companion!=null&&PlexCompanion.enabled(prefs)))){
            try{
                android.media.AudioManager audio=getSystemService(android.media.AudioManager.class);
                if(audio!=null){
                    java.util.List<android.media.AudioPlaybackConfiguration> configs=audio.getActivePlaybackConfigurations();
                    PlexAudioCounts counts=new PlexAudioCounts();
                    for(android.media.AudioPlaybackConfiguration config:configs){
                        android.media.AudioAttributes attrs=config.getAudioAttributes();
                        if(attrs!=null)counts.add(attrs.getUsage(),attrs.getContentType());
                    }
                    put(current,"plex_audio_probe","anonymous_device_activity");
                    put(current,"plex_audio_media_count",counts.media);
                    put(current,"plex_audio_movie_count",counts.movie);
                    put(current,"plex_audio_music_count",counts.music);
                }
            }catch(Exception ignored){put(current,"plex_audio_probe","unavailable");}
        }

        long now=SystemClock.elapsedRealtime();
        boolean foreground=PlexReader.recentForeground(prefs,now);
        boolean eligible=companion!=null&&PlexCompanion.enabled(prefs)&&getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
            &&foreground&&observedSessionCount==0&&!recoveredPlex&&!competingPlayback&&"idle".equals(current.optString("state"))&&current.optInt("session_count")==0;
        if(companion!=null){
            companion.observe(eligible,now);
            if(eligible&&companion.append(current,now)){art=null;put(current,"artwork_available",false);}
            else if(!eligible)put(current,"plex_companion_status",PlexCompanion.enabled(prefs)?"not_eligible":"disabled");
        }
        boolean audioKnown="anonymous_device_activity".equals(current.optString("plex_audio_probe"));
        boolean music=foreground&&audioKnown&&current.optInt("plex_audio_music_count",0)>0;
        if(foreground&&audioKnown&&plexMusicObserved&&!music)plexTransitionUntil=now+20000;
        if(audioKnown||!foreground)plexMusicObserved=music;
        if(!foreground)plexTransitionUntil=0;
        put(current,"plex_transition_recovery",now<plexTransitionUntil?"active":"idle");
        if("Plex".equals(current.optString("app")))put(current,"plex_detection_source",current.optString("playback_evidence","android_media_session"));
        else put(current,"plex_detection_source","none");
        if(enricher!=null&&"local_overlay_progress".equals(current.optString("playback_evidence"))){
            art=enricher.enrich(current,null,null);
            put(current,"artwork_available",art!=null);
        }
        boolean missing=PlexActivityHint.themeWorkaround(current,0);
        if(!missing){plexMissingSince=-1;plexThemeWarning=false;}
        else {if(plexMissingSince<0)plexMissingSince=now;plexThemeWarning=now-plexMissingSince>=10000;}
        put(current,"plex_troubleshooting",plexThemeWarning?"theme_music_workaround":"none");
        put(current,"local_history_status",deviceHistory==null?"unavailable":!deviceHistory.enabled()?"disabled":deviceHistory.failed()?"write_error":"ready");
        MonitoringService.appendHealth(this,current);MqttBridge.appendHealth(current);put(current,"monitoring_capture_failures",captureFailures);
        put(current,"captured_at_ms",System.currentTimeMillis());
        put(current,"history_recording_allowed",ProviderConsent.historyAllowed(prefs,current));
        if(!"Plex".equals(current.optString("app"))||!"episode".equals(current.optString("content_type"))||!"Plex server".equals(current.optString("metadata_source"))){plexPosters[0]=null;plexPosters[1]=null;}
        put(current,"plex_show_artwork_available",plexPosters[0]!=null);put(current,"plex_season_artwork_available",plexPosters[1]!=null);
        Snapshot next=new Snapshot(current,art,plexPosters[0],plexPosters[1]);lastCaptureElapsed=next.capturedElapsed;latest=next;status="Monitoring active · "+sessions.size()+" matching sessions";
        String fp=current.optString("app")+"|"+current.optString("title")+"|"+current.optString("state")+"|"+current.optString("artwork_available")+"|"+current.optString("metadata_status")+"|"+current.optString("episode_number")+"|"+sessions.size()+"|"+current.optString("plex_troubleshooting")+"|"+current.optString("plex_detection_source")+"|"+current.optString("local_history_status");
        if(!fp.equals(fingerprint)){fingerprint=fp;history.add(current.toString());}
        if(mqtt!=null)mqtt.offer(next,true);
        if(deviceHistory!=null)deviceHistory.offer(next);
        boolean readerDemand=TivimateReader.captureRequired(prefs)||PlexReader.requiresActiveCapture(prefs)||foreground||eligible;
        nextCaptureDelay=MonitoringPolicy.captureDelay(true,true,sessions.size(),readerDemand,sessionEventsRegistered);
        long adaptive=HandsetCapturePolicy.delay(nextCaptureDelay,efficiency&&!readerDemand&&!recoveredPlex,efficiency&&screenOff(),observedSessionCount,sessions.size(),current.optString("state"),watchedController!=null);
        if(adaptive>nextCaptureDelay){if(adaptive==HandsetCapturePolicy.IDLE_MS)adaptiveIdle++;else adaptivePaused++;nextCaptureDelay=adaptive;}
        if(now<plexTransitionUntil&&current.optInt("session_count")==0)nextCaptureDelay=Math.min(nextCaptureDelay,1000L);
        return raw;
    }
    static void clearDiagnosticHistory(){history.clear();}
    private static String export(Snapshot snapshot,JSONArray raw,String unavailable){
        JSONObject o=new JSONObject();put(o,"note","Diagnostic values are app-reported; some metadata strings can still contain personal information. Review before sharing.");
        put(o,"status",status);put(o,"mqtt",MqttBridge.diagnostics());put(o,"current",snapshot.state);
        put(o,"sessions",raw==null?new JSONArray():raw);
        if(raw==null)put(o,"sessions_status",unavailable);
        else if(!snapshot.state.has("captured_at_ms"))put(o,"sessions_status","Monitoring paused");
        JSONArray h=new JSONArray();for(String s:history.copy())try{h.put(new JSONObject(s));}catch(Exception ignored){}
        put(o,"recent_changes",h);try{return o.toString(2);}catch(Exception e){return o.toString();}
    }
}
