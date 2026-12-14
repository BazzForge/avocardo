package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.io.IOException;

public class PublicHistoryRegressionTest {
 @Test public void nowPlayingUsesReadableMediaCategories() {
  assertEquals("Film",MainActivity.nowPlayingCategory("film"));
  assertEquals("TV episode",MainActivity.nowPlayingCategory("episode"));
  assertEquals("Live TV",MainActivity.nowPlayingCategory("live_tv"));
  assertEquals("Music",MainActivity.nowPlayingCategory("music"));
  assertEquals("Podcast",MainActivity.nowPlayingCategory("podcast"));
  assertEquals("Audiobook",MainActivity.nowPlayingCategory("audiobook"));
  assertEquals("",MainActivity.nowPlayingCategory("other"));
 }

 @Test public void resumeWindowIncludesTwoMinutesAndExactBoundary() {
  assertTrue(HistoryReport.resumeGap(0));
  assertTrue(HistoryReport.resumeGap(120000));
  assertTrue(HistoryReport.resumeGap(900000));
  assertTrue(HistoryReport.resumeGap(3600000));
  assertFalse(HistoryReport.resumeGap(3600001));
  assertFalse(HistoryReport.resumeGap(-1));
 }
 @Test public void heatmapSplitsMidnightAndConservesTime() {
  java.time.ZoneId zone=java.time.ZoneId.of("Europe/London");
  long from=java.time.ZonedDateTime.of(2026,12,14,23,30,0,0,zone).toInstant().toEpochMilli();
  long[] hours=new long[24];long[][] week=new long[7][24];
  HistoryReport.addVideoHours(hours,week,from,from+3600000,zone);
  assertEquals(1800000L,week[0][23]);assertEquals(1800000L,week[1][0]);
  assertEquals(1800000L,hours[23]);assertEquals(1800000L,hours[0]);
  long sum=0;for(long[] row:week)for(long cell:row)sum+=cell;assertEquals(3600000L,sum);
 }
 @Test public void heatmapRepeatedHourIsCountedTwiceWithoutInflation() {
  java.time.ZoneId zone=java.time.ZoneId.of("Europe/London");
  long from=java.time.Instant.parse("2026-10-25T00:00:00Z").toEpochMilli();
  long[] hours=new long[24];long[][] week=new long[7][24];
  HistoryReport.addVideoHours(hours,week,from,from+7200000,zone);
  assertEquals(7200000L,week[6][1]);assertEquals(7200000L,hours[1]);
 }
 @Test public void heatmapSkipsMissingSpringHour() {
  java.time.ZoneId zone=java.time.ZoneId.of("Europe/London");
  long from=java.time.Instant.parse("2026-03-29T00:30:00Z").toEpochMilli();
  long[] hours=new long[24];long[][] week=new long[7][24];
  HistoryReport.addVideoHours(hours,week,from,from+3600000,zone);
  assertEquals(1800000L,week[6][0]);assertEquals(0L,week[6][1]);assertEquals(1800000L,week[6][2]);
 }
 private static org.json.JSONArray heatmap(double value) throws Exception {
  org.json.JSONArray rows=new org.json.JSONArray();
  for(int d=0;d<7;d++){org.json.JSONArray row=new org.json.JSONArray();for(int h=0;h<24;h++)row.put(d==0&&h==16?value:0);rows.put(row);}
  return rows;
 }
 @Test public void readsHomeAssistantHeatmapSchema() throws Exception {
  org.json.JSONObject base=new org.json.JSONObject().put("insights",new org.json.JSONObject().put("heatmap",heatmap(120)));
  assertEquals(120,HistoryPage.viewingHeatmap(base)[0][16],0);
 }
 @Test public void combinesReconciledPendingHeatmap() throws Exception {
  org.json.JSONObject base=new org.json.JSONObject().put("insights",new org.json.JSONObject().put("heatmap",heatmap(120)));
  org.json.JSONObject pending=new org.json.JSONObject().put("video_week_hours",heatmap(30));
  org.json.JSONObject result=new org.json.JSONObject(base.toString()).put("video_hours",new org.json.JSONObject());
  HistoryCache.combineVideoHeatmap(result,base,pending);
  assertEquals(150,HistoryPage.viewingHeatmap(result)[0][16],0);
  assertEquals(120,HistoryPage.viewingHeatmap(base)[0][16],0);
 }
 @Test public void missingPendingMatrixRemovesStaleHeatmap() throws Exception {
  org.json.JSONObject base=new org.json.JSONObject().put("insights",new org.json.JSONObject().put("heatmap",heatmap(120)));
  org.json.JSONObject result=new org.json.JSONObject(base.toString()).put("video_hours",new org.json.JSONObject());
  HistoryCache.combineVideoHeatmap(result,base,new org.json.JSONObject());
  assertNull(HistoryPage.viewingHeatmap(result));
 }
 @Test public void rejectsMalformedHeatmap() throws Exception {
  org.json.JSONArray rows=heatmap(30);rows.getJSONArray(1).put(2,-1);
  assertNull(HistoryPage.viewingHeatmap(new org.json.JSONObject().put("video_week_hours",rows)));
 }
 @Test public void dashboardReadOnlyQueryValidation() throws Exception {
  org.json.JSONObject query=new org.json.JSONObject().put("period","month").put("provider","Plex");
  assertEquals("Plex",HistoryDashboardActivity.validateQuery(query).get("provider"));
  for(org.json.JSONObject invalid:new org.json.JSONObject[]{
      new org.json.JSONObject().put("period","month").put("action","delete"),
      new org.json.JSONObject().put("period","month").put("start","2026-01-01"),
      new org.json.JSONObject().put("period","custom").put("start","2026-12-12").put("end","2026-12-01"),
      new org.json.JSONObject().put("period","month").put("provider",42)
  }){
    try{HistoryDashboardActivity.validateQuery(invalid);fail("Invalid query accepted");}catch(IllegalArgumentException expected){}
  }
 }
 @Test public void localRankingsUseCreditedDurationAndRespectTitlePolicy() throws Exception {
  java.time.ZoneId zone=java.time.ZoneId.of("Europe/London");
  java.time.LocalDate day=java.time.LocalDate.of(2026,12,14);
  HistoryReport report=new HistoryReport("today","","",java.util.Collections.emptyMap(),day,zone);
  long t=day.atStartOfDay(zone).toInstant().toEpochMilli();
  org.json.JSONObject a=new org.json.JSONObject().put("app","Plex").put("content_type","film").put("title","Example film");
  org.json.JSONObject b=new org.json.JSONObject().put("app","Plex").put("content_type","film").put("title","Private title");
  report.add(a,"This device",t,t+10000,true);
  report.add(b,"This device",t+10000,t+20000,false);
  report.add(a,"This device",t+20000,t+30000,true);
  org.json.JSONObject result=report.json();
  org.json.JSONArray ranked=result.getJSONObject("insights").getJSONArray("ranked");
  assertEquals(1,ranked.length());assertEquals("Example film",ranked.getJSONObject(0).getString("title"));
  assertEquals(20,ranked.getJSONObject(0).getDouble("seconds"),0);
  assertEquals(30,result.getDouble("seconds"),0);
 }
 @Test public void viewingStatsCountDistinctMediaAndDoNotCountResumeTwice() throws Exception {
  java.time.LocalDate day=java.time.LocalDate.of(2026,12,14);
  java.time.ZoneId zone=java.time.ZoneId.of("UTC");
  HistoryReport report=new HistoryReport("today","","",java.util.Collections.emptyMap(),day,zone);
  long t=day.atStartOfDay(zone).toInstant().toEpochMilli();
  org.json.JSONObject film=new org.json.JSONObject().put("app","Plex").put("content_type","film").put("title","Film");
  org.json.JSONObject episode=new org.json.JSONObject().put("app","Plex").put("content_type","episode").put("title","Episode").put("series_name","Show").put("season_number",1).put("episode_number",1);
  report.add(film,"device",t,t+10000);
  report.add(film,"device",t+20000,t+30000);
  report.add(episode,"device",t+30000,t+40000);
  report.add(new org.json.JSONObject(episode.toString()).put("episode_number",2),"device",t+40000,t+50000);
  org.json.JSONObject s=report.json().getJSONObject("insights").getJSONObject("viewing_stats");
  assertEquals(1,s.getInt("films"));assertEquals(2,s.getInt("episodes"));assertEquals(1,s.getInt("series"));
  assertEquals(3,s.getLong("video_sessions"));assertEquals(40,s.getDouble("video_seconds"),0);
 }
 @Test public void viewingStatsRespectTitleRetention() throws Exception {
  java.time.LocalDate day=java.time.LocalDate.of(2026,12,14);
  java.time.ZoneId zone=java.time.ZoneId.of("UTC");long t=day.atStartOfDay(zone).toInstant().toEpochMilli();
  HistoryReport report=new HistoryReport("today","","",java.util.Collections.emptyMap(),day,zone);
  report.add(new org.json.JSONObject().put("app","Plex").put("content_type","episode").put("title","Private").put("series_name","Private series"),"device",t,t+10000,false);
  org.json.JSONObject s=report.json().getJSONObject("insights").getJSONObject("viewing_stats");
  assertEquals(0,s.getInt("episodes"));assertEquals(0,s.getInt("series"));
  assertTrue(s.getBoolean("titles_partial"));assertTrue(s.getBoolean("series_partial"));
 }
 @Test public void dedicatedAudioPlayersAreNotVideo() {
  assertEquals("podcast",PlaybackAccounting.kind("AntennaPod",""));
  assertEquals("audiobook",PlaybackAccounting.kind("Smart AudioBook Player",""));
  assertFalse(HistoryReport.videoKind("podcast"));
  assertFalse(HistoryReport.videoKind("audiobook"));
  assertEquals("Episode — Host",PlaybackAccounting.title("AntennaPod","Episode","","Host"));
 }
 @Test public void audioHistoryRequiresBothDeviceLocalAcknowledgements() throws Exception {
  org.junit.Assume.assumeFalse(ProviderConsent.legacyProfile());
  java.util.Map<String,Object> values=new java.util.HashMap<>();
  android.content.SharedPreferences prefs=(android.content.SharedPreferences)java.lang.reflect.Proxy.newProxyInstance(
    android.content.SharedPreferences.class.getClassLoader(),
    new Class<?>[]{android.content.SharedPreferences.class},
    (proxy,method,args)->{
      if("getBoolean".equals(method.getName())||"getInt".equals(method.getName()))
        return values.getOrDefault((String)args[0],args[1]);
      throw new UnsupportedOperationException(method.getName());
    });
  for(String[] source:new String[][]{
    {"Spotify","monitor_spotify","spotify_history_enabled"},
    {"AntennaPod","monitor_antennapod","antennapod_history_enabled"},
    {"Smart AudioBook Player","monitor_audiobook","audiobook_history_enabled"}
  }){
    values.clear();
    org.json.JSONObject state=new org.json.JSONObject().put("app",source[0]);
    values.put(source[1],true);values.put(source[2],true);
    assertFalse(ProviderConsent.enabled(prefs,source[1],false));
    assertFalse(ProviderConsent.historyAllowed(prefs,state));
    values.put(ProviderConsent.revisionKey(source[1]),ProviderConsent.revision());
    assertTrue(ProviderConsent.enabled(prefs,source[1],false));
    assertFalse(ProviderConsent.historyAllowed(prefs,state));
    values.put(ProviderConsent.revisionKey(source[2]),ProviderConsent.revision());
    assertTrue(ProviderConsent.historyAllowed(prefs,state));
    values.put(source[1],false);
    assertFalse(ProviderConsent.historyAllowed(prefs,state));
  }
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
