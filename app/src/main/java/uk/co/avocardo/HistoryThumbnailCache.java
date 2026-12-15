package uk.co.avocardo;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** RAM-only artwork for the last visible recent-activity list.
 * No disk files, history database writes, backup or journal entries. */
final class HistoryThumbnailCache {
    static final int MAX_ITEMS=10, MAX_JPEG_CHARS=43692;
    static final long TTL_MS=10*60*1000L;
    static final HistoryThumbnailCache shared=new HistoryThumbnailCache(()->System.nanoTime()/1_000_000L);
    static {
        Executors.newSingleThreadScheduledExecutor(r->{
            Thread t=new Thread(r,"history-thumbnail-expiry");t.setDaemon(true);return t;
        }).scheduleWithFixedDelay(shared::expire,30,30,TimeUnit.SECONDS);
    }
    private static final class Entry {
        final String jpeg;final long created;
        Entry(String jpeg,long created){this.jpeg=jpeg;this.created=created;}
    }
    private final LongSupplier clock;
    private final Map<String,Entry> entries=new LinkedHashMap<>();
    private Set<String> visible=new LinkedHashSet<>();
    private String binding="";
    private long generation;
    HistoryThumbnailCache(LongSupplier clock){this.clock=clock;}
    static boolean validKey(String key){return SmartTubeDisplay.validId(key)||MetadataEnricher.validHistoryPoster(key);}
    synchronized long select(String account,Collection<String> ids){
        boolean changed=!binding.equals(account);
        if(changed){entries.clear();binding=account;}
        Set<String> next=new LinkedHashSet<>();
        for(String id:ids){
            if(validKey(id))next.add(id);
            if(next.size()==MAX_ITEMS)break;
        }
        changed|=!visible.equals(next);
        entries.keySet().retainAll(next);visible=next;expire();
        if(changed)++generation;
        return generation;
    }
    synchronized void expire(){
        long now=clock.getAsLong();
        entries.values().removeIf(e->now<e.created||now-e.created>=TTL_MS);
    }
    synchronized boolean accepts(long token,String id){return token==generation&&visible.contains(id);}
    synchronized String get(long token,String id){
        expire();Entry value=accepts(token,id)?entries.get(id):null;
        return value==null?"":value.jpeg;
    }
    synchronized boolean put(long token,String id,String jpeg){
        if(!accepts(token,id)||jpeg==null||jpeg.length()<4||jpeg.length()>MAX_JPEG_CHARS||
                !jpeg.startsWith("/9j/")||!jpeg.matches("[A-Za-z0-9+/]+={0,2}"))return false;
        expire();entries.put(id,new Entry(jpeg,clock.getAsLong()));return true;
    }
    synchronized void invalidate(){++generation;}
    synchronized void clear(){invalidate();entries.clear();visible.clear();binding="";}
    synchronized int size(){expire();return entries.size();}
}
