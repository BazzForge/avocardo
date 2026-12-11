package uk.co.avocardo;

import android.content.Context;
import android.view.Window;
import android.view.WindowManager;

/** Local explicit consent; not part of settings backups, QR transfer or MQTT. */
final class ScreenshotPolicy {
    private static final String STORE="local_privacy";
    private static final String ALLOW="allow_screenshots";
    private static volatile boolean denyAfterFailedWrite;
    private ScreenshotPolicy(){}
    static boolean allowed(Context context){
        return !denyAfterFailedWrite&&context.getApplicationContext().getSharedPreferences(STORE,Context.MODE_PRIVATE).getBoolean(ALLOW,false);
    }
    static synchronized boolean save(Context context,boolean value){
        android.content.SharedPreferences prefs=context.getApplicationContext().getSharedPreferences(STORE,Context.MODE_PRIVATE);
        if(!value)denyAfterFailedWrite=true;
        boolean saved=prefs.edit().putBoolean(ALLOW,value).commit();
        denyAfterFailedWrite=!saved;
        // Android can update the in-memory value even when writing to disk fails.
        if(!saved&&value)prefs.edit().putBoolean(ALLOW,false).apply();
        return saved;
    }
    static void apply(Context context,Window window,boolean sensitive){
        if(window==null)return;
        if(sensitive&&!allowed(context))window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
}
