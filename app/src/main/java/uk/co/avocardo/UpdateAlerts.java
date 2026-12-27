package uk.co.avocardo;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

/** Device-local, opt-in update alerts. No Home Assistant, MQTT, or account data. */
final class UpdateAlerts {
    private UpdateAlerts(){}
    static final String OPEN_UPDATES="uk.co.avocardo.OPEN_UPDATES";
    static final String CHANNEL="avocardo_software_updates";
    static final int JOB=0x41564f;
    private static final int NOTICE=0x415650;
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("avocardo_update_alerts",Context.MODE_PRIVATE);}
    static boolean enabled(Context c){return prefs(c).getBoolean("enabled",false);}
    // Preserve explicit opt-out; a manually installed beta defaults to its own channel.
    static boolean betaEnabled(Context c){return prefs(c).getBoolean("beta_updates",BuildConfig.BETA_BUILD);}
    static synchronized void setBetaEnabled(Context c,boolean on){
        if(betaEnabled(c)==on)return;
        prefs(c).edit().putBoolean("beta_updates",on).remove("notified_code").apply();
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(manager!=null)manager.cancel(NOTICE);
    }
    static boolean eligible(boolean enabled,boolean allowed,long installed,long notified,long candidate){
        return enabled&&allowed&&candidate>installed&&candidate>notified;
    }
    static boolean canPost(Context c){
        if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(manager==null||!manager.areNotificationsEnabled())return false;
        NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
        return channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static synchronized void setEnabled(Context c,boolean on){
        prefs(c).edit().putBoolean("enabled",on).apply();
        ensureScheduled(c);
    }
    static synchronized boolean ensureScheduled(Context c){
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(manager!=null){
            NotificationChannel channel=new NotificationChannel(CHANNEL,"Software updates",NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("New versions of AvoCARDo");
            manager.createNotificationChannel(channel);
            if(!enabled(c)||prefs(c).getLong("notified_code",0)<=BuildConfig.VERSION_CODE)manager.cancel(NOTICE);
        }
        if(scheduler==null)return false;
        try{
            if(!enabled(c)||!canPost(c)){scheduler.cancel(JOB);return false;}
            if(scheduler.getPendingJob(JOB)!=null)return true;
            JobInfo job=new JobInfo.Builder(JOB,new ComponentName(c,UpdateCheckJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(GitHubUpdates.CHECK_INTERVAL_MS)
                .setPersisted(true).build();
            return scheduler.schedule(job)==JobScheduler.RESULT_SUCCESS;
        }catch(RuntimeException unavailable){return false;}
    }
    static synchronized void offer(Context c,GitHubUpdates.Candidate candidate){
        if(candidate==null||!GitHubUpdates.channelMatches(betaEnabled(c),candidate.beta)||!eligible(enabled(c),canPost(c),BuildConfig.VERSION_CODE,prefs(c).getLong("notified_code",0),candidate.code))return;
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(manager==null)return;
        try{
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Software updates",NotificationManager.IMPORTANCE_DEFAULT));
            if(!canPost(c))return;
            Intent open=new Intent(c,MainActivity.class).setAction(OPEN_UPDATES).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent tap=PendingIntent.getActivity(c,NOTICE,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification notification=new Notification.Builder(c,CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(candidate.beta?"AvoCARDo beta update available":"AvoCARDo update available")
                .setContentText(candidate.displayVersion()+" is ready. Tap to see what’s new.")
                .setContentIntent(tap).setAutoCancel(true).setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_STATUS).build();
            manager.notify(NOTICE,notification);
            prefs(c).edit().putLong("notified_code",candidate.code).apply();
        }catch(RuntimeException unavailable){/* Permission or OS policy may have changed. */}
    }
}
