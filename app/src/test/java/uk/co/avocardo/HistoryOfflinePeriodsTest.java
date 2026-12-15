package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

public class HistoryOfflinePeriodsTest {
 @Test public void cacheKeysAreBoundedAndUnfiltered(){
  assertArrayEquals(new String[]{"month","week","today","all"},HistorySnapshotPolicy.periods());
  for(String period:HistorySnapshotPolicy.periods()){
   assertEquals(period,HistoryCache.cachePeriod(HistoryCache.query(period)));
   Map<String,String> filtered=new LinkedHashMap<>(HistoryCache.query(period));filtered.put("provider","Plex");
   assertNull(HistoryCache.cachePeriod(filtered));
   assertEquals("week".equals(period)?null:"0",HistoryCache.rawQuery(HistoryCache.query(period)).get("display_titles"));
  }
  assertFalse(HistorySnapshotPolicy.cacheable("../week"));
  assertFalse(HistorySnapshotPolicy.cacheable("custom"));
 }
 @Test public void previousPeriodsRemainDatedAndNeverAcceptFutureDates(){
  LocalDate today=LocalDate.of(2026,12,15),yesterday=today.minusDays(1),lastWeek=today.minusWeeks(1);
  assertTrue(HistorySnapshotPolicy.validRange("today",yesterday,yesterday,today));
  assertTrue(HistorySnapshotPolicy.previousPeriod("today",yesterday,today));
  assertTrue(HistorySnapshotPolicy.previousPeriod("week",lastWeek,today));
  assertFalse(HistorySnapshotPolicy.previousPeriod("week",yesterday,today));
  assertTrue(HistorySnapshotPolicy.previousPeriod("month",today.minusMonths(1),today));
  assertFalse(HistorySnapshotPolicy.validRange("today",today,today.plusDays(1),today));
  assertFalse(HistorySnapshotPolicy.validRange("week",lastWeek,today,today));
  assertFalse(HistorySnapshotPolicy.validRange("month",today.minusMonths(1),today,today));
  assertTrue(HistorySnapshotPolicy.validRange("all",today.minusYears(1),today,today));
 }
}
