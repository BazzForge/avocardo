package uk.co.avocardo;

import org.json.JSONObject;

/** Fixed-schema support report. Never copy free text, media data or settings. */
final class SafeDiagnostics {
    private SafeDiagnostics(){}
    static String connection(boolean enabled,String status){
        if(!enabled)return "off";
        if(FriendlyStatus.connected(true,status))return "connected";
        if(status==null)return "waiting";
        if(status.startsWith("Retrying"))return "reconnecting";
        if(status.startsWith("Offline"))return "offline";
        if(status.startsWith("Set broker")||status.startsWith("Use a valid"))return "configuration_required";
        if(status.startsWith("Secure credential"))return "secure_settings_unavailable";
        if(status.startsWith("Waiting for fresh"))return "waiting_for_media";
        return "waiting";
    }
    private static long bounded(JSONObject source,String key,long max){
        Object value=source==null?null:source.opt(key);
        if(!(value instanceof Number))return 0;
        double number=((Number)value).doubleValue();
        return Double.isFinite(number)&&number>=0&&number<=max&&number==Math.floor(number)?(long)number:0;
    }
    static String report(String version,int sdk,boolean tv,boolean permission,boolean listener,
            boolean monitoring,boolean running,boolean authorized,boolean exempt,boolean restricted,
            boolean mqtt,String mqttStatus,boolean localHistory,boolean alerts,boolean canPost,
            JSONObject mqttDiagnostics,JSONObject mediaState)throws Exception{
        JSONObject result=new JSONObject();
        result.put("report_type","avocardo_safe_diagnostics_v1");
        result.put("app_version",version!=null&&version.matches("[0-9]{1,4}\\.[0-9]{1,4}\\.[0-9]{1,4}")?version:"unknown");
        result.put("android_api",Math.max(0,Math.min(sdk,1000)));
        result.put("device_type",tv?"Android TV":"Android");
        result.put("media_access_allowed",permission);
        result.put("media_listener_ready",listener);
        result.put("monitoring_enabled",monitoring);
        result.put("background_service_running",running);
        result.put("background_service_authorized",authorized);
        result.put("battery_optimization_exempt",exempt);
        result.put("background_restricted",restricted);
        result.put("mqtt_enabled",mqtt);
        result.put("mqtt_connection",connection(mqtt,mqttStatus));
        result.put("mqtt_connections_this_process",bounded(mqttDiagnostics,"connections_this_process",1000000));
        result.put("has_published_this_process",bounded(mqttDiagnostics,"last_successful_state_publish_ms",Long.MAX_VALUE)>0);
        result.put("media_session_count",bounded(mediaState,"session_count",1000));
        result.put("local_history_enabled",localHistory);
        result.put("update_alerts_enabled",alerts);
        result.put("notifications_allowed",canPost);
        return result.toString(2);
    }
}
