package uk.co.avocardo;

import org.junit.Test;
import static org.junit.Assert.*;

public class KeystoreRetryStateTest {
    @Test public void boundedBackoffNeverRunsEarly(){
        KeystoreRetryState retry=new KeystoreRetryState();
        long now=100;
        assertTrue(retry.mayAttempt(now));
        for(int i=0;i<KeystoreRetryState.MAX_RETRIES;i++){
            retry.failed(0,now);
            long delay=KeystoreRetryState.FIRST_DELAY_MS<<i;
            assertTrue(retry.pending());
            assertFalse(retry.mayAttempt(now+delay-1));
            now+=delay;
            assertTrue(retry.mayAttempt(now));
            retry.attempting();
        }
        retry.failed(0,now);
        assertTrue(retry.terminal());
        assertFalse(retry.pending());
        assertFalse(retry.mayAttempt(Long.MAX_VALUE));
        assertEquals(5L,retry.attempts());
    }

    @Test public void respectsPlatformHintWithoutOverflow(){
        KeystoreRetryState retry=new KeystoreRetryState();
        retry.failed(123456,100);
        assertFalse(retry.mayAttempt(123555));
        assertTrue(retry.mayAttempt(123556));
        retry.reset();
        retry.failed(Long.MAX_VALUE,100);
        assertFalse(retry.mayAttempt(Long.MAX_VALUE-1));
        assertTrue(retry.mayAttempt(Long.MAX_VALUE));
    }

    @Test public void successClosesEpisodeAndResetsDelay(){
        KeystoreRetryState retry=new KeystoreRetryState();
        retry.failed(0,0);
        retry.attempting();retry.succeeded();
        assertEquals(1L,retry.recoveries());
        assertFalse(retry.pending());
        assertTrue(retry.mayAttempt(10000));
        retry.failed(0,10001);
        assertTrue(retry.mayAttempt(20001));
        assertEquals(1L,retry.attempts());
    }

    @Test public void permanentFailureNeverAutoRecovers(){
        KeystoreRetryState retry=new KeystoreRetryState();
        retry.failed(KeystoreRetryState.NO_RETRY,0);
        retry.failed(0,999999);
        assertTrue(retry.terminal());
        assertFalse(retry.mayAttempt(Long.MAX_VALUE));
        retry.reset();
        assertTrue(retry.mayAttempt(0));
        assertEquals(0L,retry.recoveries());
    }

    @Test public void unknownAndAuthenticationErrorsFailClosedOnEverySdk(){
        for(int api:new int[]{26,30,31,33,35}){
            assertEquals(-1L,KeystoreFailureClassifier.retryHint(new java.security.ProviderException("unknown"),api));
            assertEquals(-1L,KeystoreFailureClassifier.retryHint(new javax.crypto.AEADBadTagException("invalid"),api));
            assertEquals(-1L,KeystoreFailureClassifier.retryHint(new java.security.ProviderException(new SecureSettings.Unavailable()),api));
            assertEquals(-1L,KeystoreFailureClassifier.retryHint(new IllegalArgumentException("malformed"),api));
        }
    }
}
