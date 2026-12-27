package uk.co.avocardo;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.ToLongFunction;

/** Access-ordered cache with a hard entry and estimated payload-memory budget.
 * Callers own synchronization; no references are retained after eviction.
 */
final class WeightedCache<K,V> {
    private final int maxEntries;
    private final long maxWeight;
    private final ToLongFunction<V> weigh;
    private final LinkedHashMap<K,V> values=new LinkedHashMap<>(16,.75f,true);
    private long weight;
    WeightedCache(int entries,long budget,ToLongFunction<V> weigh){
        if(entries<1||budget<1)throw new IllegalArgumentException("Invalid cache budget");
        this.maxEntries=entries;this.maxWeight=budget;this.weigh=weigh;
    }
    V get(K key){return values.get(key);}
    int size(){return values.size();}
    long weight(){return weight;}
    void clear(){values.clear();weight=0;}
    void removeIf(java.util.function.Predicate<V> expired){
        java.util.Iterator<Map.Entry<K,V>> it=values.entrySet().iterator();
        while(it.hasNext()){
            V value=it.next().getValue();
            if(expired.test(value)){weight-=cost(value);it.remove();}
        }
    }
    private long cost(V value){return Math.max(1,weigh.applyAsLong(value));}
    void put(K key,V value){
        V old=values.remove(key);
        if(old!=null)weight-=cost(old);
        long n=cost(value);
        if(n>maxWeight)return;
        // Make space before adding: no overflow or transient over-budget state.
        while(!values.isEmpty()&&(values.size()>=maxEntries||weight>maxWeight-n)){
            java.util.Iterator<Map.Entry<K,V>> iterator=values.entrySet().iterator();
            Map.Entry<K,V> first=iterator.next();
            weight-=cost(first.getValue());iterator.remove();
        }
        values.put(key,value);weight+=n;
    }
}
