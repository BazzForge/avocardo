package uk.co.avocardo;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class TechnicalDiagnosticsDemandTest {
    @Test public void idleNeverRequestsDetailedData(){
        TechnicalDiagnosticsDemand demand=new TechnicalDiagnosticsDemand();
        for(int tick=0;tick<1200;tick++)assertFalse(demand.needsRaw());
        assertNull(demand.takeReport());
    }
    @Test public void visibleViewCollectsOnlyUntilHidden(){
        TechnicalDiagnosticsDemand demand=new TechnicalDiagnosticsDemand();Object owner=new Object();
        assertTrue(demand.setVisible(owner,true));
        assertTrue(demand.needsRaw());assertTrue(demand.viewing(owner));
        assertFalse(demand.setVisible(owner,true)); // UI refresh does not expedite twice
        assertTrue(demand.setVisible(owner,false));
        assertFalse(demand.needsRaw());
    }
    @Test public void oneShotReportDoesNotRetainDemand(){
        TechnicalDiagnosticsDemand demand=new TechnicalDiagnosticsDemand();Object owner=new Object();
        AtomicInteger delivered=new AtomicInteger();
        assertTrue(demand.request(owner,value->delivered.incrementAndGet()));
        assertFalse(demand.request(owner,value->fail("duplicate callback")));
        assertTrue(demand.needsRaw());assertFalse(demand.viewing());
        demand.takeReport().accept("fixture");
        assertEquals(1,delivered.get());assertFalse(demand.needsRaw());assertNull(demand.takeReport());
    }
    @Test public void visibleViewRemainsAfterOneShotAndCancelsOnExit(){
        TechnicalDiagnosticsDemand demand=new TechnicalDiagnosticsDemand();Object owner=new Object();
        demand.setVisible(owner,true);demand.request(owner,value->{});
        assertNotNull(demand.takeReport());assertTrue(demand.needsRaw());
        demand.request(owner,value->fail("cancelled report must not run"));
        assertTrue(demand.cancel(owner));assertFalse(demand.needsRaw());assertNull(demand.takeReport());
    }
    @Test public void staleActivityCannotClearNewerOwner(){
        TechnicalDiagnosticsDemand demand=new TechnicalDiagnosticsDemand();Object old=new Object(),current=new Object();
        demand.setVisible(old,true);demand.setVisible(current,true);
        demand.request(current,value->{});
        assertFalse(demand.cancel(old));assertTrue(demand.viewing(current));assertFalse(demand.viewing(old));
        assertNotNull(demand.takeReport());assertTrue(demand.needsRaw());
        assertTrue(demand.cancel(current));assertFalse(demand.needsRaw());
    }
    @Test public void hidingTechnicalTextDoesNotCancelExplicitFullReport(){
        TechnicalDiagnosticsDemand demand=new TechnicalDiagnosticsDemand();Object owner=new Object();
        demand.setVisible(owner,true);demand.request(owner,value->{});
        assertTrue(demand.setVisible(owner,false));assertTrue(demand.needsRaw());
        assertNotNull(demand.takeReport());assertFalse(demand.needsRaw());
    }
}
