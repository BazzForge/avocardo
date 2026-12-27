package uk.co.avocardo;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;
import static org.junit.Assert.*;

/** Fault injection exercises the actual facade; Android hardware is not emulated. */
public class SecureSettingsRecoveryTest {
    static final class TemporaryFault extends Exception {}
    static final class Keys implements SecureSettings.Keys {
        int opens,creates,deletes;
        int failures=1;
        SecretKey existing=new SecretKeySpec(new byte[32],"AES");
        public SecretKey existing()throws Exception{
            opens++;
            if(failures>0){failures--;throw new TemporaryFault();}
            return existing;
        }
        public SecretKey create(){creates++;return new SecretKeySpec(new byte[32],"AES");}
        public void delete(){deletes++;}
    }
    /** Recovery fixtures are read-only. Any unexpected writes or deletes fail the test. */
    private static SharedPreferences preferences(Map<String,Object> values){
        return (SharedPreferences)Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),
            new Class<?>[]{SharedPreferences.class},(proxy,method,args)->{
                switch(method.getName()){
                    case "contains":return values.containsKey(args[0]);
                    case "getString":
                    case "getBoolean":
                    case "getInt":
                        return values.containsKey(args[0])?values.get(args[0]):args[1];
                    case "edit":return Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),
                        new Class<?>[]{SharedPreferences.Editor.class},(editor,op,params)->{
                            throw new AssertionError("Unexpected preference mutation: "+op.getName());
                        });
                    default:throw new AssertionError("Unexpected preference call: "+method.getName());
                }
            });
    }
    private static SecureSettings store(Map<String,Object> data,Keys keys,AtomicLong clock){
        return new SecureSettings(preferences(data),keys,clock::get,
            failure->failure instanceof TemporaryFault?0L:KeystoreRetryState.NO_RETRY);
    }
    @Test public void temporaryOpenFailureBlocksNetworkThenRecoversWithoutMutatingSettings(){
        Map<String,Object> data=new HashMap<>();
        data.put("mqtt_enabled",true);data.put("monitor",true);data.put(MonitoringPolicy.AUTHORIZED,true);
        data.put("device_id","ac_0123456789abcdef");
        Map<String,Object> before=new HashMap<>(data);
        Keys keys=new Keys();AtomicLong clock=new AtomicLong(100);
        SecureSettings store=store(data,keys,clock);
        assertFalse(store.ready());assertTrue(store.retryPending());
        assertTrue(store.readyOrRetrying());assertFalse(store.getBoolean("mqtt_enabled",true));
        try{store.getString("password","fallback");fail("protected read must fail closed");}
        catch(SecureSettings.Unavailable expected){}
        clock.set(100+KeystoreRetryState.FIRST_DELAY_MS-1);
        assertFalse(store.ready());assertEquals(1,keys.opens);
        clock.incrementAndGet();
        assertTrue(store.ready());assertFalse(store.retryPending());assertTrue(store.getBoolean("mqtt_enabled",false));
        assertEquals(2,keys.opens);assertEquals(0,keys.creates);assertEquals(0,keys.deletes);
        assertEquals(1L,store.secureRetryAttempts());assertEquals(1L,store.secureRecoveries());
        assertEquals(before,data);
    }
    @Test public void missingAliasAfterTransientErrorDoesNotRegenerateOrDeleteCiphertext(){
        Map<String,Object> data=new HashMap<>();
        data.put("secure_v1_password","encrypted-fixture");data.put("mqtt_enabled",true);
        Map<String,Object> before=new HashMap<>(data);
        Keys keys=new Keys();keys.existing=null;AtomicLong clock=new AtomicLong();
        SecureSettings store=store(data,keys,clock);
        assertFalse(store.ready());assertTrue(store.retryPending());
        clock.set(KeystoreRetryState.FIRST_DELAY_MS);
        assertFalse(store.ready());assertFalse(store.retryPending());assertFalse(store.readyOrRetrying());
        clock.set(Long.MAX_VALUE);
        assertFalse(store.ready());assertFalse(store.getBoolean("mqtt_enabled",true));
        assertEquals(2,keys.opens);assertEquals(0,keys.creates);assertEquals(0,keys.deletes);
        assertEquals(before,data);
    }
    @Test public void malformedCiphertextAfterSuccessfulOpenFailsPermanently(){
        Map<String,Object> data=new HashMap<>();Keys keys=new Keys();keys.failures=0;
        AtomicLong clock=new AtomicLong();SecureSettings store=store(data,keys,clock);
        assertTrue(store.ready());
        data.put("secure_v1_password","malformed"); // simulates damaged on-disk value
        try{store.getString("password","fallback");fail("malformed credential must not fall back");}
        catch(SecureSettings.Unavailable expected){}
        assertFalse(store.retryPending());
        clock.set(Long.MAX_VALUE);assertFalse(store.ready());
        assertEquals("malformed",data.get("secure_v1_password"));
        assertEquals(0,keys.creates);assertEquals(0,keys.deletes);
    }
}
