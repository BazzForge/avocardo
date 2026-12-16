package uk.co.avocardo;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;

public class HistoryThumbnailCacheTest {
    private static final String A="AbCdEf123_-",B="ZyXwVu987_-",C="0123456789a",JPEG="/9j/AA==";
    @Test public void preservesVisibleCacheAndEvictsRemovedItems(){
        AtomicLong time=new AtomicLong(100);
        HistoryThumbnailCache cache=new HistoryThumbnailCache(time::get);
        long first=cache.select("home",Arrays.asList(A,B));
        assertTrue(cache.put(first,A,JPEG));assertTrue(cache.put(first,B,JPEG));
        assertEquals(first,cache.select("home",Arrays.asList(A,B)));
        cache.invalidate();
        long reopened=cache.select("home",Arrays.asList(A,B));
        assertEquals(JPEG,cache.get(reopened,A));assertEquals(JPEG,cache.get(reopened,B));
        long changed=cache.select("home",Arrays.asList(B,C));
        assertEquals("",cache.get(changed,A));assertEquals(JPEG,cache.get(changed,B));
        assertFalse(cache.put(first,A,JPEG));assertFalse(cache.put(reopened,A,JPEG));
        assertFalse(cache.put(changed,A,JPEG));assertEquals(1,cache.size());
        long empty=cache.select("home",Collections.emptyList());
        assertEquals(0,cache.size());assertFalse(cache.put(empty,B,JPEG));
    }
    @Test public void expiresWithoutRefreshingLifetimeAndClearsAcrossAccounts(){
        AtomicLong time=new AtomicLong(100);
        HistoryThumbnailCache cache=new HistoryThumbnailCache(time::get);
        long token=cache.select("home",Collections.singletonList(A));
        assertTrue(cache.put(token,A,JPEG));
        time.addAndGet(HistoryThumbnailCache.TTL_MS-1);
        assertEquals(JPEG,cache.get(token,A));
        time.incrementAndGet();cache.expire();assertEquals(0,cache.size());
        assertTrue(cache.put(token,A,JPEG));
        long other=cache.select("other",Collections.singletonList(A));
        assertEquals("",cache.get(other,A));assertFalse(cache.put(token,A,JPEG));
        assertTrue(cache.put(other,A,JPEG));cache.clear();assertEquals(0,cache.size());
        assertFalse(cache.put(other,A,JPEG));
    }
    @Test public void expiryDeadlineTracksOnlyRemainingEntries(){
        AtomicLong time=new AtomicLong(100);
        HistoryThumbnailCache cache=new HistoryThumbnailCache(time::get);
        assertEquals(-1,cache.nextExpiryDelay(time.get()));
        long token=cache.select("home",Arrays.asList(A,B));
        assertTrue(cache.put(token,A,JPEG));
        assertEquals(HistoryThumbnailCache.TTL_MS,cache.nextExpiryDelay(time.get()));
        time.addAndGet(200);
        assertTrue(cache.put(token,B,JPEG));
        assertEquals(HistoryThumbnailCache.TTL_MS-200,cache.nextExpiryDelay(time.get()));
        assertEquals(JPEG,cache.get(token,A));
        assertEquals(HistoryThumbnailCache.TTL_MS-200,cache.nextExpiryDelay(time.get()));
        time.addAndGet(HistoryThumbnailCache.TTL_MS-200);
        cache.expire();
        assertEquals(200,cache.nextExpiryDelay(time.get()));
        cache.clear();
        assertEquals(-1,cache.nextExpiryDelay(time.get()));
    }
    @Test public void boundsMembershipAndPayload(){
        HistoryThumbnailCache cache=new HistoryThumbnailCache(()->0L);
        java.util.List<String> ids=new java.util.ArrayList<>();
        for(int n=0;n<11;n++)ids.add(String.format(java.util.Locale.ROOT,"%011d",n));
        long token=cache.select("home",ids);
        for(int n=0;n<10;n++)assertTrue(cache.put(token,ids.get(n),JPEG));
        assertEquals(10,cache.size());
        assertFalse(cache.put(token,ids.get(10),JPEG));
        assertFalse(cache.put(token,ids.get(0),"https://example.invalid/image"));
        assertFalse(cache.put(token,ids.get(0),"/9j/"+"A".repeat(HistoryThumbnailCache.MAX_JPEG_CHARS)));
        assertEquals(JPEG,cache.get(token,ids.get(0)));
    }
}
