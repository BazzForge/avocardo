package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
public class WeightedCacheExpiryTest {
 @Test public void pruneReleasesWeightAndPreservesLiveEntries(){
  WeightedCache<String,Integer> cache=new WeightedCache<>(3,10L,v->v);
  cache.put("expired",4);cache.put("live",5);
  cache.removeIf(v->v==4);
  assertNull(cache.get("expired"));assertEquals(Integer.valueOf(5),cache.get("live"));
  assertEquals(5L,cache.weight());assertEquals(1,cache.size());
  cache.put("new",5);assertEquals(10L,cache.weight());assertEquals(2,cache.size());
  cache.removeIf(v->true);assertEquals(0L,cache.weight());assertEquals(0,cache.size());
 }
 @Test public void pruningDoesNotChangeSurvivorsAccessOrder(){
  WeightedCache<String,Integer> cache=new WeightedCache<>(2,20L,v->v);
  cache.put("a",2);cache.put("b",3);cache.get("a");
  cache.removeIf(v->false);cache.put("c",4);
  assertNull(cache.get("b"));assertNotNull(cache.get("a"));assertEquals(6L,cache.weight());
 }
}
