package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.io.IOException;

public class PublicHistoryRegressionTest {
 @Test public void resumeWindowIncludesTwoMinutesAndExactBoundary() {
  assertTrue(HistoryReport.resumeGap(0));
  assertTrue(HistoryReport.resumeGap(120000));
  assertTrue(HistoryReport.resumeGap(900000));
  assertFalse(HistoryReport.resumeGap(900001));
  assertFalse(HistoryReport.resumeGap(-1));
 }
 @Test public void creditsWallTimeNotMediaTime() {
  assertEquals(10000L,PlaybackAccounting.creditedMillis(10000,20000,2));
  assertEquals(10000L,PlaybackAccounting.creditedMillis(10000,5000,.5));
 }
 @Test public void rejectsSeekPauseAndLongGaps() {
  assertEquals(0L,PlaybackAccounting.creditedMillis(10000,60000,1));
  assertEquals(0L,PlaybackAccounting.creditedMillis(10000,0,1));
  assertEquals(0L,PlaybackAccounting.creditedMillis(35001,35001,1));
  assertEquals(0L,PlaybackAccounting.creditedMillis(10000,10000,Double.NaN));
 }
 @Test public void classifiesVideosAndMusicSeparately() {
  assertEquals("video",PlaybackAccounting.kind("Grayjay",""));
  assertEquals("music",PlaybackAccounting.kind("Spotify",""));
  assertEquals("film",PlaybackAccounting.kind("Plex","movie"));
 }
 @Test public void oldSnapshotCannotOverwriteNewerOrClearedCache() {
  HistorySnapshotPolicy p=new HistorySnapshotPolicy();
  HistorySnapshotPolicy.Ticket old=p.begin(1), newer=p.begin(2);
  p.saved(newer);
  assertFalse(p.maySave(old));
  assertFalse(p.maySave(newer));
  HistorySnapshotPolicy.Ticket pending=p.begin(3);
  p.clear();
  assertFalse(p.maySave(pending));
  assertTrue(p.maySave(p.begin(4)));
 }
 @Test public void cacheReadHonoursExactLimit() throws Exception {
  assertArrayEquals(new byte[]{1,2},HistorySnapshotPolicy.readBounded(new ByteArrayInputStream(new byte[]{1,2}),2));
 }
 @Test(expected=IOException.class) public void cacheReadRejectsOversizedData() throws Exception {
  HistorySnapshotPolicy.readBounded(new ByteArrayInputStream(new byte[]{1,2,3}),2);
 }
 @Test public void enrollmentRequiresMatchingCanonicalDigest() {
  String a="a".repeat(64);
  assertTrue(HistorySnapshotPolicy.matchesEnrollment(a,a));
  assertFalse(HistorySnapshotPolicy.matchesEnrollment(a,"b".repeat(64)));
  assertFalse(HistorySnapshotPolicy.matchesEnrollment("a","a"));
 }
 @Test public void bufferingAndHiddenControlsCannotFabricatePlayback() {
  assertEquals("unknown",TivimatePlaybackPolicy.vodState(false,true,false,"none",10000,60000));
  assertEquals("unknown",TivimatePlaybackPolicy.vodState(true,false,true,"none",10000,60000));
  assertEquals("paused",TivimatePlaybackPolicy.vodState(true,false,true,"play",10000,60000));
  assertEquals("unknown",TivimatePlaybackPolicy.vodState(true,false,true,"play",10000,60000,true,false));
 }
 @Test public void weightedCacheEvictsLeastRecentlyUsedAndRejectsOversizedEntries() {
  WeightedCache<String,String> c=new WeightedCache<>(2,6,String::length);
  c.put("a","aa");c.put("b","bb");assertEquals("aa",c.get("a"));
  c.put("c","cc");assertNull(c.get("b"));assertEquals(2,c.size());assertEquals(4L,c.weight());
  c.put("d","1234567");assertNull(c.get("d"));assertEquals(4L,c.weight());
  c.clear();assertEquals(0L,c.weight());
 }
}
