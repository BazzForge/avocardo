package uk.co.avocardo;

import java.util.HashMap;
import java.util.Map;

/**
 * Process-only reuse of exactly the three MQTT credentials. The owner serializes
 * all calls with credential storage. A ciphertext change, expiry, or failure
 * must never return an older plaintext value. No timer, persistence or logging.
 */
final class MqttCredentialCache {
    static final long MAX_AGE_MS=300000L;
    interface Decoder { String decrypt(String name,String ciphertext)throws Exception; }
    private static final class Entry {
        final String ciphertext,plaintext;
        final long decodedAt;
        Entry(String ciphertext,String plaintext,long decodedAt){
            this.ciphertext=ciphertext;this.plaintext=plaintext;this.decodedAt=decodedAt;
        }
    }
    private final Map<String,Entry> entries=new HashMap<>();
    private long hits,misses;
    static boolean supports(String name){
        return "broker".equals(name)||"username".equals(name)||"password".equals(name);
    }
    String read(String name,String ciphertext,String fallback,long now,Decoder decoder)throws Exception{
        if(!supports(name))throw new IllegalArgumentException("Not an MQTT credential");
        if(ciphertext==null){entries.remove(name);return fallback;}
        Entry old=entries.get(name);
        if(old!=null&&old.ciphertext.equals(ciphertext)&&now>=old.decodedAt&&now-old.decodedAt<MAX_AGE_MS){
            hits++;return old.plaintext;
        }
        // Drop the old entry before attempting authentication, even if it fails.
        entries.remove(name);misses++;
        try{
            String value=decoder.decrypt(name,ciphertext);
            entries.put(name,new Entry(ciphertext,value,now));
            return value;
        }catch(Exception failed){clear();throw failed;}
    }
    // A fast validation is not a read: never renew the age or return plaintext.
    // On any mismatch the caller must use the ordinary authenticated read path.
    boolean matches(String name,String ciphertext,String expected,long now){
        if(!supports(name))throw new IllegalArgumentException("Not an MQTT credential");
        if(ciphertext==null)return "".equals(expected)&&!entries.containsKey(name);
        Entry entry=entries.get(name);
        return entry!=null&&entry.ciphertext.equals(ciphertext)&&now>=entry.decodedAt
            &&now-entry.decodedAt<MAX_AGE_MS
            &&expected.equals("broker".equals(name)?entry.plaintext.trim():entry.plaintext);
    }
    void clear(){entries.clear();}
    long hits(){return hits;}
    long misses(){return misses;}
}
