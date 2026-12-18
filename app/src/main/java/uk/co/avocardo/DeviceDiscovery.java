package uk.co.avocardo;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.json.*;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

/** Explicit, read-only import of AvoCARDo's existing HA MQTT discovery records. */
final class DeviceDiscovery {
    private static final String FILTER="homeassistant/sensor/+/state/config";
    private static final int MAX_PAYLOAD=16384;
    private DeviceDiscovery(){}
    static DeviceDirectory.Entry parse(String topic,byte[] payload)throws Exception{
        if(topic==null||payload==null||payload.length==0||payload.length>MAX_PAYLOAD)return null;
        String[] parts=topic.split("/",-1);
        if(parts.length!=5||!"homeassistant".equals(parts[0])||!"sensor".equals(parts[1])||
            !"state".equals(parts[3])||!"config".equals(parts[4])||!MqttBridge.validDeviceId(parts[2]))return null;
        String id=parts[2];
        JSONObject data=new JSONObject(new String(payload,StandardCharsets.UTF_8));
        if(!(id+"_state").equals(data.optString("unique_id")))return null;
        JSONObject device=data.optJSONObject("device");if(device==null)return null;
        JSONArray ids=device.optJSONArray("identifiers");
        if(ids==null||ids.length()!=1||!id.equals(ids.optString(0)))return null;
        String state=data.optString("state_topic"),availability=data.optString("availability_topic");
        String suffix="/"+id+"/state";
        if(!state.endsWith(suffix)||state.indexOf('+')>=0||state.indexOf('#')>=0||
            !availability.equals(state.substring(0,state.length()-6)+"/availability"))return null;
        String name=device.optString("name","").trim();
        // Current and legacy discovery names contain a product suffix.
        name=name.replaceFirst("(?i)\\s+(?:AvoCARDo(?:\\s+Bridge)?|Media\\s*Bridge|Viewmetry)$","").trim();
        return new DeviceDirectory.Entry(id,name);
    }
    static List<DeviceDirectory.Entry> find(android.content.Context context,String uri,String user,String pass)throws Exception{
        if(!MqttNetworkAccess.manual(context,SecureSettings.open(context)).allowed)throw new java.io.IOException("MQTT network restriction");
        if(!ConnectionChecks.validBroker(uri))throw new IllegalArgumentException("Broker not configured");
        MqttClient client=null;
        Map<String,DeviceDirectory.Entry> found=new LinkedHashMap<>();
        try{
            String id="acfind_"+UUID.randomUUID().toString().replace("-","").substring(0,15);
            client=new MqttClient(uri,id,new MemoryPersistence());client.setTimeToWait(7000);
            MqttConnectOptions opts=new MqttConnectOptions();opts.setCleanSession(true);
            opts.setConnectionTimeout(5);opts.setKeepAliveInterval(10);opts.setAutomaticReconnect(false);
            if(!user.isEmpty()){opts.setUserName(user);opts.setPassword(pass.toCharArray());}
            if(uri.startsWith("ssl://"))opts.setHttpsHostnameVerificationEnabled(true);
            if(!MqttNetworkAccess.manual(context,SecureSettings.open(context)).allowed)throw new java.io.IOException("MQTT network restriction");
            client.connect(opts);
            client.subscribe(FILTER,1,(topic,message)->{
                // Only retained configuration, never media or other MQTT topics.
                if(!message.isRetained())return;
                try{
                    DeviceDirectory.Entry entry=parse(topic,message.getPayload());
                    if(entry!=null)synchronized(found){if(found.size()<DeviceDirectory.LIMIT||found.containsKey(entry.id))found.put(entry.id,entry);}
                }catch(Exception ignored){}
            });
            long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
            while(System.nanoTime()<end){
                if(!client.isConnected())throw new java.io.IOException("Connection lost");
                Thread.sleep(100);
            }
            synchronized(found){
                List<DeviceDirectory.Entry> result=new ArrayList<>(found.values());
                result.sort(Comparator.comparing((DeviceDirectory.Entry e)->e.name.toLowerCase(Locale.ROOT)).thenComparing(e->e.id));
                return result;
            }
        }finally{
            if(client!=null){
                try{if(client.isConnected())client.disconnect(1000);}catch(Exception ignored){}
                try{client.close();}catch(Exception ignored){}
            }
        }
    }
}
