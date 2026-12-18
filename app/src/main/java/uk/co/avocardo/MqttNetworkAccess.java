package uk.co.avocardo;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import java.util.Objects;

/** Only observes the app's default network. No Wi-Fi scans, GPS, IP geolocation,
 * packet probes or added timers. SSIDs never leave private local settings.
 */
final class MqttNetworkAccess {
    private final Context context;
    private final ConnectivityManager connectivity;
    private final Runnable wake;
    private ConnectivityManager.NetworkCallback observer;
    private Network observedNetwork;
    private String observedName;
    private long legacyAttempt=-1,registrationAttempt=-1;

    MqttNetworkAccess(Context context,Runnable wake){
        this.context=context.getApplicationContext();
        connectivity=this.context.getSystemService(ConnectivityManager.class);
        this.wake=wake;
    }
    static boolean foregroundPermission(Context c){
        try{
            if(c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return false;
            if(c.checkSelfPermission(Manifest.permission.ACCESS_WIFI_STATE)!=PackageManager.PERMISSION_GRANTED)return false;
            LocationManager manager=c.getSystemService(LocationManager.class);
            if(Build.VERSION.SDK_INT>=28)return manager!=null&&manager.isLocationEnabled();
            return Settings.Secure.getInt(c.getContentResolver(),Settings.Secure.LOCATION_MODE,Settings.Secure.LOCATION_MODE_OFF)!=Settings.Secure.LOCATION_MODE_OFF;
        }catch(RuntimeException unavailable){return false;}
    }
    static boolean backgroundPermission(Context c){
        return foregroundPermission(c)&&(Build.VERSION.SDK_INT<29
            ||c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)==PackageManager.PERMISSION_GRANTED);
    }
    static String permissionDescription(Context c){
        if(!foregroundPermission(c))return "Wi-Fi recognition needs precise location permission and Android location enabled. No GPS coordinates are requested.";
        if(!backgroundPermission(c))return "Background Wi-Fi recognition needs location permission set to Allow all the time. VPN recognition works without location permission.";
        return "Wi-Fi recognition permission available. AvoCARDo only reads the connected Wi-Fi name.";
    }
    /** Explicit user action or older platform fallback. No saved-networks list. */
    @SuppressWarnings("deprecation")
    static String currentWifi(Context c){
        try{
            if(!foregroundPermission(c))return null;
            ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
            Network before=cm==null?null:cm.getActiveNetwork();
            NetworkCapabilities caps=before==null?null:cm.getNetworkCapabilities(before);
            if(caps==null||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))return null;
            WifiManager manager=c.getApplicationContext().getSystemService(WifiManager.class);
            WifiInfo wifi=manager==null?null:manager.getConnectionInfo();
            if(wifi==null||!before.equals(cm.getActiveNetwork()))return null;
            return MqttNetworkPolicy.observedName(wifi.getSSID());
        }catch(RuntimeException unavailable){return null;}
    }
    // Called only by the existing serialized MQTT worker. Android 12+ supplies
    // WifiInfo keyed by this exact default Network (not a global Wi-Fi guess).
    synchronized void configure(boolean needed){
        boolean want=needed&&backgroundPermission(context);
        if(!want){stop();return;}
        if(Build.VERSION.SDK_INT<31||observer!=null||connectivity==null)return;
        long now=SystemClock.elapsedRealtime();
        if(!MonitoringPolicy.due(now,registrationAttempt,60000L))return;
        registrationAttempt=now;
        ConnectivityManager.NetworkCallback cb=new ConnectivityManager.NetworkCallback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO){
            @Override public void onCapabilitiesChanged(Network network,NetworkCapabilities caps){
                String name=null;
                if(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                    &&caps.getTransportInfo() instanceof WifiInfo)
                    name=MqttNetworkPolicy.observedName(((WifiInfo)caps.getTransportInfo()).getSSID());
                boolean changed;
                synchronized(MqttNetworkAccess.this){
                    if(observer!=this)return;
                    changed=!Objects.equals(observedNetwork,network)||!Objects.equals(observedName,name);
                    observedNetwork=network;observedName=name;
                }
                if(changed)wake.run();
            }
            @Override public void onLost(Network network){
                boolean changed=false;
                synchronized(MqttNetworkAccess.this){
                    if(observer==this&&Objects.equals(observedNetwork,network)){observedNetwork=null;observedName=null;changed=true;}
                }
                if(changed)wake.run();
            }
        };
        observer=cb;
        try{connectivity.registerDefaultNetworkCallback(cb);}
        catch(RuntimeException unavailable){observer=null;observedNetwork=null;observedName=null;}
    }
    synchronized void stop(){
        ConnectivityManager.NetworkCallback old=observer;
        observer=null;observedNetwork=null;observedName=null;legacyAttempt=-1;registrationAttempt=-1;
        if(old!=null&&connectivity!=null)try{connectivity.unregisterNetworkCallback(old);}catch(RuntimeException ignored){}
    }
    // Legacy API reads once per Network, or retries a redacted observation no
    // more than once per minute while the already-existing worker is running.
    private synchronized String observed(Network network){
        if(Build.VERSION.SDK_INT>=31)return Objects.equals(network,observedNetwork)?observedName:null;
        long now=SystemClock.elapsedRealtime();
        if(!Objects.equals(network,observedNetwork)||observedName==null&&MonitoringPolicy.due(now,legacyAttempt,60000L)){
            observedName=currentWifi(context);observedNetwork=network;legacyAttempt=now;
        }
        return observedName;
    }
    MqttNetworkPolicy.Decision decision(SharedPreferences prefs){
        return evaluate(context,prefs,false,this);
    }
    /** Explicit manual operation; still obey the saved rule, using the user's
     * foreground permission where available. No new background observer. */
    static MqttNetworkPolicy.Decision manual(Context c,SharedPreferences prefs){
        return evaluate(c,prefs,true,null);
    }
    private static MqttNetworkPolicy.Decision evaluate(Context c,SharedPreferences prefs,boolean manual,MqttNetworkAccess access){
        try{
            if(!prefs.getBoolean(MqttNetworkPolicy.RESTRICT,false))return MqttNetworkPolicy.Decision.UNRESTRICTED;
            boolean allowVpn=prefs.getBoolean(MqttNetworkPolicy.VPN,true);
            String home=prefs.getString(MqttNetworkPolicy.HOME,"");
            ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
            if(cm==null)return MqttNetworkPolicy.Decision.UNKNOWN;
            Network network=cm.getActiveNetwork();
            if(network==null)return MqttNetworkPolicy.Decision.NO_DEFAULT;
            NetworkCapabilities caps=cm.getNetworkCapabilities(network);
            if(caps==null)return MqttNetworkPolicy.Decision.UNKNOWN;
            boolean vpn=caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),wifi=caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            boolean permission=false;String name=null;
            if(!vpn&&wifi&&MqttNetworkPolicy.validName(home)){
                permission=manual?foregroundPermission(c):backgroundPermission(c);
                if(permission)name=manual?currentWifi(c):access.observed(network);
            }
            // A route change during the read fails closed, never reuses the
            // previous Network's approval. Callbacks wake the next observation.
            if(!network.equals(cm.getActiveNetwork()))return MqttNetworkPolicy.Decision.UNKNOWN;
            return MqttNetworkPolicy.decide(true,allowVpn,home,true,true,vpn,wifi,permission,name);
        }catch(RuntimeException unavailable){return MqttNetworkPolicy.Decision.UNKNOWN;}
    }
}
