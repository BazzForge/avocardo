package uk.co.avocardo;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import org.json.JSONObject;

/** Visible, explicitly user-started service. OS sticky restart only; no boot receiver or wake lock. */
public class MonitoringService extends Service {
    private static final String CHANNEL="avocardo_monitor";
    private static final String STOP="uk.co.avocardo.STOP_MONITOR_SERVICE";
    private static volatile boolean running=false;
    private static volatile boolean revokedInProcess;
    private static volatile int starts=0,rebindRequests=0,watchdogChecks=0,watchdogRefreshes=0;
    private long lastRebind=-1, lastAttemptCapture=-2,attemptUptime=-1,lastGuideCheck=-1;
    static int watchdogChecks(){return watchdogChecks;}
    static int watchdogRefreshes(){return watchdogRefreshes;}
    static int rebindRequests(){return rebindRequests;}
    private boolean receiverRegistered=false;
    private boolean retryNotice;
    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    static boolean authorized(Context c){return !revokedInProcess&&SecureSettings.open(c).getBoolean(MonitoringPolicy.AUTHORIZED,false);}
    static boolean running(){return running;}
    static boolean batteryExempt(Context c){PowerManager p=c.getSystemService(PowerManager.class);return p!=null&&p.isIgnoringBatteryOptimizations(c.getPackageName());}
    static boolean backgroundRestricted(Context c){ActivityManager a=c.getSystemService(ActivityManager.class);return Build.VERSION.SDK_INT>=28&&a!=null&&a.isBackgroundRestricted();}
    static void start(Context c){
        SharedPreferences p=SecureSettings.open(c);
        if(!((SecureSettings)p).ready()||!p.getBoolean("monitor",true))throw new IllegalStateException("Monitoring disabled");
        if(!p.edit().putBoolean(MonitoringPolicy.AUTHORIZED,true).commit())throw new IllegalStateException("Cannot save monitoring consent");
        revokedInProcess=false;
        try{c.startForegroundService(new Intent(c,MonitoringService.class));}
        catch(RuntimeException failure){
            if(!revoke(c))failure.addSuppressed(new IllegalStateException("Monitoring consent revocation could not be saved"));
            throw failure;
        }
    }
    private static boolean revoke(Context c){
        revokedInProcess=true;
        return SecureSettings.open(c).edit().putBoolean(MonitoringPolicy.AUTHORIZED,false).commit();
    }
    static void stop(Context c){
        // Stop immediately even if revocation cannot be written to disk.
        boolean saved=revoke(c);
        c.stopService(new Intent(c,MonitoringService.class));
        if(!saved)android.widget.Toast.makeText(c,R.string.monitoring_revocation_not_saved,android.widget.Toast.LENGTH_LONG).show();
    }
    static void appendHealth(Context c,JSONObject state){
        try{state.put("monitoring_service_authorized",authorized(c)).put("monitoring_service_active",running)
            .put("monitoring_service_starts",starts).put("monitoring_listener_ready",MediaListener.listenerReady)
            .put("monitoring_rebind_requests",rebindRequests).put("monitoring_battery_optimization_exempt",batteryExempt(c))
            .put("monitoring_background_restricted",backgroundRestricted(c));}catch(Exception ignored){}
    }
    private boolean allowed(){
        SecureSettings p=SecureSettings.open(this);
        // Only an already-consented service may wait for a bounded recovery.
        // Permanent failure, monitoring disabled or consent revoked still stop it.
        return MonitoringPolicy.serviceAllowed(authorized(this),p.getBoolean("monitor",true),p.readyOrRetrying());
    }
    private void check(){
        if(!allowed()){stopSelf();return;}
        boolean waiting=SecureSettings.open(this).retryPending();
        if(waiting!=retryNotice){
            retryNotice=waiting;
            try{
                if(Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED)
                    getSystemService(NotificationManager.class).notify(42,notification(waiting));
            }
            catch(RuntimeException ignored){}
        }
        // Do not do watchdog, rebind or guide work until storage is ready.
        if(!MediaListener.recoveryAllowed(this))return;
        watchdogChecks++;
        long now=SystemClock.elapsedRealtime(),uptime=SystemClock.uptimeMillis(),captured=MediaListener.lastCaptureElapsed;
        boolean stale=!MonitoringPolicy.freshCapture(captured>=0,captured,now);
        boolean attempted=lastAttemptCapture!=-2&&lastAttemptCapture==captured;
        if(MediaListener.listenerReady&&stale&&!attempted){
            MediaListener.refreshCapture();watchdogRefreshes++;
            lastAttemptCapture=captured;attemptUptime=uptime;
        }else if(!stale||!MediaListener.listenerReady){lastAttemptCapture=-2;attemptUptime=-1;}
        boolean gracePassed=attempted&&MonitoringPolicy.captureRecoveryGracePassed(uptime,attemptUptime);
        if(MonitoringPolicy.watchdogRebind(MediaListener.listenerReady,stale,gracePassed,now,lastRebind)){
            lastRebind=now;
            // Rebind only with existing notification access. Never grant or bypass permissions.
            boolean requested=MediaListener.listenerReady&&stale?MediaListener.recoverStaleListener():MediaListener.requestRecovery(this);
            if(requested){rebindRequests++;lastAttemptCapture=-2;attemptUptime=-1;}
        }
        // Guide auto-refresh has an hourly minimum interval, so checking once
        // per minute is sufficient; manual refresh and guide data are unchanged.
        if(MonitoringPolicy.due(now,lastGuideCheck,60000L)){lastGuideCheck=now;TivimateRefresh.tick(this);}
    }
    private final Runnable checkListener=new Runnable(){public void run(){if(!allowed()){stopSelf();return;}check();handler.postDelayed(this,MonitoringPolicy.WATCHDOG_MS);}};
    private final BroadcastReceiver wake=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
        if(!running||!allowed())return;
        if(MediaListener.recoveryAllowed(MonitoringService.this))MediaListener.refreshCapture();
        handler.removeCallbacks(checkListener);handler.post(checkListener);
    }};
    @Override public IBinder onBind(Intent intent){return null;}
    private Notification notification(boolean waiting){
        PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,MonitoringService.class).setAction(STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("AvoCARDo background monitoring")
            .setContentText(waiting?"Secure storage temporarily unavailable; waiting to retry.":"Watching your selected media apps and sending updates if connected.")
            .setContentIntent(open).setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder(null,"Stop persistent service",stop).build()).build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&STOP.equals(intent.getAction())){stop(this);stopSelf();return START_NOT_STICKY;}
        if(!allowed()){stopSelf();return START_NOT_STICKY;}
        NotificationManager manager=getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,"AvoCARDo monitoring",NotificationManager.IMPORTANCE_LOW));
        retryNotice=SecureSettings.open(this).retryPending();
        Notification n=notification(retryNotice);
        if(Build.VERSION.SDK_INT>=34)startForeground(42,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(42,n);
        if(!running){running=true;starts++;}
        if(!receiverRegistered){
            IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_USER_PRESENT);
            try{if(Build.VERSION.SDK_INT>=33)registerReceiver(wake,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(wake,f);receiverRegistered=true;}catch(Exception ignored){}
        }
        if(MediaListener.recoveryAllowed(this))MediaListener.refreshCapture();
        handler.removeCallbacks(checkListener);handler.post(checkListener);
        // Android may recreate this already-authorized foreground service with a null intent.
        return START_STICKY;
    }
    @Override public void onDestroy(){
        running=false;handler.removeCallbacks(checkListener);
        if(receiverRegistered){try{unregisterReceiver(wake);}catch(Exception ignored){}receiverRegistered=false;}
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}

