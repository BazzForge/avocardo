package uk.co.avocardo;
import java.time.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class TivimateEpgSelectionTest {
    private static TivimateEpgSelection.Cell c(String t,int l,int y,int r,boolean focus){return new TivimateEpgSelection.Cell(t,l,y,r,y+24,focus);}
    private static List<TivimateEpgSelection.Cell> guide(){
        return new ArrayList<>(Arrays.asList(c("Programme Alpha",40,30,280,false),c("20:00 - 21:00",40,70,220,false),c("A sufficiently long programme description.",40,110,420,false),
            c("Channel One",10,200,180,false),c("Programme Alpha",200,200,420,true),c("Channel Two",10,250,180,false),c("Programme Beta",200,250,420,false),c("Channel Three",10,300,180,false),c("Programme Gamma",200,300,420,false)));
    }
    @Test public void guideNeedsMatchingFocusedDetail(){
        TivimateEpgSelection.Result r=TivimateEpgSelection.match(guide(),600,480);
        assertTrue(r.guide);assertNotNull(r.selection);assertEquals("Channel One",r.selection.channel);assertEquals("Programme Alpha",r.selection.title);assertEquals("20:00",r.selection.start);
        List<TivimateEpgSelection.Cell> noDetail=guide();noDetail.remove(0);
        assertTrue(TivimateEpgSelection.match(noDetail,600,480).guide);assertNull(TivimateEpgSelection.match(noDetail,600,480).selection);
        assertFalse(TivimateEpgSelection.match(Collections.singletonList(c("Programme Alpha",200,200,420,true)),600,480).guide);
    }
    @Test public void noPromotionOnFocusOrWhileGuideOpen(){
        assertFalse(TivimateEpgSelection.handoff(true,true,true,1000,1100,1200));
        assertFalse(TivimateEpgSelection.handoff(false,true,false,1000,1100,1200));
        assertFalse(TivimateEpgSelection.handoff(false,false,true,1000,1100,1200));
        assertFalse(TivimateEpgSelection.handoff(false,true,true,1000,1100,7000));
        assertTrue(TivimateEpgSelection.handoff(false,true,true,1000,1100,1200));
    }
    @Test public void currentSlotOnlyAndMidnight(){
        long wall=Instant.parse("2026-12-16T20:30:00Z").toEpochMilli();
        assertArrayEquals(new long[]{3600000,1800000},TivimateEpgSelection.currentTiming("20:00","21:00",wall,ZoneOffset.UTC));
        assertNull(TivimateEpgSelection.currentTiming("21:00","22:00",wall,ZoneOffset.UTC));
        assertNull(TivimateEpgSelection.currentTiming("19:00","20:00",wall,ZoneOffset.UTC));
        assertArrayEquals(new long[]{7200000,1800000},TivimateEpgSelection.currentTiming("23:00","01:00",Instant.parse("2026-12-16T00:30:00Z").toEpochMilli(),ZoneOffset.UTC));
    }
}
