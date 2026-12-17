package uk.co.avocardo;

/** Demand-driven retry policy, owned by the serialized SecureSettings store.
 * No timer. Non-retryable and exhausted failures stay closed until explicit
 * reset or process restart. All times are elapsed realtime, not wall time. */
final class KeystoreRetryState {
    static final long NO_RETRY=-1L, FIRST_DELAY_MS=10000L;
    static final int MAX_RETRIES=5;
    private boolean terminal;
    private long retryAt=NO_RETRY;
    private int scheduled;
    private long attempts,recoveries;

    boolean pending(){return !terminal&&retryAt!=NO_RETRY;}
    boolean terminal(){return terminal;}
    boolean mayAttempt(long now){return !terminal&&(!pending()||now>=retryAt);}
    void attempting(){if(pending())attempts++;}
    void failed(long hint,long now){
        if(terminal||hint<0L||scheduled>=MAX_RETRIES){
            terminal=true;retryAt=NO_RETRY;return;
        }
        long delay=Math.max(FIRST_DELAY_MS<<scheduled,hint);
        scheduled++;
        // Respect even a long platform hint; never overflow into an early retry.
        retryAt=now>Long.MAX_VALUE-delay?Long.MAX_VALUE:now+delay;
    }
    void succeeded(){
        if(pending())recoveries++;
        reset();
    }
    void reset(){terminal=false;retryAt=NO_RETRY;scheduled=0;}
    long attempts(){return attempts;}
    long recoveries(){return recoveries;}
}
