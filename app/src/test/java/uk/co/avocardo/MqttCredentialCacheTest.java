package uk.co.avocardo;

import org.junit.Test;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class MqttCredentialCacheTest {
    @Test public void repeatedHealthyCyclesReuseOnlyThreeValues()throws Exception{
        MqttCredentialCache cache=new MqttCredentialCache();
        AtomicInteger decrypts=new AtomicInteger();
        MqttCredentialCache.Decoder decode=(name,cipher)->{decrypts.incrementAndGet();return name+"-value";};
        for(long t=0;t<3600000;t+=3000){
            for(int guard=0;guard<4;guard++){
                for(String name:new String[]{"broker","username","password"}){
                    assertEquals(name+"-value",cache.read(name,name+"-encrypted","",t,decode));
                }
            }
        }
        // Simulated policy cost, not a claim about device power or scheduling.
        assertEquals(36,decrypts.get());
        assertEquals(36L,cache.misses());
        assertEquals(14400L-36L,cache.hits());
    }

    @Test public void changedCiphertextAndRemovalNeverReturnOldValue()throws Exception{
        MqttCredentialCache cache=new MqttCredentialCache();
        MqttCredentialCache.Decoder decode=(name,cipher)->"plain-"+cipher;
        assertEquals("plain-one",cache.read("password","one","",0,decode));
        assertEquals("plain-two",cache.read("password","two","",1,decode));
        assertEquals("missing",cache.read("password",null,"missing",2,decode));
        assertEquals("plain-two",cache.read("password","two","",3,decode));
        assertEquals(3L,cache.misses());
        assertEquals(0L,cache.hits());
    }

    @Test public void clearForWriteResetOrReconnectForcesFreshRead()throws Exception{
        MqttCredentialCache cache=new MqttCredentialCache();
        AtomicInteger decrypts=new AtomicInteger();
        MqttCredentialCache.Decoder decode=(name,cipher)->Integer.toString(decrypts.incrementAndGet());
        assertEquals("1",cache.read("broker","same","",0,decode));
        assertEquals("1",cache.read("broker","same","",1,decode));
        cache.clear();
        assertEquals("2",cache.read("broker","same","",2,decode));
        cache.clear();
        assertEquals("3",cache.read("broker","same","",3,decode));
        assertEquals(1L,cache.hits());
    }

    @Test public void expiresAtBoundaryAndAfterClockRollback()throws Exception{
        MqttCredentialCache cache=new MqttCredentialCache();
        AtomicInteger decrypts=new AtomicInteger();
        MqttCredentialCache.Decoder decode=(name,cipher)->Integer.toString(decrypts.incrementAndGet());
        assertEquals("1",cache.read("username","same","",100,decode));
        assertEquals("1",cache.read("username","same","",100+MqttCredentialCache.MAX_AGE_MS-1,decode));
        assertEquals("2",cache.read("username","same","",100+MqttCredentialCache.MAX_AGE_MS,decode));
        assertEquals("3",cache.read("username","same","",50,decode));
    }

    @Test public void failedAuthenticationDropsEveryCachedValue()throws Exception{
        MqttCredentialCache cache=new MqttCredentialCache();
        MqttCredentialCache.Decoder decode=(name,cipher)->"plain-"+cipher;
        cache.read("broker","old","",0,decode);
        cache.read("password","old","",0,decode);
        try{
            cache.read("password","changed","",1,(name,cipher)->{throw new IOException("test failure");});
            fail("must fail closed");
        }catch(IOException expected){}
        assertEquals("fresh-broker",cache.read("broker","old","",2,(name,cipher)->"fresh-broker"));
        assertEquals("fresh-password",cache.read("password","old","",2,(name,cipher)->"fresh-password"));
        assertEquals(0L,cache.hits());
    }

    @Test public void validationNeverExtendsAgeOrAcceptsChangedCiphertext()throws Exception{
        MqttCredentialCache cache=new MqttCredentialCache();
        cache.read("broker","cipher","",100,(n,c)->" tcp://host:1883 ");
        assertTrue(cache.matches("broker","cipher","tcp://host:1883",101));
        assertFalse(cache.matches("broker","changed","tcp://host:1883",101));
        assertFalse(cache.matches("broker","cipher","tcp://other:1883",101));
        assertFalse(cache.matches("broker","cipher","tcp://host:1883",100+MqttCredentialCache.MAX_AGE_MS));
        assertFalse(cache.matches("broker","cipher","tcp://host:1883",99));
        assertTrue(cache.matches("username",null,"",101));
        assertFalse(cache.matches("username",null,"user",101));
        cache.clear();assertFalse(cache.matches("broker","cipher","tcp://host:1883",102));
    }
    @Test public void otherProtectedValuesCannotEnterCache()throws Exception{
        MqttCredentialCache cache=new MqttCredentialCache();
        assertFalse(MqttCredentialCache.supports("tmdb_token"));
        assertFalse(MqttCredentialCache.supports("plex_token"));
        assertFalse(MqttCredentialCache.supports("history_read_token"));
        try{
            cache.read("tmdb_token","ciphertext","",0,(name,cipher)->{fail("must not decrypt");return "";});
            fail("unexpected credential cached");
        }catch(IllegalArgumentException expected){}
        assertEquals(0L,cache.misses());
    }
}
