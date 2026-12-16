package uk.co.avocardo;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

public class IdleWorkerTest {
    @Test public void serialWorkRetiresAndRestarts() throws Exception {
        ThreadPoolExecutor worker=IdleWorker.serial("test-idle",100L);
        try{
            assertEquals(0,worker.getPoolSize());
            AtomicInteger order=new AtomicInteger();
            CountDownLatch release=new CountDownLatch(1);
            java.util.concurrent.Future<Integer> first=worker.submit(()->{
                if(!release.await(3,TimeUnit.SECONDS))throw new AssertionError("test release timed out");
                return order.incrementAndGet();
            });
            java.util.concurrent.Future<Integer> second=worker.submit(()->order.incrementAndGet());
            release.countDown();
            assertEquals(1,first.get(3,TimeUnit.SECONDS).intValue());
            assertEquals(2,second.get(3,TimeUnit.SECONDS).intValue());
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
            while(worker.getPoolSize()!=0&&System.nanoTime()<deadline)Thread.sleep(10);
            assertEquals(0,worker.getPoolSize());
            assertEquals(3,worker.submit(()->order.incrementAndGet()).get(3,TimeUnit.SECONDS).intValue());
        }finally{worker.shutdownNow();}
    }
}
