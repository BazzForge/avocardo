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

 @Test public void cachedComparisonRequiresExactCoveredDays() throws Exception {
  org.json.JSONObject daily=new org.json.JSONObject().put("2026-11-01",60).put("2026-11-02",0).put("2026-11-03",120);
  org.json.JSONObject base=new org.json.JSONObject().put("scope","household").put("from","2026-11-01").put("to","2026-11-03")
      .put("coverage_start","2026-11-01").put("zone","UTC").put("cached_ms",1234).put("daily",daily);
  org.json.JSONObject result=HistoryCache.comparisonFromSnapshot(base,"2026-11-02","2026-11-03");
  assertEquals(120,result.getDouble("seconds"),0);assertTrue(result.getBoolean("comparison_snapshot"));
  assertEquals(1234,result.getLong("cached_ms"));assertFalse(result.has("recent"));assertFalse(result.has("daily"));
  assertEquals(0,HistoryCache.comparisonFromSnapshot(base,"2026-11-02","2026-11-02").getDouble("seconds"),0);
  assertNull(HistoryCache.comparisonFromSnapshot(base,"2026-10-31","2026-11-02"));
  assertNull(HistoryCache.comparisonFromSnapshot(base,"2026-11-02","2026-11-04"));
  base.put("coverage_start","2026-11-03");assertNull(HistoryCache.comparisonFromSnapshot(base,"2026-11-02","2026-11-03"));
  base.put("coverage_start",org.json.JSONObject.NULL);assertNull(HistoryCache.comparisonFromSnapshot(base,"2026-11-01","2026-11-03"));
  base.put("coverage_start","2026-11-01");daily.remove("2026-11-02");
  assertNull(HistoryCache.comparisonFromSnapshot(base,"2026-11-01","2026-11-03"));
  daily.put("2026-11-02","0");assertNull(HistoryCache.comparisonFromSnapshot(base,"2026-11-01","2026-11-03"));
 }
}
