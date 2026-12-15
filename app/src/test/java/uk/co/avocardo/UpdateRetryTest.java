package uk.co.avocardo;

import org.junit.Test;
import static org.junit.Assert.*;

public class UpdateRetryTest {
    @Test public void successfulChecksKeepNormalInterval() {
        assertEquals(21600000L, GitHubUpdates.retryInterval(true,false));
        assertEquals(21600000L, GitHubUpdates.retryInterval(true,true));
    }
    @Test public void transientFailuresRetryAfterFifteenMinutes() {
        long interval=GitHubUpdates.retryInterval(false,false);
        assertEquals(900000L,interval);
        assertFalse(GitHubUpdates.due(1000+interval-1,1000,interval));
        assertTrue(GitHubUpdates.due(1000+interval,1000,interval));
        assertTrue(GitHubUpdates.due(0,-1,interval));
    }
    @Test public void rateLimitsHaveLongerCooldown() {
        long interval=GitHubUpdates.retryInterval(false,true);
        assertEquals(3600000L,interval);
        assertFalse(GitHubUpdates.due(1000+interval-1,1000,interval));
        assertTrue(GitHubUpdates.due(1000+interval,1000,interval));
        assertTrue(GitHubUpdates.isRateLimited(429,null,null));
        assertTrue(GitHubUpdates.isRateLimited(403,"0",null));
        assertTrue(GitHubUpdates.isRateLimited(403,"23","60"));
        assertFalse(GitHubUpdates.isRateLimited(403,"23",null));
        assertFalse(GitHubUpdates.isRateLimited(403,null," "));
        assertFalse(GitHubUpdates.isRateLimited(500,"0","60"));
        assertFalse(GitHubUpdates.isRateLimited(200,"0",null));
    }
    @Test public void exceptionsAreClassifiedWithoutExposingServerContent() {
        assertTrue(GitHubUpdates.rateLimited(new GitHubUpdates.CheckUnavailable(true)));
        assertFalse(GitHubUpdates.rateLimited(new GitHubUpdates.CheckUnavailable(false)));
        assertFalse(GitHubUpdates.rateLimited(new java.io.IOException("network")));
    }
}
