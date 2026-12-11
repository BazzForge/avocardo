"""Run: python3 -m unittest discover -s tests -p test_viewmetry_history.py"""
import importlib.util
import pathlib
import sys
import tempfile
import unittest
from datetime import datetime, timezone
from zoneinfo import ZoneInfo
path = pathlib.Path(__file__).resolve().parents[1] / "custom_components/viewmetry_history/history.py"
spec = importlib.util.spec_from_file_location("viewmetry_history_core",path)
mod = importlib.util.module_from_spec(spec)
sys.modules[spec.name] = mod
spec.loader.exec_module(mod)

class Tests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.path = pathlib.Path(self.tmp.name)/"history.sqlite"
        self.h = mod.History(self.path,"Europe/London",365,False)
        self.h.initialize()
        self.now = datetime.now(timezone.utc).replace(hour=12,minute=0,second=0,microsecond=0).timestamp()
    def tearDown(self): self.tmp.cleanup()
    def put(self,dt,position,state="playing",device="sensor.test",**extra):
        ts = self.now+dt
        data = dict(schema_version=2,session_count=1,app="Plex",title="Fictional film",content_type="film",captured_at_ms=ts*1000,position_ms=position*1000,speed=1)
        data.update(extra)
        return self.h.observe(device,state,data,ts)
    def total(self): return self.h.summary(self.now+60)["year"]["seconds"]
    def test_confirmed_intervals_and_duplicate(self):
        self.assertFalse(self.put(0,0))
        self.assertTrue(self.put(10,10))
        self.assertFalse(self.put(10,10))
        self.assertTrue(self.put(20,20))
        self.assertEqual(self.total(),20)
    def test_pause_seek_gap_and_restart(self):
        self.put(0,0);self.put(10,10);self.put(20,20,"paused");self.put(30,20);self.put(40,300)
        self.put(50,310);self.put(100,360);self.put(110,370)
        self.assertEqual(self.total(),30)
        self.h = mod.History(self.path,"Europe/London",365,False);self.h.initialize()
        self.put(120,380);self.assertEqual(self.total(),30)
    def test_separate_devices(self):
        for d in ("sensor.a","sensor.b"):
            self.put(0,0,device=d);self.put(10,10,device=d)
        result=self.h.summary(self.now+60)["year"]
        self.assertEqual(result["seconds"],20);self.assertEqual(len(result["devices"]),2)
        self.assertEqual(result["types"]["film"],1)
    def test_estimated_tivimate_and_stale(self):
        self.put(0,0,app="TiviMate",tivimate_mode="vod")
        self.put(10,10,app="TiviMate",tivimate_mode="vod")
        self.put(20,20,captured_at_ms=(self.now-120)*1000)
        self.assertEqual(self.total(),0)
    def test_title_opt_in_and_scrub(self):
        self.put(0,0);self.put(10,10)
        self.assertEqual(self.h.summary(self.now+60)["recent"],[])
        self.h=mod.History(self.path,"Europe/London",365,True);self.h.initialize()
        self.put(20,20);self.put(30,30)
        self.assertEqual(self.h.summary(self.now+60)["recent"][0]["title"],"Fictional film")
        self.h=mod.History(self.path,"Europe/London",365,False);self.h.initialize()
        self.assertEqual(self.h.summary(self.now+60)["recent"],[])
        with self.h.connect() as db: self.assertEqual(db.execute("SELECT COUNT(*) FROM daily WHERE title IS NOT NULL").fetchone()[0],0)
    def test_local_midnight_split(self):
        zone=ZoneInfo("Europe/London")
        end=datetime(2026,7,2,0,0,5,tzinfo=zone).timestamp()
        self.assertEqual(list(mod.split_days(end-10,end,zone)),[("2026-07-01",5),("2026-07-02",5)])
    def test_genres_overlap_and_exclusive(self):
        self.put(0,0,genre="Horror, Thriller, horror");self.put(10,10,genre="Horror, Thriller")
        r=self.h.summary(self.now+60)["year"]
        self.assertEqual(r["seconds"],10)
        self.assertEqual(r["film_genres"],{"Horror":.0028,"Thriller":.0028})
        self.assertEqual(r["genres_exclusive"],{"Horror":.0014,"Thriller":.0014})
        self.assertEqual(r["tv_genres"],{})
    def test_late_genre_and_tv(self):
        self.put(0,0,content_type="episode");self.put(10,10,content_type="episode")
        self.assertEqual(self.h.summary(self.now+60)["year"]["unclassified_tv_hours"],.0028)
        self.put(20,20,content_type="episode",genre="Sci-Fi & Fantasy")
        r=self.h.summary(self.now+60)["year"]
        self.assertEqual(r["tv_genres"],{"Science Fiction":.0056,"Fantasy":.0056})
        self.assertEqual(r["unclassified_tv_hours"],0)
    def test_music_genre_not_film(self):
        self.put(0,0,app="Spotify",content_type="music",genre="Drama")
        self.put(10,10,app="Spotify",content_type="music",genre="Drama")
        self.assertEqual(self.h.summary(self.now+60)["year"]["genres"],{})
    def enable_titles(self):
        self.h=mod.History(self.path,"Europe/London",365,True);self.h.initialize()
    def test_youtube_ad_break_merges_recent_not_total(self):
        self.enable_titles()
        self.put(0,0,app="YouTube",content_type="video")
        self.put(10,10,app="YouTube",content_type="video")
        self.put(20,10,state="paused",app="YouTube",content_type="video")
        self.put(80,10,app="YouTube",content_type="video")
        self.put(90,20,app="YouTube",content_type="video")
        recent=self.h.summary(self.now+100)["recent"]
        self.assertEqual(len(recent),1)
        self.assertEqual(recent[0]["minutes"],.3)
        self.assertEqual(self.total(),20)
    def test_external_youtube_data_excluded_from_new_history(self):
        for app, source, artwork in (("YouTube","YouTube Data API","Android media session"),("SmartTube","Android media session","YouTube thumbnail")):
            self.put(0,0,app=app,content_type="video",metadata_source=source,artwork_source=artwork)
            self.put(10,10,app=app,content_type="video",metadata_source=source,artwork_source=artwork)
        self.assertEqual(self.total(),0)
    def test_local_video_after_legacy_observation_counts_only_local_intervals(self):
        for index,app in enumerate(("YouTube","SmartTube")):
            device=f"sensor.local_{index}"
            self.put(0,0,app=app,device=device,metadata_source="YouTube Data API")
            self.put(10,10,app=app,device=device,metadata_source="Android media session",artwork_source="Android media session")
            self.put(20,20,app=app,device=device,metadata_source="Android media session",artwork_source="Android media session")
        self.assertEqual(self.total(),20)
    def test_smarttube_long_break_and_different_video(self):
        self.enable_titles()
        for start,title in ((0,"Video A"),(30,"Video B"),(60,"Video A"),(500,"Video A")):
            self.put(start,0,app="SmartTube",title=title)
            self.put(start+10,10,app="SmartTube",title=title)
            self.put(start+11,10,state="paused",app="SmartTube",title=title)
        recent=self.h.summary(self.now+600)["recent"]
        self.assertEqual(len(recent),4)
        self.assertEqual(self.total(),40)
    def test_video_devices_separate(self):
        self.enable_titles()
        for device in ("sensor.a","sensor.b"):
            self.put(0,0,app="YouTube",device=device)
            self.put(10,10,app="YouTube",device=device)
        self.assertEqual(len(self.h.summary(self.now+60)["recent"]),2)
    def test_plex_short_interruptions_merge(self):
        self.enable_titles()
        self.put(0,0);self.put(10,10);self.put(11,10,state="paused")
        self.put(30,10);self.put(40,20)
        self.assertEqual(len(self.h.summary(self.now+60)["recent"]),1)
        self.assertEqual(self.total(),20)
    def test_plex_long_break_and_app_change_remain_separate(self):
        self.enable_titles()
        self.put(0,0);self.put(10,10);self.put(11,10,state="paused")
        self.put(400,10);self.put(410,20)
        self.put(420,0,app="Spotify");self.put(430,10,app="Spotify")
        self.put(440,20);self.put(450,30)
        self.assertEqual(len(self.h.summary(self.now+460)["recent"]),4)
        self.assertEqual(self.total(),40)
    def test_all_supported_apps_merge_short_interruptions(self):
        self.enable_titles()
        for app in set(mod.APPS.values()):
            self.put(0,0,device=app,app=app);self.put(10,10,device=app,app=app)
            self.put(11,10,state="paused",device=app,app=app)
            self.put(50,10,device=app,app=app);self.put(60,20,device=app,app=app)
        self.assertEqual(len(self.h.summary(self.now+70)["recent"]),len(set(mod.APPS.values())))
        self.assertEqual(self.total(),20*len(set(mod.APPS.values())))
    def test_no_backfill(self):
        self.put(0,0);self.assertEqual(self.total(),0)

if __name__=="__main__": unittest.main()
