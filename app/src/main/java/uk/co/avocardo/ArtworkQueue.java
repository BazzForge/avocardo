package uk.co.avocardo;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/** Rejected requests must not remain marked as in flight. */
final class ArtworkQueue {
    private ArtworkQueue(){}
    static boolean submit(Executor executor,Set<String> inFlight,String key,Runnable work){
        if(!inFlight.add(key))return false;
        try{
            executor.execute(()->{try{work.run();}finally{inFlight.remove(key);}});
            return true;
        }catch(RejectedExecutionException rejected){
            inFlight.remove(key);return false;
        }
    }
}
