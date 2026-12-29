package uk.co.avocardo;

/** Conservative handset-only pacing, with ordinary capture as the fallback. */
final class HandsetCapturePolicy {
    static final long IDLE_MS=15000L, PAUSED_MS=6000L, INVENTORY_MS=6000L;
    static boolean eligible(boolean handset,boolean events,boolean screenEvents,boolean readerOrHistory,boolean detailed){
        return handset&&events&&screenEvents&&!readerOrHistory&&!detailed;
    }
    static boolean knownProvider(String name){
        return "Spotify".equals(name)||"Grayjay".equals(name)||"AntennaPod".equals(name)
            ||"Smart AudioBook Player".equals(name)||"YouTube (test)".equals(name);
    }
    static boolean reuse(boolean eligible,boolean watched,boolean dirty,int count,long age){
        return eligible&&watched&&!dirty&&count==1&&age>=0&&age<INVENTORY_MS;
    }
    static long delay(long normal,boolean eligible,boolean off,int observed,int matching,String state,boolean watched){
        if(!eligible||!off)return normal;
        if(observed==0&&matching==0&&"idle".equals(state))return Math.max(normal,IDLE_MS);
        if(observed==1&&matching==1&&watched&&"paused".equals(state))return Math.max(normal,PAUSED_MS);
        return normal;
    }
    static long callbackDelay(long now,long last){
        return last<0||now<last?0:Math.max(0,MonitoringPolicy.ACTIVE_CAPTURE_MS-(now-last));
    }
}
