package uk.co.avocardo;

import java.util.concurrent.atomic.AtomicBoolean;

/** Keep the retained discovery set incomplete until every config send succeeds.
 * All timing methods run on the existing serialized MQTT worker; callbacks
 * only raise the birth flag. A failed attempt never consumes recovery. */
final class DiscoveryRecovery {
    private final AtomicBoolean birthPending=new AtomicBoolean(false);
    private long completedAt=-1;
    void signalBirth(){birthPending.set(true);}
    boolean due(long now){
        return MonitoringPolicy.discoveryDue(now,completedAt)
            ||MonitoringPolicy.discoveryBirthDue(birthPending.get(),now,completedAt);
    }
    boolean begin(){
        // Invalidating first makes the next existing MQTT cycle retry if a send
        // throws. Clear the old birth signal, not a later callback during sends.
        completedAt=-1;
        return birthPending.getAndSet(false);
    }
    void completed(long now){completedAt=now;}
    void reset(){completedAt=-1;birthPending.set(false);}
}
