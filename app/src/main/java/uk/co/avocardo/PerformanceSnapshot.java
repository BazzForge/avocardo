package uk.co.avocardo;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.TrafficStats;
import android.os.Debug;
import android.os.PowerManager;
import android.os.SystemClock;
import org.json.JSONObject;

/** Explicit UI snapshot only. Never schedules, sends, records or requests playback. */
final class PerformanceSnapshot {
    private PerformanceSnapshot(){}
    static String kib(long value){return value<0?"Unavailable":value+" KiB";}
    static String bytes(long value){return value<0?"Unavailable":value+" bytes";}
    private static String flag(boolean value){return value?"Yes":"No";}
    private static void line(StringBuilder out,String label,Object value){out.append(label).append(": ").append(value).append('\n');}
    static String capture(Context context){
        StringBuilder out=new StringBuilder();
        line(out,"Snapshot (UTC epoch ms)",System.currentTimeMillis());
        line(out,"App version",BuildConfig.VERSION_NAME);
        line(out,"Installed release channel",BuildConfig.BETA_BUILD?"Beta":"Stable");
        line(out,"Process start elapsed (ms)",android.os.Process.getStartElapsedRealtime());
        line(out,"Snapshot elapsed since boot (ms)",SystemClock.elapsedRealtime());
        line(out,"Snapshot awake uptime since boot (ms)",SystemClock.uptimeMillis());
        line(out,"Process CPU time (ms, cumulative)",android.os.Process.getElapsedCpuTime());
        line(out,"Media capture attempts (process lifetime)",MediaListener.captureAttempts());
        line(out,"Media capture sample CPU (ms, cumulative)",MediaListener.captureCpuMs());
        line(out,"Media capture sample awake duration (ms, cumulative)",MediaListener.captureAwakeMs());
        line(out,"Media capture sample maximum CPU (ms)",MediaListener.captureMaxCpuMs());
        line(out,"Media session inventory scans (process lifetime)",MediaListener.inventoryScans());
        line(out,"Media session inventory reuses (process lifetime)",MediaListener.inventoryReuses());
        line(out,"Media controller callback events (process lifetime)",MediaListener.callbackEvents());
        line(out,"Media controller callback refresh requests (process lifetime)",MediaListener.callbackCaptures());
        line(out,"Adaptive idle captures (process lifetime)",MediaListener.adaptiveIdle());
        line(out,"Adaptive paused captures (process lifetime)",MediaListener.adaptivePaused());
        line(out,"Detailed diagnostic capture attempts (process lifetime)",MediaListener.technicalCaptureAttempts());
        line(out,"Plex reader scans (process lifetime)",PlexReader.scanAttempts());
        line(out,"TiviMate reader scans (process lifetime)",TivimateReader.scanAttempts());
        SecureSettings secure=SecureSettings.open(context);
        line(out,"Protected credential decrypt attempts (process lifetime)",secure.decryptAttempts());
        line(out,"MQTT credential cache hits (process lifetime)",secure.mqttCredentialCacheHits());
        line(out,"MQTT credential cache misses (process lifetime)",secure.mqttCredentialCacheMisses());
        line(out,"MQTT credential validation fast paths (process lifetime)",secure.mqttValidationFastPaths());
        line(out,"Secure credential storage",secure.secureStorageStatus());
        line(out,"Secure storage retry attempts (process lifetime)",secure.secureRetryAttempts());
        line(out,"Secure storage recoveries (process lifetime)",secure.secureRecoveries());
        out.append("\nMemory (current process)\n");
        try{
            Debug.MemoryInfo memory=new Debug.MemoryInfo();
            Debug.getMemoryInfo(memory);
            line(out,"OS-reported PSS",kib(memory.getTotalPss()>0?memory.getTotalPss():-1));
            line(out,"Private dirty",kib(memory.getTotalPrivateDirty()));
            String graphics=memory.getMemoryStat("summary.graphics");
            line(out,"Graphics (OS-reported KiB)",graphics==null?"Unavailable":graphics);
        }catch(RuntimeException unavailable){line(out,"OS memory snapshot","Unavailable");}
        Runtime runtime=Runtime.getRuntime();
        line(out,"Java heap used (runtime estimate)",bytes(runtime.totalMemory()-runtime.freeMemory()));
        line(out,"Native heap allocated",bytes(Debug.getNativeHeapAllocatedSize()));
        try{
            java.util.Set<Thread> threads=Thread.getAllStackTraces().keySet();
            line(out,"Live Java threads (not CPU activity)",threads.size());
            int namedWorkers=0;
            for(Thread thread:threads)if(thread.getName().startsWith("avocardo-"))namedWorkers++;
            line(out,"Live AvoCARDo-named Java workers",namedWorkers);
        }
        catch(RuntimeException unavailable){line(out,"Live Java threads","Unavailable");}
        out.append("\nOperating state\n");
        SharedPreferences prefs=secure;
        boolean monitor=prefs.getBoolean("monitor",true);
        MediaListener.Snapshot sample=MediaListener.latest;
        long age=sample==null?-1:SystemClock.elapsedRealtime()-sample.capturedElapsed;
        boolean fresh=sample!=null&&MonitoringPolicy.freshCapture(sample.state.has("captured_at_ms"),sample.capturedElapsed,SystemClock.elapsedRealtime());
        String playback=fresh?sample.state.optString("state","unknown"):"unknown";
        if(!java.util.Arrays.asList("playing","paused","idle","buffering","stopped","connecting","error","fast_forwarding","rewinding").contains(playback))playback="unknown";
        line(out,"Monitoring enabled",flag(monitor));
        line(out,"Last known playback",monitor?playback:"Monitoring disabled");
        line(out,"Capture age (ms)",fresh&&age>=0?Long.toString(age):"Unavailable or stale");
        PowerManager power=context.getSystemService(PowerManager.class);
        if(power!=null){
            line(out,"Screen interactive",flag(power.isInteractive()));
            line(out,"Device idle (Doze)",flag(power.isDeviceIdleMode()));
            line(out,"Power saver",flag(power.isPowerSaveMode()));
        }else line(out,"Device power state","Unavailable");
        out.append("\nApp-reported services and detection\n");
        line(out,"Persistent service active",flag(MonitoringService.running()));
        line(out,"Battery optimisation exempt",flag(MonitoringService.batteryExempt(context)));
        line(out,"Background restricted",flag(MonitoringService.backgroundRestricted(context)));
        line(out,"Watchdog checks (process lifetime)",MonitoringService.watchdogChecks());
        line(out,"Watchdog capture refreshes (process lifetime)",MonitoringService.watchdogRefreshes());
        line(out,"Watchdog listener rebinds (process lifetime)",MonitoringService.rebindRequests());
        line(out,"Media listener ready",flag(MediaListener.listenerReady));
        line(out,"TiviMate accessibility service bound",flag(TivimateReader.readerConnected()));
        line(out,"Plex accessibility service bound",flag(PlexReader.readerConnected()));
        line(out,"Plex reader opted in",flag(monitor&&prefs.getBoolean("monitor_plex",true)&&ProviderConsent.enabled(prefs,PlexReader.KEY,false)));
        line(out,"TiviMate reader opted in",flag(monitor&&prefs.getBoolean("monitor_tivimate",true)&&prefs.getBoolean("tivimate_reader_enabled",false)));
        line(out,"Matching media sessions",fresh?Integer.toString(sample.state.optInt("session_count",0)):"Unavailable");
        line(out,"Latest encoded artwork",fresh?bytes(sample.artwork==null?0:sample.artwork.length):"Unavailable");
        out.append("\nNetwork\n");
        line(out,"MQTT enabled",flag(prefs.getBoolean("mqtt_enabled",false)));
        line(out,"MQTT keepalive (seconds)",MonitoringPolicy.MQTT_KEEPALIVE_SECONDS);
        JSONObject counters=new JSONObject();
        MqttBridge.appendHealth(counters);
        line(out,"MQTT successful connections (process lifetime)",counters.has("monitoring_mqtt_connections")?counters.optInt("monitoring_mqtt_connections"):"Unavailable");
        line(out,"Network events (process lifetime)",counters.has("monitoring_mqtt_network_events")?counters.optInt("monitoring_mqtt_network_events"):"Unavailable");
        line(out,"Network callback registered",counters.has("monitoring_mqtt_network_callback")?flag(counters.optBoolean("monitoring_mqtt_network_callback")):"Unavailable");
        JSONObject mqtt=MqttBridge.performanceCounters();
        line(out,"MQTT network restriction enabled",flag(prefs.getBoolean(MqttNetworkPolicy.RESTRICT,false)));
        line(out,"MQTT network rule status",mqtt.optString("network_rule_status","Unavailable"));
        line(out,"MQTT network rule pauses (process lifetime)",mqtt.optLong("network_rule_pauses",-1));
        line(out,"MQTT network rule resumes (process lifetime)",mqtt.optLong("network_rule_resumes",-1));
        line(out,"MQTT transport connected",flag(mqtt.optBoolean("transport_connected")));
        line(out,"MQTT media availability online",flag(mqtt.optBoolean("availability_online")));
        line(out,"MQTT connection attempts (process lifetime)",mqtt.optLong("connect_attempts",-1));
        line(out,"MQTT transport-loss callbacks (process lifetime)",mqtt.optLong("transport_losses",-1));
        line(out,"MQTT cycle failures (process lifetime)",mqtt.optLong("cycle_failures",-1));
        line(out,"MQTT healthy route changes preserved (process lifetime)",mqtt.optLong("preserved_routes",-1));
        line(out,"MQTT stale capture episodes (process lifetime)",mqtt.optLong("stale_episodes",-1));
        line(out,"MQTT stale episodes with suspended time (process lifetime)",mqtt.optLong("suspend_stale_episodes",-1));
        line(out,"MQTT missing initial capture episodes (process lifetime)",mqtt.optLong("missing_capture_episodes",-1));
        line(out,"MQTT idle resume grace attempts (process lifetime)",mqtt.optLong("idle_resume_graces",-1));
        line(out,"MQTT idle resume recoveries without offline (process lifetime)",mqtt.optLong("idle_resume_recovered",-1));
        line(out,"MQTT redundant stale artwork clears skipped (process lifetime)",mqtt.optLong("artwork_clears_skipped",-1));
        line(out,"MQTT bridge successful publishes (process lifetime)",mqtt.optLong("bridge_publishes",-1));
        line(out,"MQTT bridge published payload bytes (excludes protocol and other clients)",mqtt.optLong("bridge_payload_bytes",-1));
        line(out,"MQTT bridge artwork publishes (process lifetime)",mqtt.optLong("bridge_artwork_publishes",-1));
        line(out,"MQTT bridge availability publishes (process lifetime)",mqtt.optLong("bridge_availability_publishes",-1));
        line(out,"MQTT bridge discovery publishes (process lifetime)",mqtt.optLong("bridge_discovery_publishes",-1));
        line(out,"MQTT no-network disconnects (process lifetime)",mqtt.optLong("no_network_disconnects",-1));
        line(out,"MQTT state publishes (process lifetime)",mqtt.optLong("state_publishes",-1));
        line(out,"MQTT discovery runs (process lifetime)",mqtt.optLong("discovery_runs",-1));
        line(out,"MQTT last error category",mqtt.optString("last_error","Unavailable"));
        line(out,"MQTT last transport loss (retained)",mqtt.optString("last_transport_loss","Unavailable"));
        line(out,"MQTT last transport loss UTC epoch ms",mqtt.optLong("last_transport_loss_utc_ms",0));
        line(out,"MQTT last cycle failure (retained)",mqtt.optString("last_cycle_failure","Unavailable"));
        line(out,"MQTT last cycle failure UTC epoch ms",mqtt.optLong("last_cycle_failure_utc_ms",0));
        line(out,"MQTT redundant discoveries skipped (process lifetime)",mqtt.optLong("discovery_skipped",-1));
        line(out,"MQTT worker cycles (process lifetime)",mqtt.optLong("worker_cycles",-1));
        line(out,"MQTT standby loss holds created (process lifetime)",mqtt.optLong("standby_loss_holds",-1));
        line(out,"MQTT standby delayed reconnects (process lifetime)",mqtt.optLong("standby_deferred_reconnects",-1));
        line(out,"MQTT standby history refreshes deferred (process lifetime)",mqtt.optLong("standby_history_deferrals",-1));
        line(out,"MQTT forced client closes (process lifetime)",mqtt.optLong("forced_client_closes",-1));
        line(out,"MQTT client cleanup failures (process lifetime)",mqtt.optLong("client_cleanup_failures",-1));
        line(out,"MQTT client cleanup retries (process lifetime)",mqtt.optLong("client_cleanup_retries",-1));
        line(out,"MQTT client cleanup recoveries (process lifetime)",mqtt.optLong("client_cleanup_recoveries",-1));
        line(out,"MQTT retirement pending",mqtt.optBoolean("client_retirement_pending")?"Yes":"No");
        line(out,"MQTT last client cleanup failure (retained)",mqtt.optString("last_client_cleanup_failure","Unavailable"));
        line(out,"MQTT last client cleanup failure UTC epoch ms",mqtt.optLong("last_client_cleanup_failure_utc_ms",0));
        try{
            ConnectivityManager network=context.getSystemService(ConnectivityManager.class);
            line(out,"Default network present",network==null?"Unavailable":flag(network.getActiveNetwork()!=null));
            int uid=android.os.Process.myUid();
            line(out,"UID RX since boot",bytes(TrafficStats.getUidRxBytes(uid)));
            line(out,"UID TX since boot",bytes(TrafficStats.getUidTxBytes(uid)));
        }catch(RuntimeException unavailable){line(out,"UID network counters","Unavailable");}
        out.append("\nNot measured by this snapshot: instantaneous CPU load, wakeups, battery drain, per-worker activity, aggregate cache sizes or recent HTTP requests. Compare cumulative counters only within the same process and boot. Use matched ADB/Perfetto trials. No background sampling or diagnostic upload is enabled.");
        return out.toString();
    }
}

