package uk.co.avocardo;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.*;

/** Local encrypted device address book. No network or Home Assistant dependency. */
final class DeviceDirectory {
    static final String KEY="device_directory";
    static final int LIMIT=64;
    private DeviceDirectory(){}
    static final class Entry {
        final String id,name;
        Entry(String id,String name){
            if(!MqttBridge.validDeviceId(id)||name==null||name.trim().isEmpty()||name.length()>160)
                throw new IllegalArgumentException("Invalid device");
            for(int i=0;i<name.length();i++)if(Character.isISOControl(name.charAt(i)))throw new IllegalArgumentException("Invalid name");
            this.id=id;this.name=name.trim();
        }
        @Override public String toString(){return name+" ("+id+")";}
    }
    static LinkedHashMap<String,Entry> decode(String raw)throws Exception{
        if(raw==null||raw.length()>65536)throw new IllegalArgumentException("Invalid device list");
        JSONObject object=new JSONObject(raw);
        if(object.length()>LIMIT)throw new IllegalArgumentException("Too many devices");
        LinkedHashMap<String,Entry> result=new LinkedHashMap<>();
        Iterator<String> keys=object.keys();
        while(keys.hasNext()){
            String id=keys.next();Object name=object.get(id);
            if(!(name instanceof String))throw new IllegalArgumentException("Invalid device name");
            result.put(id,new Entry(id,(String)name));
        }
        return result;
    }
    static String encode(Map<String,Entry> entries)throws Exception{
        if(entries.size()>LIMIT)throw new IllegalArgumentException("Too many devices");
        JSONObject result=new JSONObject();
        for(Entry e:entries.values())result.put(e.id,e.name);
        return result.toString();
    }
    static Entry own(SharedPreferences prefs){
        String name=prefs.getString("device_name",android.os.Build.MODEL);
        if(name==null)name="";
        name=name.replaceAll("[\\p{Cntrl}]"," ").trim();
        if(name.isEmpty())name="This device";
        if(name.length()>160)name=name.substring(0,160);
        return new Entry(MqttBridge.deviceId(prefs),name);
    }
    static String snapshot(SharedPreferences prefs)throws Exception{
        synchronized(prefs){
            LinkedHashMap<String,Entry> entries=decode(prefs.getString(KEY,"{}"));
            Entry me=own(prefs);entries.put(me.id,me);
            return encode(entries);
        }
    }
    static List<Entry> recipients(SharedPreferences prefs)throws Exception{
        Entry me=own(prefs);List<Entry> result=new ArrayList<>(decode(snapshot(prefs)).values());
        result.removeIf(e->e.id.equals(me.id));
        result.sort(Comparator.comparing((Entry e)->e.name.toLowerCase(Locale.ROOT)).thenComparing(e->e.id));
        return result;
    }
    static String merge(SharedPreferences prefs,String incoming)throws Exception{
        LinkedHashMap<String,Entry> result=decode(prefs.getString(KEY,"{}"));
        // Local names take precedence; imports cannot silently relabel known IDs.
        for(Entry e:decode(incoming).values())result.putIfAbsent(e.id,e);
        return encode(result);
    }
    static boolean remember(SharedPreferences prefs,Entry entry){
        synchronized(prefs){
            try{
                if(entry.id.equals(own(prefs).id))return true;
                LinkedHashMap<String,Entry> list=decode(prefs.getString(KEY,"{}"));
                list.put(entry.id,entry);
                return prefs.edit().putString(KEY,encode(list)).commit();
            }catch(Exception e){return false;}
        }
    }
    static boolean forget(SharedPreferences prefs,String id){
        synchronized(prefs){
            try{
                LinkedHashMap<String,Entry> list=decode(prefs.getString(KEY,"{}"));
                list.remove(id);return prefs.edit().putString(KEY,encode(list)).commit();
            }catch(Exception e){return false;}
        }
    }
    static JSONObject target(JSONObject settings,Entry recipient,SharedPreferences prefs)throws Exception{
        // Never send the sender's identity. Identity is an explicit destination choice.
        settings.remove("device_id");settings.remove("device_name");
        if(recipient!=null){
            if(recipient.id.equals(own(prefs).id))throw new IllegalArgumentException("Cannot transfer own identity");
            settings.put("device_id",recipient.id).put("device_name",recipient.name);
            LinkedHashMap<String,Entry> entries=decode(settings.getString(KEY));entries.put(recipient.id,recipient);
            settings.put(KEY,encode(entries));
        }
        SettingsBackup.validate(settings);return settings;
    }
    static boolean canChangeIdentity(Context context,SharedPreferences prefs){
        synchronized(prefs){
            if(prefs.getBoolean("mqtt_enabled",false)||prefs.getBoolean("offline_journal_enabled",false))return false;
            try(OfflineJournal journal=new OfflineJournal(context)){return journal.canChangeIdentity();}
            catch(Exception unavailable){return false;}
        }
    }
}
