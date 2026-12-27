package uk.co.avocardo;

/** Worker-confined policy. No wakeups, Android calls or network side effects.
 * A handset which has stopped serving media may defer a replacement socket
 * after a confirmed transport loss. This never extends media freshness or
 * the broker's keepalive, and never delays a foreground/playing recovery.
 * Elapsed time bounds the hold; awake time identifies a sustained connection.
 */
final class MqttStandbyRecovery {
    static final long STABLE_AWAKE_MS=120000L, MAX_HOLD_MS=120000L;
    private long connectedAwake=-1, holdUntil=-1;
    private int losses;
    private boolean reportedHold;
    static boolean emptyIdle(String state,int sessions){
        return "idle".equals(state)&&sessions==0;
    }
    void connected(long awake){
        connectedAwake=awake;releaseHold();
    }
    void healthy(long awake){
        if(connectedAwake>=0&&awake>=connectedAwake&&awake-connectedAwake>=STABLE_AWAKE_MS)losses=0;
    }
    /** Only one loss can be recorded for each successfully connected socket. */
    boolean lost(long elapsed,boolean standby){
        if(connectedAwake<0)return false;
        connectedAwake=-1;
        if(!standby){releaseHold();return false;}
        losses=Math.min(losses+1,3);
        holdUntil=elapsed+Math.min(MAX_HOLD_MS,30000L<<(losses-1));
        reportedHold=false;
        return true;
    }
    void disconnected(){connectedAwake=-1;}
    void releaseHold(){holdUntil=-1;reportedHold=false;}
    void reset(){disconnected();releaseHold();losses=0;}
    long remaining(long elapsed){return holdUntil<0?0:Math.max(0,holdUntil-elapsed);}
    boolean defer(long elapsed,boolean standby){
        if(!standby){releaseHold();return false;}
        return remaining(elapsed)>0;
    }
    boolean firstDeferral(){
        if(reportedHold)return false;
        reportedHold=true;return true;
    }
    /** No full history batch after every brief standby reconnect. First
     * download and newly acknowledged journal data remain eligible, and the
     * normal five-minute download fallback and manual queries are unchanged. */
    static boolean historyAllowed(boolean standby,long now,long last,long ack,long downloadedAck){
        return !standby||last<0||now<last||now-last>=300000L||ack>downloadedAck;
    }
    /** Existing standby policy, kept separate from the healthy interactive case. */
    static long fallbackDelay(boolean standby,boolean journalEnabled,long age,
                              boolean online,long sincePublish,long retryRemaining,long holdRemaining){
        return fallbackDelay(standby,false,journalEnabled,age,online,sincePublish,retryRemaining,holdRemaining);
    }
    /** Empty handset samples can use a slower fallback with no journal.
     * Only a healthy, connected, online handset qualifies when interactive;
     * active media, unknown capture, TV and recovery keep the original cadence.
     * Freshness, heartbeat and retry deadlines still bound the delay. */
    static long fallbackDelay(boolean standby,boolean healthyInteractiveIdle,boolean journalEnabled,long age,
                              boolean online,long sincePublish,long retryRemaining,long holdRemaining){
        return fallbackDelay(standby,healthyInteractiveIdle,journalEnabled,age,online,sincePublish,retryRemaining,holdRemaining,false);
    }
    static long fallbackDelay(boolean standby,boolean healthyInteractiveIdle,boolean journalEnabled,long age,
                              boolean online,long sincePublish,long retryRemaining,long holdRemaining,boolean blankIdle){
        if((!standby&&(!healthyInteractiveIdle||!online))||journalEnabled||age<0||age>=MonitoringPolicy.CAPTURE_MAX_AGE_MS)return 3000L;
        long delay=Math.min(10000L,MonitoringPolicy.CAPTURE_MAX_AGE_MS-age);
        if(online)delay=Math.min(delay,MonitoringPolicy.heartbeatInterval(blankIdle)-sincePublish);
        if(retryRemaining>0)delay=Math.min(delay,retryRemaining);
        if(holdRemaining>0)delay=Math.min(delay,holdRemaining);
        return Math.max(1000L,delay);
    }
}
