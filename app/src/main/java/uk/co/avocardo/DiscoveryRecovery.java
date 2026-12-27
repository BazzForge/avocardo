package uk.co.avocardo;

import java.util.concurrent.atomic.AtomicBoolean;

/** Keep the retained discovery set incomplete until every config send succeeds.
 * All timing methods run on the existing serialized MQTT worker; callbacks
 * only raise the birth flag. A failed attempt never consumes recovery. */
final class DiscoveryRecovery {
    private final AtomicBoolean birthPending=new AtomicBoolean(false);
    private long completedAt=-1;
    private boolean subscribed,observedBirth;
    void subscription(boolean accepted){subscribed=accepted;}
    void signalBirth(){birthPending.set(true);}
    boolean due(long now){
        return MonitoringPolicy.discoveryDue(now,completedAt,subscribed,observedBirth)
            ||MonitoringPolicy.discoveryBirthDue(birthPending.get(),now,completedAt);
    }
    boolean begin(){
        // Invalidating first makes the next existing MQTT cycle retry if a send
        // throws. Clear the old birth signal, not a later callback during sends.
        completedAt=-1;
        boolean birth=birthPending.getAndSet(false);
        if(birth)observedBirth=true;
        return birth;
    }
    void completed(long now){completedAt=now;}
    void reset(){completedAt=-1;subscribed=false;observedBirth=false;birthPending.set(false);}
}
