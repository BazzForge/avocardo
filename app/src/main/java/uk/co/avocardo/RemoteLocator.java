package uk.co.avocardo;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.SystemClock;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Only the confirmed NVIDIA locator; never accept an arbitrary intent or component. */
final class RemoteLocator {
    static final String PACKAGE="com.nvidia.remotelocator";
    static final String ACTIVITY="com.nvidia.remotelocator.RemoteLocatorActivity";
    static final String PREF="shield_remote_locator_enabled";
    static final String PAYLOAD="PRESS";
    private static long lastLaunch=-1;
    static volatile String status="Not tested";
    private RemoteLocator(){}
    static Intent intent(){
        return new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(PACKAGE,ACTIVITY))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
    static boolean supported(Context context){
        try{
            ActivityInfo a=context.getPackageManager().getActivityInfo(new ComponentName(PACKAGE,ACTIVITY),0);
            return "NVIDIA".equalsIgnoreCase(android.os.Build.MANUFACTURER)&&a.exported&&a.enabled&&a.applicationInfo.enabled
                &&(a.permission==null||context.checkSelfPermission(a.permission)==android.content.pm.PackageManager.PERMISSION_GRANTED);
        }catch(Exception unavailable){return false;}
    }
    static boolean validMessage(byte[] bytes,boolean retained,boolean duplicate){
        return !retained&&!duplicate&&Arrays.equals(PAYLOAD.getBytes(StandardCharsets.UTF_8),bytes);
    }
    static synchronized String launch(Context context){
        if(!supported(context))return status="Locator unavailable on this device";
        long now=SystemClock.elapsedRealtime();
        if(lastLaunch>=0&&now-lastLaunch<10000)return status="Rate limited — retry after 10 seconds";
        lastLaunch=now;
        try{
            context.startActivity(intent());
            return status="Locator launch requested — listen for the remote; background launch may be blocked";
        }catch(RuntimeException e){return status="Locator launch blocked: "+e.getClass().getSimpleName();}
    }
}
