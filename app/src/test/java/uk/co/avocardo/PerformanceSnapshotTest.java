package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
public class PerformanceSnapshotTest {
    @Test public void unavailableCountersAreNotZero(){
        assertEquals("Unavailable",PerformanceSnapshot.kib(-1));
        assertEquals("Unavailable",PerformanceSnapshot.bytes(-1));
        assertEquals("0 bytes",PerformanceSnapshot.bytes(0));
        assertEquals("123 KiB",PerformanceSnapshot.kib(123));
    }
}
