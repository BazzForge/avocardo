package uk.co.avocardo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Logical settings facade. All credential reads/writes use one serialized store.
 * Existing plaintext is retained until encrypted copies are committed and verified.
 * Never fall back to plaintext or generate a replacement key for existing ciphertext. */
final class SecureSettings implements SharedPreferences {
    private static final String PREFIX="secure_v1_";
    private static final String ALIAS="avocardo_settings_v1";
    private static final Set<String> PROTECTED=Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList("broker","username","password","tmdb_token","plex_url","plex_token","youtube_api_key","history_read_token",DeviceDirectory.KEY,GitHubUpdates.TOKEN)));
    private static final Set<String> NETWORK=Collections.unmodifiableSet(new HashSet<>(Arrays.asList("mqtt_enabled","metadata_enabled","plex_enabled","youtube_lookup_enabled","youtube_thumbnail_enabled","tvmaze_enabled","tivimate_public_catalogue_enabled")));
    private static SecureSettings instance;
    private final SharedPreferences raw;
    interface Keys { SecretKey existing() throws Exception; SecretKey create() throws Exception; void delete() throws Exception; }
    private final Keys keys;
    private boolean initialized,failed;
    private SecretKey key;
    private final MqttCredentialCache mqttCredentials=new MqttCredentialCache();
    private long decryptAttempts;
    static synchronized SecureSettings open(Context c){
        if(instance==null)instance=new SecureSettings(c.getApplicationContext().getSharedPreferences("settings",Context.MODE_PRIVATE),new AndroidKeys());
        return instance;
    }
    SecureSettings(SharedPreferences raw,Keys keys){this.raw=raw;this.keys=keys;}
    static final class Unavailable extends IllegalStateException { Unavailable(){super("Secure credential storage unavailable");} }
    private static final class AndroidKeys implements Keys {
        private KeyStore store()throws Exception{KeyStore k=KeyStore.getInstance("AndroidKeyStore");k.load(null);return k;}
        public SecretKey existing()throws Exception{KeyStore k=store();return k.containsAlias(ALIAS)?(SecretKey)k.getKey(ALIAS,null):null;}
        public SecretKey create()throws Exception{
            KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
            return g.generateKey();
        }
        public void delete()throws Exception{store().deleteEntry(ALIAS);}
    }
    private static byte[] aad(String name){return ("AvoCARDo/settings/v1/"+name).getBytes(StandardCharsets.UTF_8);}
    private String encrypt(String name,String value)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key);c.updateAAD(aad(name));
        byte[] plain=value.getBytes(StandardCharsets.UTF_8);
        try{return Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(c.doFinal(plain),Base64.NO_WRAP);}
        finally{Arrays.fill(plain,(byte)0);}
    }
    private String decrypt(String name,String encoded)throws Exception{
        decryptAttempts++;
        String[] parts=encoded.split(":",-1);if(parts.length!=2)throw new Unavailable();
        byte[] iv=Base64.decode(parts[0],Base64.NO_WRAP),body=Base64.decode(parts[1],Base64.NO_WRAP);
        if(iv.length!=12||body.length<16)throw new Unavailable();
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,iv));c.updateAAD(aad(name));
        byte[] plain=c.doFinal(body);try{return new String(plain,StandardCharsets.UTF_8);}finally{Arrays.fill(plain,(byte)0);}
    }
    private boolean hasEncrypted(){for(String n:PROTECTED)if(raw.contains(PREFIX+n))return true;return false;}
    private void fail(){mqttCredentials.clear();failed=true;initialized=false;key=null;}
    synchronized void clearMqttCredentials(){mqttCredentials.clear();}
    synchronized long decryptAttempts(){return decryptAttempts;}
    synchronized long mqttCredentialCacheHits(){return mqttCredentials.hits();}
    synchronized long mqttCredentialCacheMisses(){return mqttCredentials.misses();}
    synchronized boolean ready(){
        if(failed)return false;
        if(initialized)return true;
        try{
            key=keys.existing();
            if(key==null){if(hasEncrypted())throw new Unavailable();key=keys.create();}
            Map<String,String> expected=new LinkedHashMap<>();
            SharedPreferences.Editor stage=raw.edit();boolean staged=false;
            for(String n:PROTECTED){
                if(raw.contains(PREFIX+n)){
                    String existing=decrypt(n,raw.getString(PREFIX+n,""));
                    if(raw.contains(n)&&!existing.equals(raw.getString(n,"")))throw new Unavailable();
                }else if(raw.contains(n)){
                    String value=raw.getString(n,"");
                    String encrypted=encrypt(n,value);
                    if(!value.equals(decrypt(n,encrypted)))throw new Unavailable();
                    stage.putString(PREFIX+n,encrypted);staged=true;
                }
                if(raw.contains(n))expected.put(n,raw.getString(n,""));
            }
            if(staged&&!stage.commit())throw new Unavailable();
            for(Map.Entry<String,String> e:expected.entrySet())if(!e.getValue().equals(decrypt(e.getKey(),raw.getString(PREFIX+e.getKey(),""))))throw new Unavailable();
            if(!expected.isEmpty()){
                SharedPreferences.Editor cleanup=raw.edit();
                for(String n:expected.keySet())cleanup.remove(n);
                if(!cleanup.commit())throw new Unavailable();
            }
            initialized=true;return true;
        }catch(Exception e){fail();return false;}
    }
    private void requireReady(){if(!ready())throw new Unavailable();}
    synchronized boolean resetCredentials(){
        // Explicit recovery only. Never delete identity or unrelated preferences.
        mqttCredentials.clear();
        try{
            SharedPreferences.Editor e=raw.edit();
            for(String n:PROTECTED)e.remove(n).remove(PREFIX+n);
            for(String n:NETWORK)e.putBoolean(n,false);
            if(!e.commit())throw new Unavailable();
            keys.delete();initialized=false;failed=false;key=null;
            return ready();
        }catch(Exception ex){fail();return false;}
    }
    void showRecovery(Activity a){
        MonitoringService.stop(a);
        new AlertDialog.Builder(a).setTitle("Secure settings unavailable")
            .setMessage("Saved credentials could not be opened safely. MQTT and credential-dependent lookups are blocked. Close and restart the app first. If the device key is permanently unavailable, you can reset connection credentials, then enter them again or restore a portable encrypted backup. Device identity and other preferences are kept.")
            .setNegativeButton("Close",(d,w)->a.finish())
            .setNeutralButton("Reset credentials…",(d,w)->new AlertDialog.Builder(a).setTitle("Reset saved connection credentials?")
                .setMessage("This deletes saved MQTT and provider connection values on this device and turns their network features off. It cannot recover a lost encryption key. Existing device identity, other preferences and encrypted backup files are kept.")
                .setNegativeButton("Cancel",(x,y)->a.finish())
                .setPositiveButton("Reset",(x,y)->{if(resetCredentials())a.recreate();else new AlertDialog.Builder(a).setTitle("Reset failed").setMessage("Secure storage is still unavailable. No successful reset was recorded. Close the app and retry.").setPositiveButton("Close",(q,z)->a.finish()).show();}).setCancelable(false).show())
            .setCancelable(false).show();
    }
    @Override public synchronized String getString(String name,String fallback){
        if(!PROTECTED.contains(name))return raw.getString(name,fallback);
        requireReady();
        try{return raw.contains(PREFIX+name)?decrypt(name,raw.getString(PREFIX+name,"")):fallback;}
        catch(Exception e){fail();throw new Unavailable();}
    }
    // Only the background MQTT/journal paths use the bounded cache. Explicit UI,
    // export, backup and other protected reads keep their normal decrypt path.
    static String readMqttString(SharedPreferences prefs,String name,String fallback){
        return prefs instanceof SecureSettings
            ?((SecureSettings)prefs).mqttString(name,fallback):prefs.getString(name,fallback);
    }
    private synchronized String mqttString(String name,String fallback){
        if(!MqttCredentialCache.supports(name))throw new IllegalArgumentException("Not an MQTT credential");
        requireReady();
        // Offline journal observation must still work with publication disabled.
        // Do not retain cached values when MQTT or monitoring is turned off.
        if(!getBoolean("mqtt_enabled",false)||!getBoolean("monitor",true)){
            mqttCredentials.clear();return getString(name,fallback);
        }
        try{
            String ciphertext=raw.contains(PREFIX+name)?raw.getString(PREFIX+name,""):null;
            return mqttCredentials.read(name,ciphertext,fallback,android.os.SystemClock.elapsedRealtime(),this::decrypt);
        }catch(Exception e){fail();throw new Unavailable();}
    }
    @Override public synchronized boolean contains(String n){return PROTECTED.contains(n)?ready()&&raw.contains(PREFIX+n):raw.contains(n);}
    @Override public synchronized boolean getBoolean(String n,boolean d){if(NETWORK.contains(n)&&!ready())return false;
        if(!ProviderConsent.legacyProfile()&&ProviderConsent.managed(n))return raw.getInt(ProviderConsent.revisionKey(n),0)==ProviderConsent.revision()&&raw.getBoolean(n,false);
        return raw.getBoolean(n,d);}
    @Override public int getInt(String n,int d){return raw.getInt(n,d);}
    @Override public long getLong(String n,long d){return raw.getLong(n,d);}
    @Override public float getFloat(String n,float d){return raw.getFloat(n,d);}
    @Override public Set<String> getStringSet(String n,Set<String> d){return raw.getStringSet(n,d);}
    /** Enumerate only generic-media setting names, without decrypting credentials. */
    synchronized Set<String> genericMediaKeys(){
        Set<String> names=new HashSet<>();
        for(String n:raw.getAll().keySet())if(n.startsWith("generic_media_")&&n.endsWith("_monitor"))names.add(n);
        return Collections.unmodifiableSet(names);
    }
    @Override public synchronized Map<String,?> getAll(){
        Map<String,Object> values=new HashMap<>(raw.getAll());
        for(String n:PROTECTED){values.remove(PREFIX+n);values.remove(n);if(contains(n))values.put(n,getString(n,""));}
        return Collections.unmodifiableMap(values);
    }
    @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){raw.registerOnSharedPreferenceChangeListener(l);}
    @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){raw.unregisterOnSharedPreferenceChangeListener(l);}
    @Override public Editor edit(){return new SecureEditor();}
    private static final Object REMOVE=new Object();
    private final class SecureEditor implements Editor{
        final Map<String,Object> pending=new LinkedHashMap<>();
        boolean clear;
        private Editor set(String n,Object v){if(n.startsWith(PREFIX))throw new IllegalArgumentException("Reserved setting");pending.put(n,v==null?REMOVE:v);return this;}
        public Editor putString(String n,String v){return set(n,v);}
        public Editor putStringSet(String n,Set<String> v){return set(n,v==null?null:new HashSet<>(v));}
        public Editor putBoolean(String n,boolean v){return set(n,v);}
        public Editor putInt(String n,int v){return set(n,v);}
        public Editor putLong(String n,long v){return set(n,v);}
        public Editor putFloat(String n,float v){return set(n,v);}
        public Editor remove(String n){return set(n,REMOVE);}
        public Editor clear(){clear=true;return this;}
        public boolean commit(){synchronized(SecureSettings.this){
            boolean sensitive=clear;
            for(String n:pending.keySet())if(PROTECTED.contains(n))sensitive=true;
            boolean invalidate=sensitive||pending.containsKey("mqtt_enabled")||pending.containsKey("monitor");
            // Clear on both sides of commit: preference listeners may re-enter
            // reads during a synchronous write. Failed writes cannot retain a
            // cached credential from either side of the attempted change.
            if(invalidate)mqttCredentials.clear();
            if(sensitive&&!ready())return false;
            try{
                SharedPreferences.Editor out=raw.edit();
                if(clear)out.clear();
                Map<String,String> verify=new LinkedHashMap<>();
                for(Map.Entry<String,Object> entry:pending.entrySet()){
                    String n=entry.getKey();Object v=entry.getValue();
                    if(PROTECTED.contains(n)){
                        out.remove(n);
                        if(v==REMOVE)out.remove(PREFIX+n);
                        else{if(!(v instanceof String))throw new IllegalArgumentException("Invalid credential type");String encoded=encrypt(n,(String)v);if(!v.equals(decrypt(n,encoded)))throw new Unavailable();out.putString(PREFIX+n,encoded);verify.put(n,(String)v);}
                    }else if(v==REMOVE)out.remove(n);
                    else if(v instanceof String)out.putString(n,(String)v);
                    else if(v instanceof Boolean)out.putBoolean(n,(Boolean)v);
                    else if(v instanceof Integer)out.putInt(n,(Integer)v);
                    else if(v instanceof Long)out.putLong(n,(Long)v);
                    else if(v instanceof Float)out.putFloat(n,(Float)v);
                    else if(v instanceof Set)out.putStringSet(n,(Set<String>)v);
                    else throw new IllegalArgumentException("Invalid setting type");
                }
                if(!out.commit()){if(sensitive)fail();return false;}
                for(Map.Entry<String,String> e:verify.entrySet())if(!e.getValue().equals(decrypt(e.getKey(),raw.getString(PREFIX+e.getKey(),""))))throw new Unavailable();
                return true;
            }catch(Exception ex){if(sensitive)fail();return false;}
            finally{if(invalidate)mqttCredentials.clear();pending.clear();clear=false;}
        }}
        // Credential saves are synchronous, including callers using apply().
        public void apply(){commit();}
    }
}

