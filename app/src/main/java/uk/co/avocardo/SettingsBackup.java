package uk.co.avocardo;

import android.content.SharedPreferences;
import android.util.Base64;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Versioned portable settings; never stores the backup passphrase. */
final class SettingsBackup {
    static final class InvalidBackupException extends IOException { InvalidBackupException(String message){super(message);} }
    static final class EmptyBackupException extends IOException { EmptyBackupException(){super("Empty backup file");} }
    private static final String FORMAT="AvoCARDoSettings", LEGACY_FORMAT="MediaBridgeSettings";
    private static final int VERSION=5, ROUNDS=600000, MAX=131072;
    private static final String[] STR={"device_id","device_name","broker","username","password","tmdb_token","plex_url","plex_token"};
    private static final String[] BOOL={"monitor","youtube","metadata_enabled","tvmaze_enabled","plex_enabled","mqtt_enabled"};
    private static final boolean[] DEFAULT={true,false,false,true,false,false};
    static final String[] LABELS={"MQTT connection","Plex settings","TMDB and TVmaze","SmartTube and YouTube","App preferences","Device identity (same device only)","Spotify monitoring","TiviMate settings","TiviMate EPG connection","Grayjay monitoring","Saved devices"};
    static final int IDENTITY=1<<5, TIVIMATE=1<<7, EPG=1<<8, LEGACY=127, DIRECTORY=1<<10, ALL=(1<<LABELS.length)-1, TRANSFER=ALL&~IDENTITY, DEFAULT_SELECTION=TRANSFER;
    private static final String[][] GROUPS={
        {"broker","username","password","mqtt_enabled"},
        {"plex_url","plex_token","plex_enabled"},
        {"tmdb_token","metadata_enabled","tvmaze_enabled"},
        {"youtube","youtube_thumbnail_enabled","youtube_lookup_enabled","youtube_api_key"},
        {"monitor","monitor_plex","monitor_smarttube","monitor_tivimate"},
        {"device_id","device_name"},{"monitor_spotify"},TivimateBackup.keys(),TivimateBackup.EPG,{"monitor_grayjay"},{DeviceDirectory.KEY}
    };
    private static byte[] aad(String format,int version){return (format+":"+version+":PBKDF2-SHA256:600000:AES-256-GCM").getBytes(StandardCharsets.UTF_8);}
    static int available(JSONObject data){
        int mask=0;
        for(int i=0;i<GROUPS.length;i++){
            boolean all=true;
            for(String key:GROUPS[i])if(!data.has(key))all=false;
            if(all)mask|=1<<i;
        }
        return mask;
    }
    static JSONObject select(JSONObject data,int mask)throws Exception{
        JSONObject selected=new JSONObject();
        for(int i=0;i<GROUPS.length;i++)if((mask&(1<<i))!=0)
            for(String key:GROUPS[i])selected.put(key,data.get(key));
        return selected;
    }
    static JSONObject snapshot(SharedPreferences prefs,int mask)throws Exception{
        if((mask&EPG)!=0)throw new InvalidBackupException("EPG requires device context");
        JSONObject data=snapshot(prefs);
        if((mask&~available(data))!=0||mask==0)throw new InvalidBackupException("Unavailable category");
        return select(data,mask);
    }
    static JSONObject snapshot(android.content.Context context,SharedPreferences prefs,int mask)throws Exception{
        JSONObject data=snapshot(prefs);
        if((mask&EPG)!=0){
            JSONObject source=TivimateRefresh.backupSource(context);
            for(String k:TivimateBackup.EPG)data.put(k,source.get(k));
        }
        if((mask&~available(data))!=0||mask==0)throw new InvalidBackupException("Unavailable category");
        return select(data,mask);
    }
    static JSONObject snapshot(SharedPreferences prefs){
        JSONObject result=new JSONObject();
        try{
            result.put("device_id",MqttBridge.deviceId(prefs));
            for(String key:STR)if(!key.equals("device_id"))result.put(key,prefs.getString(key,key.equals("device_name")?android.os.Build.MODEL:""));
            for(int i=0;i<BOOL.length;i++)result.put(BOOL[i],prefs.getBoolean(BOOL[i],DEFAULT[i]));
            for(String key:new String[]{"monitor_plex","monitor_smarttube","monitor_tivimate"})result.put(key,prefs.getBoolean(key,true));
            result.put("youtube_thumbnail_enabled",prefs.getBoolean("youtube_thumbnail_enabled",false));
            result.put("youtube_lookup_enabled",prefs.getBoolean("youtube_lookup_enabled",false));
            result.put("youtube_api_key",prefs.getString("youtube_api_key",""));result.put("monitor_spotify",prefs.getBoolean("monitor_spotify",false));
            result.put("monitor_grayjay",prefs.getBoolean("monitor_grayjay",false));
            TivimateBackup.snapshot(prefs,result);
            result.put(DeviceDirectory.KEY,DeviceDirectory.snapshot(prefs));
        }catch(Exception e){throw new IllegalStateException("Settings snapshot failed");}
        return result;
    }
    private static byte[] random(int n){byte[] b=new byte[n];new SecureRandom().nextBytes(b);return b;}
    private static Cipher cipher(int mode,char[] password,byte[] salt,byte[] nonce,int version,String format)throws Exception{
        PBEKeySpec spec=new PBEKeySpec(password,salt,ROUNDS,256);
        byte[] key=null;
        try{key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));cipher.updateAAD(aad(format,version));return cipher;
        }finally{spec.clearPassword();if(key!=null)Arrays.fill(key,(byte)0);}
    }
    static byte[] encrypt(JSONObject settings,char[] password)throws Exception{
        int version=(available(settings)&DIRECTORY)!=0?VERSION:(available(settings)&~LEGACY)!=0?4:3;
        byte[] salt=random(16),nonce=random(12),plain=settings.toString().getBytes(StandardCharsets.UTF_8);
        try{byte[] encrypted=cipher(Cipher.ENCRYPT_MODE,password,salt,nonce,version,FORMAT).doFinal(plain);
            byte[] result=new JSONObject().put("format",FORMAT).put("version",version).put("rounds",ROUNDS).put("salt",Base64.encodeToString(salt,Base64.NO_WRAP)).put("nonce",Base64.encodeToString(nonce,Base64.NO_WRAP)).put("ciphertext",Base64.encodeToString(encrypted,Base64.NO_WRAP)).toString().getBytes(StandardCharsets.UTF_8);
            if(result.length>MAX)throw new InvalidBackupException("Backup too large");return result;
        }finally{Arrays.fill(plain,(byte)0);}
    }
    static JSONObject decrypt(InputStream input,char[] password)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
        while((n=input.read(buffer))!=-1){if(out.size()+n>MAX)throw new InvalidBackupException("Backup too large");out.write(buffer,0,n);}
        if(out.size()==0)throw new EmptyBackupException();
        JSONObject envelope=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
        String format=envelope.getString("format");int version=envelope.getInt("version");if((!FORMAT.equals(format)&&!LEGACY_FORMAT.equals(format))||(version!=1&&version!=2&&version!=3&&version!=4&&version!=VERSION)||envelope.getInt("rounds")!=ROUNDS)throw new InvalidBackupException("Unsupported backup");
        byte[] salt=Base64.decode(envelope.getString("salt"),Base64.NO_WRAP),nonce=Base64.decode(envelope.getString("nonce"),Base64.NO_WRAP),data=Base64.decode(envelope.getString("ciphertext"),Base64.NO_WRAP);
        if(salt.length!=16||nonce.length!=12||data.length<16)throw new InvalidBackupException("Invalid backup");
        byte[] plain=cipher(Cipher.DECRYPT_MODE,password,salt,nonce,version,format).doFinal(data);
        try{
            JSONObject dataObject=new JSONObject(new String(plain,StandardCharsets.UTF_8));
            if(version==1){
                validateLegacy(dataObject);
                for(String key:new String[]{"monitor_plex","monitor_smarttube","monitor_tivimate"})if(!dataObject.has(key))dataObject.put(key,true);
                for(String key:new String[]{"youtube_thumbnail_enabled","youtube_lookup_enabled"})if(!dataObject.has(key))dataObject.put(key,false);
                if(!dataObject.has("youtube_api_key"))dataObject.put("youtube_api_key","");
                dataObject=select(dataObject,LEGACY&~(1<<6));
            }
            if(version<4&&(available(dataObject)&~LEGACY)!=0)throw new InvalidBackupException("Unsupported category for legacy version");
            if(version<5&&(available(dataObject)&DIRECTORY)!=0)throw new InvalidBackupException("Unsupported directory version");
            validate(dataObject);return dataObject;
        }finally{Arrays.fill(plain,(byte)0);}
    }
    private static void validateLegacy(JSONObject data)throws Exception{
        for(String key:STR){Object value=data.get(key);if(!(value instanceof String)||((String)value).length()>8192)throw new InvalidBackupException("Invalid setting");}
        for(String key:BOOL)if(!(data.get(key) instanceof Boolean))throw new InvalidBackupException("Invalid preference");
        for(String key:new String[]{"monitor_plex","monitor_smarttube","monitor_tivimate"})if(data.has(key)&&!(data.get(key) instanceof Boolean))throw new InvalidBackupException("Invalid app monitoring preference");
        if(data.has("youtube_thumbnail_enabled")&&!(data.get("youtube_thumbnail_enabled") instanceof Boolean))throw new InvalidBackupException("Invalid thumbnail preference");
        if(data.has("youtube_lookup_enabled")&&!(data.get("youtube_lookup_enabled") instanceof Boolean))throw new InvalidBackupException("Invalid lookup preference");
        if(data.has("youtube_api_key")&&(!(data.get("youtube_api_key") instanceof String)||(!data.getString("youtube_api_key").isEmpty()&&!data.getString("youtube_api_key").matches("[A-Za-z0-9_-]{20,200}"))))throw new InvalidBackupException("Invalid YouTube API key format");
        if(!MqttBridge.validDeviceId(data.getString("device_id")))throw new InvalidBackupException("Invalid device ID");
        String broker=data.getString("broker");if(!broker.isEmpty()){java.net.URI uri=new java.net.URI(broker);if(!("tcp".equals(uri.getScheme())||"ssl".equals(uri.getScheme()))||uri.getHost()==null||uri.getUserInfo()!=null||uri.getPort()<1||uri.getPort()>65535||uri.getQuery()!=null||uri.getFragment()!=null||!(uri.getPath()==null||uri.getPath().isEmpty()))throw new InvalidBackupException("Invalid broker");}
        String plex=data.getString("plex_url");if(!plex.isEmpty()&&!MetadataEnricher.validPlexUrl(plex))throw new InvalidBackupException("Invalid Plex origin");
    }
    static void validate(JSONObject data)throws Exception{
        int mask=available(data);
        if(mask==0)throw new InvalidBackupException("Empty backup");
        if(select(data,mask).length()!=data.length())throw new InvalidBackupException("Unknown or incomplete category");
        JSONObject complete=new JSONObject();
        for(String key:STR)complete.put(key,key.equals("device_id")?"ac_0000000000000000":"");
        for(int i=0;i<BOOL.length;i++)complete.put(BOOL[i],DEFAULT[i]);
        java.util.Iterator<String> keys=data.keys();
        while(keys.hasNext()){String key=keys.next();complete.put(key,data.get(key));}
        if(data.has("monitor_spotify")&&!(data.get("monitor_spotify") instanceof Boolean))throw new InvalidBackupException("Invalid Spotify preference");
        if(data.has("monitor_grayjay")&&!(data.get("monitor_grayjay") instanceof Boolean))throw new InvalidBackupException("Invalid Grayjay preference");
        validateLegacy(complete);
        if((mask&DIRECTORY)!=0){Object directory=data.get(DeviceDirectory.KEY);if(!(directory instanceof String))throw new InvalidBackupException("Invalid device directory");DeviceDirectory.decode((String)directory);}
        if((mask&TIVIMATE)!=0)TivimateBackup.validatePreferences(data);
        if((mask&EPG)!=0)TivimateBackup.validateEpg(data);
    }
    static boolean sameSettings(JSONObject a,JSONObject b)throws Exception{
        validate(a);validate(b);
        if(a.length()!=b.length())return false;
        java.util.Iterator<String> keys=a.keys();
        while(keys.hasNext()){String key=keys.next();if(!b.has(key)||!a.get(key).equals(b.get(key)))return false;}
        return true;
    }
    static void restore(SharedPreferences prefs,JSONObject data,int mask)throws Exception{
        validate(data);
        if((mask&EPG)!=0)throw new InvalidBackupException("Restore EPG separately");
        if(mask==0||(mask&~available(data))!=0)throw new InvalidBackupException("No valid categories selected");
        JSONObject selected=select(data,mask);
        SharedPreferences.Editor edit=prefs.edit();
        java.util.Iterator<String> keys=selected.keys();
        while(keys.hasNext()){
            String key=keys.next();Object value=selected.get(key);
            if(key.equals("mqtt_enabled"))continue;
            if(key.equals(DeviceDirectory.KEY)){edit.putString(key,DeviceDirectory.merge(prefs,(String)value));continue;}
            if(!ProviderConsent.legacyProfile()&&ProviderConsent.managed(key)){ProviderConsent.invalidateRestored(edit,key);continue;}
            if(value instanceof String)edit.putString(key,(String)value);
            else if(value instanceof Boolean)edit.putBoolean(key,(Boolean)value);
            else if(value instanceof Integer||value instanceof Long)edit.putInt(key,((Number)value).intValue());
            else throw new InvalidBackupException("Invalid setting");
        }
        if((mask&~DIRECTORY)!=0){
            edit.putBoolean("mqtt_enabled",false);
            edit.putBoolean("persistent_monitor_authorized",false); // Device-local consent is never restored.
        }
        if(!edit.commit())throw new IOException("Cannot save settings");
    }
}
