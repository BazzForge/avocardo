package uk.co.avocardo;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.net.URI;
import java.net.URL;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** One opt-in remote guide source. URL encrypted at rest; never included in diagnostics. */
final class TivimateRefresh {
    private static final String KEY="AvoCARDoXmltvSourceV1";
    private static final String LEGACY_KEY="MediaBridgeXmltvSourceV1";
    private static final long HOUR=3600000L, RETRY=15*60000L, MANUAL_GAP=60000L;
    private static volatile boolean busy=false;
    private static volatile org.json.JSONObject live=new org.json.JSONObject();
    private static long lastAttemptElapsed=-1;
    private static SharedPreferences config(Context c){return c.getSharedPreferences("xmltv_remote_private",Context.MODE_PRIVATE);}
    private static SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(KEY))return (SecretKey)ks.getKey(KEY,null);
        KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return kg.generateKey();
    }
    private static final class SourceError extends Exception {
        final String code;
        SourceError(String code){super(code);this.code=code;}
    }
    static URL validatePortable(String raw)throws Exception{
        if(raw==null||raw.isEmpty())throw new SourceError("Enter an EPG URL.");
        if(raw.length()>4096)throw new SourceError("EPG URL is too long.");
        if(raw.matches("(?s).*[\\s\\p{Cntrl}].*"))throw new SourceError("URL contains whitespace. Remove accidental spaces or line breaks; do not alter credentials.");
        URI u;
        try{u=new URI(raw);}catch(java.net.URISyntaxException e){throw new SourceError("URL syntax is invalid. Copy the complete URL from the provider.");}
        String host=u.getHost(),scheme=u.getScheme();
        boolean https="https".equalsIgnoreCase(scheme),http="http".equalsIgnoreCase(scheme);
        if(!https&&!http)throw new SourceError("URL must begin with https:// or http://.");
        if(!TivimateGuide.validHost(host))throw new SourceError("URL hostname is invalid.");
        if(u.getUserInfo()!=null||u.getRawFragment()!=null)throw new SourceError("URL contains unsupported user information or a fragment.");
        int port=u.getPort();
        if(port!=-1&&port!=(https?443:80))throw new SourceError("Only the default HTTPS or HTTP port is supported.");
        if(u.getRawPath()==null||u.getRawPath().length()<2)throw new SourceError("URL is missing the XMLTV path.");
        return u.toURL();
    }
    static URL validate(String raw,boolean allowHttp)throws Exception{
        URL url=validatePortable(raw);
        if("http".equalsIgnoreCase(url.getProtocol())&&!EpgPolicy.permitsHttp(url.getHost(),allowHttp))throw new SourceError(EpgPolicy.privateHttpAvailable()?"HTTP requires explicit consent and the approved private provider hostname.":"This build requires HTTPS for EPG downloads.");
        return url;
    }
    // Returns an empty string on success, a fixed safe error message on failure.
    static synchronized String save(Context c,String url,int hours,int slot,String region,boolean auto,boolean allowHttp){
        if(allowHttp&&!EpgPolicy.privateHttpAvailable())return "This build requires HTTPS for EPG downloads.";
        if(hours<1||hours>24||slot<1||slot>4)return "Invalid refresh interval or guide slot.";
        SharedPreferences p=config(c);
        String oldUrl=null;
        try{oldUrl=read(p);}catch(Exception e){if(url.isEmpty())return "Saved URL cannot be decrypted. Enter the full URL again to replace it.";}
        String actual=url.isEmpty()?oldUrl:url;
        try{validate(actual,allowHttp);}
        catch(SourceError e){return e.code;}
        catch(Exception e){return "URL validation failed.";}
        try{
            SharedPreferences.Editor e=p.edit();
            boolean changed=!actual.equals(oldUrl)||slot!=p.getInt("slot",1)||!region.equals(p.getString("region",""))||allowHttp!=p.getBoolean("allow_http",false);
            if(!url.isEmpty()){
                Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
                byte[] ciphertext=cipher.doFinal(actual.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                e.putString("encrypted_url",Base64.encodeToString(ciphertext,Base64.NO_WRAP)).putString("iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP));
            }
            e.remove("restore_pending").remove("restored_auto_requested");
            e.putInt("hours",hours).putInt("slot",slot).putString("region",region).putBoolean("auto",auto).putBoolean("allow_http",allowHttp).putLong("revision",p.getLong("revision",0)+1);
            if(changed)e.remove("success_at").remove("attempt_at").remove("attempt_stats").remove("success_stats").putString("result","configured");
            return e.commit()?"":"Unable to save settings.";
        }catch(Exception e){return "Unable to encrypt or save the URL using Android secure storage.";}
    }
    // Change only the protocol of the already encrypted source; no URL is shown to the UI.
    static synchronized String changeProtocol(Context c,boolean useHttp){
        try{
            SharedPreferences p=config(c);
            String old=read(p);
            if(old.isEmpty())return "No saved EPG URL. Enter and save the complete URL first.";
            URL previous=new URI(old).toURL();
            // Permit converting a saved private HTTP URL to HTTPS in a public upgrade, without requesting it.
            if(!"http".equalsIgnoreCase(previous.getProtocol())&&!"https".equalsIgnoreCase(previous.getProtocol()))return "Invalid saved source.";
            if(useHttp&&!EpgPolicy.permitsHttp(previous.getHost(),true))return "HTTP is unavailable for this source or build.";
            URI uri=new URI(old);
            String raw=old.substring(old.indexOf("://")+3);
            // Remove only an explicitly specified default port when switching protocol.
            if(uri.getPort()!=-1){
                String authority=uri.getRawAuthority();
                raw=uri.getHost()+raw.substring(authority.length());
            }
            String replacement=(useHttp?"http://":"https://")+raw;
            // Disable automatic requests until the user has manually tested the changed source.
            return save(c,replacement,hours(c),slot(c),region(c),false,useHttp);
        }catch(Exception e){return "Unable to change the saved URL protocol. Enter a complete valid URL if necessary.";}
    }
    private static String read(SharedPreferences p)throws Exception{
        String encoded=p.getString("encrypted_url","");
        if(encoded.isEmpty())return "";
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        byte[] iv=Base64.decode(p.getString("iv",""),Base64.NO_WRAP);
        byte[] ciphertext=Base64.decode(encoded,Base64.NO_WRAP);
        javax.crypto.BadPaddingException authenticationFailure=null;
        for(String alias:new String[]{KEY,LEGACY_KEY}){
            SecretKey existing=(SecretKey)ks.getKey(alias,null);
            if(existing==null)continue;
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,existing,new GCMParameterSpec(128,iv));
            try{
                byte[] plaintext=cipher.doFinal(ciphertext);
                try{return new String(plaintext,java.nio.charset.StandardCharsets.UTF_8);}
                finally{java.util.Arrays.fill(plaintext,(byte)0);}
            }catch(javax.crypto.BadPaddingException failed){
                authenticationFailure=failed;
            }
        }
        if(authenticationFailure!=null)throw authenticationFailure;
        throw new java.io.IOException("Saved EPG key unavailable");
    }
    // Explicit export only; no URL in summary, MQTT, diagnostics or file name.
    static synchronized org.json.JSONObject backupSource(Context c)throws Exception{
        if(!configured(c))throw new java.io.IOException("No saved EPG source");
        SharedPreferences p=config(c);
        return TivimateBackup.epg(read(p),hours(c),slot(c),region(c),p.getBoolean("restore_pending",false)?p.getBoolean("restored_auto_requested",false):auto(c));
    }
    // The EPG category is restored independently of the ordinary settings store.
    static synchronized void restoreSource(Context c,org.json.JSONObject data)throws Exception{
        TivimateBackup.validateEpg(data);
        if(busy)throw new java.io.IOException("EPG refresh in progress");
        SharedPreferences p=config(c);
        String url=data.getString("epg_source_url");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        byte[] bytes=url.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] encrypted;
        try{encrypted=cipher.doFinal(bytes);}finally{java.util.Arrays.fill(bytes,(byte)0);}
        SharedPreferences.Editor e=p.edit();
        e.putString("encrypted_url",Base64.encodeToString(encrypted,Base64.NO_WRAP)).putString("iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP));
        e.putInt("hours",data.getInt("epg_refresh_hours")).putInt("slot",data.getInt("epg_guide_slot")).putString("region",data.getString("epg_guide_region"));
        // Transporting a saved URL is independent of the destination's request policy.
        // Approved HTTPS sources can resume normally; never import HTTP permission.
        boolean allowed=EpgPolicy.permits(validatePortable(url),false);
        e.putBoolean("auto",allowed&&data.getBoolean("epg_auto_requested")).putBoolean("allow_http",false)
            .putBoolean("restore_pending",!allowed).putBoolean("restored_auto_requested",data.getBoolean("epg_auto_requested"));
        e.putLong("revision",p.getLong("revision",0)+1).remove("success_at").remove("attempt_at").remove("attempt_stats").remove("success_stats").putString("result",allowed?"configured":"restored_review_required");
        if(!e.commit())throw new java.io.IOException("EPG restore not committed");
    }
    static int hours(Context c){return config(c).getInt("hours",12);}
    static int slot(Context c){return config(c).getInt("slot",1);}
    static String region(Context c){return config(c).getString("region","");}
    static boolean auto(Context c){return config(c).getBoolean("auto",false);}
    static boolean http(Context c){return EpgPolicy.privateHttpAvailable()&&config(c).getBoolean("allow_http",false);}
    static boolean configured(Context c){return config(c).contains("encrypted_url");}
    static synchronized boolean clear(Context c){
        SharedPreferences p=config(c);long revision=p.getLong("revision",0)+1;
        return p.edit().clear().putLong("revision",revision).commit();
    }
    private static String stamp(long t){return t>0?java.time.Instant.ofEpochMilli(t).toString():"Never";}
    private static org.json.JSONObject stats(SharedPreferences p,String key){try{return new org.json.JSONObject(p.getString(key,"{}"));}catch(Exception e){return new org.json.JSONObject();}}
    static synchronized String summary(Context c){
        SharedPreferences p=config(c);
        return "Source: "+(configured(c)?"Saved (hidden)":"Not configured")+"\nAutomatic: "+(auto(c)?"On":"Off")+"\nRefresh interval: "+hours(c)+" hours\nGuide slot: "+slot(c)+"\nLast attempt: "+stamp(p.getLong("attempt_at",0))+"\nLast successful refresh: "+stamp(p.getLong("success_at",0))+"\nResult: "+(busy?"refreshing":p.getString("result","not_configured"))+(busy?"\nDownload in progress.":TivimateGuide.statsText(stats(p,"attempt_stats"),"success".equals(p.getString("result",""))));
    }
    static boolean refreshing(){return busy;}
    static org.json.JSONObject progress(Context c){return busy?live:stats(config(c),"attempt_stats");}
    static String progressText(Context c){
        org.json.JSONObject j=progress(c);
        if(!busy)return "Result: "+config(c).getString("result","not_configured").replace('_',' ')+"\nLast successful refresh: "+stamp(config(c).getLong("success_at",0))+(j.length()>0?TivimateGuide.statsText(j,"success".equals(config(c).getString("result",""))):"");
        long received=j.optLong("received_bytes"),total=j.optLong("expected_bytes",-1);
        return j.optString("phase","Connecting")+"\nReceived: "+String.format(java.util.Locale.UK,"%.2f MiB",received/1048576.0)+(total>0?String.format(java.util.Locale.UK," / %.2f MiB",total/1048576.0):"")+"\nChannels read: "+String.format(java.util.Locale.UK,"%,d",j.optLong("channels_read"))+"\nProgrammes read: "+String.format(java.util.Locale.UK,"%,d",j.optLong("programmes_read"))+"\nElapsed: "+Math.max(0,(android.os.SystemClock.elapsedRealtime()-lastAttemptElapsed)/1000)+" s";
    }
    static void tick(Context c){
        if(SecureSettings.open(c).getBoolean("monitor_tivimate",true)&&auto(c)&&SecureSettings.open(c).getBoolean("tivimate_guide_enabled",false))request(c,false,null);
    }
    static synchronized void request(Context c,boolean manual,java.util.function.Consumer<String> callback){
        Context app=c.getApplicationContext();SharedPreferences p=config(app);
        if(p.getBoolean("restore_pending",false)){if(callback!=null)callback.accept("The saved EPG source needs a supported HTTPS URL or locally approved HTTP permission before downloading.");return;}
        if(!configured(app)){if(callback!=null)callback.accept("Save an EPG source first.");return;}
        if(busy){if(callback!=null)callback.accept("A guide refresh is already in progress.");return;}
        long now=System.currentTimeMillis(),elapsed=android.os.SystemClock.elapsedRealtime();
        long last=p.getLong("attempt_at",0),success=p.getLong("success_at",0);
        if(lastAttemptElapsed>=0&&elapsed-lastAttemptElapsed<MANUAL_GAP||last>0&&now>=last&&now-last<MANUAL_GAP){if(callback!=null)callback.accept("Please allow one minute between refresh attempts.");return;}
        if(!manual&&((success>0&&now>=success&&now-success<hours(app)*HOUR)||(last>0&&now>=last&&now-last<RETRY)))return;
        final URL url;
        try{url=validate(read(p),http(app));}
        catch(Exception e){p.edit().putString("result","invalid_or_unavailable_source").putLong("attempt_at",now).apply();if(callback!=null)callback.accept("Saved source could not be opened. Re-enter it in settings.");return;}
        long revision=p.getLong("revision",0);int target=slot(app);String tag=region(app);
        live=new org.json.JSONObject();busy=true;lastAttemptElapsed=elapsed;p.edit().putLong("attempt_at",now).putString("result","refreshing").remove("attempt_stats").apply();
        TivimateGuide.remote(app,url,http(app),target,tag,()->p.getLong("revision",0)==revision&&(manual||auto(app)&&SecureSettings.open(app).getBoolean("monitor_tivimate",true)&&SecureSettings.open(app).getBoolean("tivimate_guide_enabled",false)),report->{if(p.getLong("revision",0)==revision)live=report;},(result,report)->{
            synchronized(TivimateRefresh.class){
                if(p.getLong("revision",0)==revision){
                    SharedPreferences.Editor e=p.edit().putString("result",result).putString("attempt_stats",report.toString());
                    if("success".equals(result))e.putLong("success_at",System.currentTimeMillis()).putString("success_stats",report.toString());
                    e.apply();
                }
                busy=false;live=new org.json.JSONObject();
            }
            if(callback!=null)callback.accept("EPG refresh: "+result.replace('_',' ')+"."+TivimateGuide.statsText(report,"success".equals(result)));
        });
    }
    static void append(Context c,org.json.JSONObject state){
        try{
            SharedPreferences p=config(c);
            if(!configured(c))return;
            state.put("tivimate_epg_refresh_status",p.getString("result","configured"));
            state.put("tivimate_epg_refresh_hours",hours(c));
            long success=p.getLong("success_at",0);
            SharedPreferences monitor=SecureSettings.open(c);
            boolean guide=monitor.getBoolean("tivimate_guide_enabled",false);
            boolean automatic=auto(c),pending=p.getBoolean("restore_pending",false);
            state.put("tivimate_epg_auto_enabled",automatic).put("tivimate_epg_guide_enabled",guide)
                .put("tivimate_epg_restore_pending",pending)
                .put("tivimate_epg_schedule_status",TivimatePlaybackPolicy.epgSchedule(pending,
                    monitor.getBoolean("monitor",true)&&monitor.getBoolean("monitor_tivimate",true),
                    guide,automatic,busy,success,System.currentTimeMillis(),hours(c)));
            if(success>0)state.put("tivimate_epg_last_success",java.time.Instant.ofEpochMilli(success).toString());
            org.json.JSONObject attempt=stats(p,"attempt_stats"),saved=stats(p,"success_stats");
            if(attempt.length()>0)state.put("tivimate_epg_attempt_stats",attempt);
            if(saved.length()>0)state.put("tivimate_epg_success_stats",saved);
        }catch(Exception ignored){}
    }
}
