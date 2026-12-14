package uk.co.avocardo;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

/** Pure protocol helpers for the private offline journal candidate. */
final class JournalCodec {
    static final int MAX_BYTES=8192;
    static final long MAX_AGE_MS=30L*86400000,MAX_GAP_MS=35000;
    private static final Pattern PRIVATE_TEXT=Pattern.compile("https?://|content://|file://|rtsp://|bearer\\s|x-plex-token",Pattern.CASE_INSENSITIVE);
    private static final String[] TEXT={"app","title","artist","series_name","content_type","genre","state"};
    private static final String[] IDENTITY={"app","title","artist","series_name","season_number","episode_number","content_type","speed","history_video_id"};
    private static final char[] HEX="0123456789abcdef".toCharArray();
    static String hex(byte[] bytes){
        char[] out=new char[bytes.length*2];
        for(int i=0;i<bytes.length;i++){
            int value=bytes[i]&255;
            out[i*2]=HEX[value>>>4];out[i*2+1]=HEX[value&15];
        }
        return new String(out);
    }
    static String digest(byte[] bytes)throws Exception{return hex(MessageDigest.getInstance("SHA-256").digest(bytes));}
    private static boolean lowerHex(String value,int length){
        if(value==null||value.length()!=length)return false;
        for(int i=0;i<length;i++){
            char c=value.charAt(i);
            if(!(c>='0'&&c<='9'||c>='a'&&c<='f'))return false;
        }
        return true;
    }
    static boolean id(String x){return lowerHex(x,32);}
    static boolean binding(String x){return lowerHex(x,64);}
    private static final Pattern DEVICE=Pattern.compile("(?:ac|mb)_[0-9a-f]{16}");
    static boolean device(String x){return x!=null&&DEVICE.matcher(x).matches();}
    // Bind records to the specifically enrolled broker/account and server enrollment.
    static String destination(String device,String broker,String account,String enrollment)throws Exception{
        if(!device(device)||broker==null||broker.isEmpty()||account==null||!id(enrollment))throw new IllegalArgumentException("Invalid destination");
        return digest(new JSONObject().put("device",device).put("broker",broker).put("account",account).put("enrollment",enrollment).toString().getBytes(StandardCharsets.UTF_8));
    }
    static final class Receipt {
        final String id,digest;
        private Receipt(String id,String digest){this.id=id;this.digest=digest;}
    }
    static Receipt receipt(byte[] payload){
        if(payload==null||payload.length==0||payload.length>1024)return null;
        try{
            JSONObject o=new JSONObject(new String(payload,StandardCharsets.UTF_8));
            String id=o.optString("id"),digest=o.optString("sha256");
            if(o.length()==4&&o.optInt("v",-1)==1&&"committed".equals(o.optString("status"))&&id(id)&&binding(digest))
                return new Receipt(id,digest);
        }catch(Exception ignored){}
        return null;
    }
    static boolean confirmedAck(byte[] payload,String id,String digest){
        Receipt r=receipt(payload);
        return r!=null&&r.id.equals(id)&&r.digest.equals(digest);
    }
    private static byte[] aad(String binding,String id,long start,long end){
        if(!binding(binding)||!id(id)||start<=0||end<=start)throw new IllegalArgumentException("Invalid row metadata");
        return ("AvoCARDo/journal/v1/"+binding+"/"+id+"/"+start+"/"+end).getBytes(StandardCharsets.UTF_8);
    }
    static byte[] seal(SecretKey key,String binding,String id,long start,long end,byte[] plain)throws Exception{
        if(plain==null||plain.length==0||plain.length>MAX_BYTES)throw new IllegalArgumentException("Invalid record size");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key);c.updateAAD(aad(binding,id,start,end));
        byte[] nonce=c.getIV(),body=c.doFinal(plain);
        if(nonce.length!=12)throw new IllegalStateException("Unexpected nonce");
        byte[] result=Arrays.copyOf(nonce,nonce.length+body.length);
        System.arraycopy(body,0,result,nonce.length,body.length);return result;
    }
    static byte[] open(SecretKey key,String binding,String id,long start,long end,byte[] sealed)throws Exception{
        if(sealed==null||sealed.length<29||sealed.length>MAX_BYTES+28)throw new IllegalArgumentException("Invalid encrypted row size");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Arrays.copyOf(sealed,12)));c.updateAAD(aad(binding,id,start,end));
        return c.doFinal(sealed,12,sealed.length-12);
    }
    static JSONObject point(JSONObject s){
        try{
            if(s.optInt("schema_version")!=2||s.optInt("session_count",0)<1||!"playing".equals(s.optString("state")))return null;
            String app=s.optString("app"),title=s.optString("title");
            if(!Arrays.asList("Spotify","Plex","Grayjay","YouTube","YouTube (test)","SmartTube","TiviMate","AntennaPod","Smart AudioBook Player").contains(app)||title.trim().isEmpty()||Arrays.asList("unknown","unavailable","none").contains(title.trim().toLowerCase(Locale.ROOT)))return null;
            // Never relabel uncertain or externally enriched video evidence as locally confirmed.
            if("TiviMate".equals(app)&&(Arrays.asList("live_tv","vod").contains(s.optString("tivimate_mode"))||!s.optString("tivimate_vod_progress_status","").isEmpty()))return null;
            if(Arrays.asList("SmartTube","YouTube","YouTube (test)").contains(app)&&(s.optString("metadata_source").toLowerCase(Locale.ROOT).contains("youtube")||s.optString("artwork_source").toLowerCase(Locale.ROOT).contains("youtube")))return null;
            JSONObject p=new JSONObject();
            for(String k:TEXT){
                if(s.isNull(k))continue;
                Object raw=s.opt(k);if(!(raw instanceof String))return null;
                String v=(String)raw;
                if(v.length()>300||PRIVATE_TEXT.matcher(v).find())return null;
                p.put(k,v);
            }
            if("SmartTube".equals(app)&&"identified".equals(s.optString("video_id_status"))){
                String id=s.optString("history_video_id","");
                if(id.matches("[A-Za-z0-9_-]{11}")&&id.equals(s.optString("video_id")))p.put("history_video_id",id);
            }
            long stamp=s.optLong("captured_at_ms",-1),position=s.optLong("position_ms",-1);
            double speed=s.optDouble("speed",Double.NaN);
            if(stamp<=0||stamp>=100000000000000L||position<0||position>10000000000L||!Double.isFinite(speed)||speed<.25||speed>4)return null;
            p.put("captured_at_ms",stamp).put("position_ms",position).put("speed",speed);
            for(String k:new String[]{"season_number","episode_number"})if(!s.isNull(k)){
                int n=s.optInt(k,-1);if(n<0||n>100000)return null;p.put(k,n);
            }
            return p;
        }catch(Exception e){return null;}
    }
    static byte[] interval(JSONObject previous,JSONObject current,long elapsed,long activationBoundary)throws Exception{
        if(previous==null||current==null)return null;
        long start=previous.getLong("captured_at_ms"),end=current.getLong("captured_at_ms"),gap=end-start;
        if(start<activationBoundary||gap<=0||gap>MAX_GAP_MS||elapsed<=0||elapsed>MAX_GAP_MS||Math.abs(gap-elapsed)>1500)return null;
        for(String k:IDENTITY)if(!java.util.Objects.equals(previous.opt(k),current.opt(k)))return null;
        if(PlaybackAccounting.creditedMillis(gap,current.getLong("position_ms")-previous.getLong("position_ms"),previous.getDouble("speed"))<=0)return null;
        byte[] raw=new JSONObject().put("v",1).put("id",UUID.randomUUID().toString().replace("-","")).put("before",previous).put("after",current).put("elapsed_ms",elapsed).toString().getBytes(StandardCharsets.UTF_8);
        return raw.length<=MAX_BYTES?raw:null;
    }
}
