package uk.co.avocardo;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Same FIFO, single-worker semantics as a single-thread executor, but no
 * retained idle thread after work completes. No recurring maintenance task. */
final class IdleWorker {
    private IdleWorker(){}
    static ThreadPoolExecutor serial(String name){return serial(name,30000L);}
    static ThreadPoolExecutor serial(String name,long idleMs){
        ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,idleMs,TimeUnit.MILLISECONDS,
            new LinkedBlockingQueue<Runnable>(),r->new Thread(r,name));
        worker.allowCoreThreadTimeOut(true);
        return worker;
    }
}
