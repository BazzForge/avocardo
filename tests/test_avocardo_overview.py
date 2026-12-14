"""Read model tests with real temporary SQLite storage, independent of HA."""
import hashlib
import json
import importlib.util
from datetime import date, datetime, timezone
from pathlib import Path
import sqlite3
import tempfile
import unittest
from types import SimpleNamespace
from zoneinfo import ZoneInfo

spec = importlib.util.spec_from_file_location("overview", Path(__file__).resolve().parents[1] /
    "custom_components/avocardo_history/overview.py")
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class Overview(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.path = Path(self.tmp.name) / "history.sqlite"
        self.history = SimpleNamespace(path=self.path, zone=ZoneInfo("America/Los_Angeles"),
                                       retention=30, titles=False)
        self.now = datetime(2026, 4, 2, 1, tzinfo=timezone.utc)  # April 1 in the household.
        with sqlite3.connect(self.path) as db:
            db.executescript("""
                CREATE TABLE daily(day, app, device, kind, media_key, title, seconds, last_seen, session);
                CREATE TABLE media_genres(media_key, labels);
                INSERT INTO media_genres VALUES ('a', '["Drama","Comedy"]');
                INSERT INTO daily VALUES
                    ('2026-04-01','Plex','sensor.tv','film','a','private title',120,100,'s1'),
                    ('2026-04-01','Spotify','sensor.phone','music','b','track',30,110,'s2'),
                    ('2026-03-31','Plex','sensor.tv','film','a','private title',60,90,'s1'),
                    ('2026-01-01','Plex','sensor.tv','film','a','expired',90,0,'s3');
            """)

    def test_smarttube_video_identity_preserves_legacy_and_separates_same_titles(self):
        import sys
        root = Path(__file__).resolve().parents[1] / "custom_components/avocardo_history"
        spec = importlib.util.spec_from_file_location("avocardo_video_identity_test", root / "history.py")
        core = importlib.util.module_from_spec(spec)
        sys.modules[spec.name] = core
        spec.loader.exec_module(core)
        now = datetime.now(timezone.utc).timestamp()
        attrs = dict(schema_version=2, session_count=1, app="SmartTube", title="OK",
                     artist="Creator", content_type="video", captured_at_ms=now*1000,
                     position_ms=1000, speed=1, metadata_source="Android media session")
        secret = b"test-secret"
        def sample(**extra):
            return core.sample("sensor.tv","playing",dict(attrs,**extra),now,secret)
        legacy = sample()
        first = sample(history_video_id="AbCdEf123_-")
        second = sample(history_video_id="ZyXwVu987_-")
        self.assertNotEqual(first.key,second.key)
        self.assertNotEqual(first.key,legacy.key)
        self.assertEqual(first.key,sample(history_video_id="AbCdEf123_-",title="A better title").key)
        self.assertEqual(sample(history_video_id="invalid").key,legacy.key)
        self.assertEqual(first.title,"OK — Creator")
        self.assertEqual(legacy.title,"OK")
        store = core.History(Path(self.tmp.name)/"video-id.sqlite","Europe/London",30,True)
        store.initialize()
        for offset,video_id,pos in [(0,"AbCdEf123_-",0),(10,"AbCdEf123_-",10000),
                                    (20,"ZyXwVu987_-",0),(30,"ZyXwVu987_-",10000)]:
            point=dict(attrs, history_video_id=video_id,captured_at_ms=(now-30+offset)*1000,position_ms=pos)
            store.observe("sensor.tv","playing",point,now-30+offset)
        result=module.overview(store,{"period":"all"})
        self.assertEqual(result["seconds"],20)
        self.assertEqual(result["insights"]["viewing_stats"]["videos"],2)
        self.assertEqual(len(result["recent"]),2)

    def test_full_range_viewing_stats_and_consent(self):
        self.history.titles = True
        with sqlite3.connect(self.path) as db:
            db.executemany("INSERT INTO daily VALUES (?,?,?,?,?,?,?,?,?)", [
                ("2026-04-01","Plex","sensor.tv","film","a","private title",100,600,"s4"),
                ("2026-04-01","Plex","sensor.tv","episode","e1","Show — One",60,700,"s5"),
                ("2026-04-01","Plex","sensor.tv","episode","e2","Show — Two",60,800,"s6"),
                ("2026-04-01","SmartTube","sensor.phone","video","v1","Video",30,900,"s7")])
        result = module.overview(self.history, {"period":"week"}, self.now)
        stats = result["insights"]["viewing_stats"]
        self.assertEqual((stats["films"],stats["episodes"],stats["videos"]),(1,2,1))
        self.assertEqual(stats["video_seconds"],430)
        self.assertEqual(stats["video_sessions"],4)
        self.assertTrue(stats["series_partial"])
        self.assertFalse(stats["titles_partial"])
        self.assertEqual(result["seconds"],460)
        self.assertEqual(module.overview(self.history, {"period":"week","type":"film"}, self.now)["insights"]["viewing_stats"]["episodes"],0)
        self.history.titles = False
        hidden = module.overview(self.history, {"period":"week"}, self.now)["insights"]["viewing_stats"]
        self.assertEqual(hidden["films"],0)
        self.assertTrue(hidden["titles_partial"])
        self.assertEqual(hidden["video_seconds"],430)

    def test_audio_types_separate_from_video_hours(self):
        self.history.titles = True
        with sqlite3.connect(self.path) as db:
            db.executemany("INSERT INTO daily VALUES (?,?,?,?,?,?,?,?,?)", [
                ("2026-04-01","AntennaPod","sensor.phone","podcast","p","Episode",60,500,"s4"),
                ("2026-04-01","Smart AudioBook Player","sensor.phone","audiobook","b1","Book",120,700,"s5")])
        result = module.overview(self.history, {"period":"week"}, self.now)
        self.assertEqual(result["breakdowns"]["type"]["podcast"],60)
        self.assertEqual(result["breakdowns"]["type"]["audiobook"],120)
        self.assertEqual(result["insights"]["viewing_stats"]["video_seconds"],180)
        self.assertEqual(result["video_hours"]["unknown_seconds"],180)

    def test_hourly_history_legacy_and_filters(self):
        result = module.overview(self.history, {"period":"week"}, self.now)
        self.assertEqual(result["video_hours"]["unknown_seconds"],180)
        self.assertEqual(sum(result["video_hours"]["seconds"]),0)
        with sqlite3.connect(self.path) as db:
            db.execute("CREATE TABLE video_hourly(day,device,app,media_key,session,kind,zone,hour,seconds)")
            db.executemany("INSERT INTO video_hourly VALUES (?,?,?,?,?,?,?,?,?)",[
                ("2026-04-01","sensor.tv","Plex","a","s1","film","America/Los_Angeles",16,60),
                ("2026-04-01","sensor.tv","Plex","a","s1","film","Europe/London",20,40),
                ("2026-04-01","sensor.phone","Spotify","b","s2","music","America/Los_Angeles",10,30)])
        result = module.overview(self.history, {"period":"week"}, self.now)
        self.assertEqual(result["video_hours"]["seconds"][16],60)
        self.assertEqual(result["video_hours"]["unknown_seconds"],120)
        self.assertEqual(result["video_hours"]["days"],3)
        self.assertEqual(module.overview(self.history, {"period":"week","genre":"Drama"}, self.now)["video_hours"],result["video_hours"])
        self.assertEqual(module.overview(self.history, {"period":"week","type":"music"}, self.now)["video_hours"]["unknown_seconds"],0)

    def test_hourly_exact_credit_and_dst(self):
        import sys
        core_path = Path(__file__).resolve().parents[1] / "custom_components/avocardo_history/history.py"
        core_spec = importlib.util.spec_from_file_location("avocardo_hourly_accounting", core_path)
        core = importlib.util.module_from_spec(core_spec)
        sys.modules[core_spec.name] = core
        core_spec.loader.exec_module(core)
        zone=ZoneInfo("Europe/London")
        for iso,before,after in [("2026-03-29T01:00:00+00:00",0,2),("2026-10-25T01:00:00+00:00",1,1),("2026-12-11T16:00:00+00:00",15,16)]:
            boundary=datetime.fromisoformat(iso).timestamp()
            parts=list(core.split_hours(boundary-4,boundary+6,zone))
            self.assertAlmostEqual(sum(p[2] for p in parts),10)
            if before==after:self.assertEqual([(p[1],p[2]) for p in parts],[(before,10)])
            else:self.assertEqual([(p[1],p[2]) for p in parts],[(before,4),(after,6)])
        store=core.History(Path(self.tmp.name)/"hourly.sqlite","Europe/London",30,False)
        store.initialize()
        now=datetime.now(timezone.utc).timestamp()
        for app,kind in [("Plex","film"),("Spotify","music"),("SmartTube","video")]:
            for offset in (0,10):
                attrs=dict(schema_version=2,session_count=1,app=app,title="Fixture",content_type=kind,captured_at_ms=(now-20+offset)*1000,position_ms=offset*1000,speed=1)
                store.observe("sensor."+app.lower(),"playing",attrs,now-20+offset)
        report=module.overview(store,{"period":"all"})
        self.assertEqual(report["seconds"],30)
        self.assertAlmostEqual(sum(report["video_hours"]["seconds"]),20,places=3)
        self.assertEqual(report["video_hours"]["unknown_seconds"],0)
        with store.connect() as db:
            self.assertEqual(db.execute("SELECT COUNT(*) FROM video_hourly WHERE kind='music'").fetchone()[0],0)
            store.prune(db,now+31*86400)
            self.assertEqual(db.execute("SELECT COUNT(*) FROM video_hourly").fetchone()[0],0)

    def test_combined_filters_and_title_consent(self):
        query = dict(period="week", provider="Plex", device="sensor.tv", type="film", genre="Drama")
        result = module.overview(self.history, query, self.now)
        self.assertEqual(result["seconds"], 180)
        self.assertEqual(result["daily"]["2026-04-01"], 120)
        self.assertEqual(result["breakdowns"]["genre"], {"Comedy": 180, "Drama": 180})
        self.assertEqual(len(result["recent"]), 1)
        self.assertIsNone(result["recent"][0]["title"])
        self.history.titles = True
        self.assertEqual(module.overview(self.history, query, self.now)["recent"][0]["title"], "private title")

    def test_recent_metadata_eviction_preserves_playback(self):
        import sys
        core_path = Path(__file__).resolve().parents[1] / "custom_components/avocardo_history/history.py"
        core_spec = importlib.util.spec_from_file_location("avocardo_test_accounting", core_path)
        core = importlib.util.module_from_spec(core_spec)
        sys.modules[core_spec.name] = core
        core_spec.loader.exec_module(core)
        store = core.History(Path(self.tmp.name)/"details.sqlite", "Europe/London", 30, True)
        store.initialize()
        now = datetime.now(timezone.utc).timestamp()
        for i in range(22):
            for offset in (0, 10):
                stamp = now - 800 + i*30 + offset
                attrs = dict(schema_version=2, session_count=1, app="Plex", title=f"Film {i}",
                             content_type="film", captured_at_ms=stamp*1000, position_ms=offset*1000,
                             speed=1, metadata_source="TMDB", metadata_status="matched",
                             synopsis=f"Story {i}", poster_url="https://image.tmdb.org/t/p/w500/poster.jpg")
                store.observe("sensor.tv", "playing", attrs, stamp)
        with store.connect() as db:
            self.assertEqual(db.execute("SELECT COUNT(*) FROM recent_details").fetchone()[0], 20)
            self.assertEqual(db.execute("SELECT SUM(seconds) FROM daily").fetchone()[0], 220)
            stored = [json.loads(row[0]) for row in db.execute("SELECT details FROM recent_details")]
            self.assertNotIn("Story 0", [x["synopsis"] for x in stored])
            self.assertNotIn("Story 1", [x["synopsis"] for x in stored])
            self.assertTrue(all(x["poster_url"].startswith("https://image.tmdb.org/") for x in stored))
        # New activities without enriched metadata also evict old metadata.
        for i in range(22,42):
            for offset in (0,10):
                stamp = now + (i-22)*30 + offset
                attrs = dict(schema_version=2,session_count=1,app="Plex",title=f"Unenriched {i}",
                             content_type="film",captured_at_ms=stamp*1000,position_ms=offset*1000,speed=1)
                store.observe("sensor.tv","playing",attrs,stamp)
        with store.connect() as db:
            self.assertEqual(db.execute("SELECT COUNT(*) FROM recent_details").fetchone()[0],0)
            self.assertEqual(db.execute("SELECT SUM(seconds) FROM daily").fetchone()[0],420)
        store = core.History(store.path, "Europe/London", 30, False)
        store.initialize()
        with store.connect() as db:
            self.assertEqual(db.execute("SELECT COUNT(*) FROM recent_details").fetchone()[0], 0)
            self.assertEqual(db.execute("SELECT SUM(seconds) FROM daily").fetchone()[0], 420)

    def test_recent_details_are_consent_scoped_and_match_media(self):
        with sqlite3.connect(self.path) as db:
            db.execute("CREATE TABLE recent_details (media_key TEXT PRIMARY KEY, details TEXT, last_seen REAL)")
            db.execute("INSERT INTO recent_details VALUES (?,?,?)", ("a", '{"synopsis":"Matched story","source":"TMDB"}', 100))
        result = module.overview(self.history, {"period":"week"}, self.now)
        self.assertTrue(all("details" not in item for item in result["recent"]))
        self.history.titles = True
        result = module.overview(self.history, {"period":"week"}, self.now)
        self.assertNotIn("details", result["recent"][0])
        self.assertEqual(result["recent"][1]["details"]["synopsis"], "Matched story")
        self.assertTrue(all("_key" not in item for item in result["recent"]))

    def test_device_alias_combines_history_without_rewriting_identity(self):
        self.history.aliases = {"sensor.new_tv":"sensor.tv"}
        with sqlite3.connect(self.path) as db:
            db.execute("INSERT INTO daily VALUES (?,?,?,?,?,?,?,?,?)",("2026-04-01","Plex","sensor.new_tv","film","a","new",40,120,"s1"))
            db.execute("CREATE TABLE journal_devices (device TEXT PRIMARY KEY, entity TEXT, boundary_ms INTEGER, end_ms INTEGER)")
            db.execute("INSERT INTO journal_devices VALUES (?,?,?,?)",("ac_"+"a"*16,"sensor.new_tv",1000,5000))
        before = self.path.read_bytes()
        result = module.overview(self.history, {"period":"all"}, self.now, "ac_"+"a"*16)
        self.assertEqual(result["seconds"],250)
        self.assertEqual(result["breakdowns"]["device"],{"sensor.tv":220,"sensor.phone":30})
        self.assertEqual(result["options"]["device"],["sensor.phone","sensor.tv"])
        self.assertEqual(result["journal_snapshot"]["entity"],"sensor.new_tv")
        self.assertEqual(result["journal_snapshot"]["display_entity"],"sensor.tv")
        for entity in ("sensor.tv","sensor.new_tv"):
            filtered = module.overview(self.history, {"period":"all","device":entity}, self.now)
            self.assertEqual(filtered["seconds"],220)
            self.assertEqual(len(filtered["recent"]),2)
            self.assertTrue(all(x["device"]=="sensor.tv" for x in filtered["recent"]))
        self.assertEqual(self.path.read_bytes(),before)

    def test_separate_film_tv_genres_and_unknown(self):
        with sqlite3.connect(self.path) as db:
            db.execute("INSERT INTO media_genres VALUES ('tv','[\"Crime\"]')")
            db.executemany("INSERT INTO daily VALUES (?,?,?,?,?,?,?,?,?)", [
                ("2026-04-01","Plex","sensor.tv","episode","tv","episode",90,110,"s4"),
                ("2026-04-01","Plex","sensor.phone","episode","missing","other",40,110,"s5"),
                ("2026-04-01","Plex","sensor.tv","film","missing","film",25,110,"s6"),
            ])
        result = module.overview(self.history, {"period":"week"}, self.now)
        self.assertEqual(result["seconds"],365)
        self.assertEqual(result["breakdowns"]["film_genres"], {"Comedy":180,"Drama":180})
        self.assertEqual(result["breakdowns"]["tv_genres"], {"Crime":90})
        self.assertEqual(result["unclassified"], {"film":25,"episode":40})
        filtered = module.overview(self.history, {"period":"week","device":"sensor.phone"}, self.now)
        self.assertEqual(filtered["seconds"],70)
        self.assertEqual(filtered["breakdowns"]["film_genres"], {})
        self.assertEqual(filtered["breakdowns"]["tv_genres"], {})
        self.assertEqual(filtered["unclassified"], {"film":0,"episode":40})

    def test_mqtt_snapshot_watermark_is_requester_scoped(self):
        first = "ac_" + "a"*16
        second = "ac_" + "b"*16
        with sqlite3.connect(self.path) as db:
            db.execute("CREATE TABLE journal_devices (device TEXT PRIMARY KEY, entity TEXT, boundary_ms INTEGER, end_ms INTEGER)")
            db.executemany("INSERT INTO journal_devices VALUES (?,?,?,?)", [
                (first,"sensor.tv",1000,5000),
                (second,"sensor.phone",2000,9000),
            ])
        result = module.overview(self.history, {"period":"all"}, self.now, first)
        self.assertEqual(result["seconds"],210)
        self.assertEqual(result["journal_snapshot"], {"entity":"sensor.tv","boundary_ms":1000,"end_ms":5000})
        self.assertNotIn("journal_snapshot",module.overview(self.history, {"period":"all"}, self.now))
        self.assertIsNone(module.overview(self.history, {"period":"all"}, self.now, "ac_"+"c"*16)["journal_snapshot"])
        with self.assertRaises(ValueError):
            module.overview(self.history, {"period":"all"}, self.now, "../bad")

    def test_requester_enrollment_proof_does_not_expose_secret(self):
        first, second = "ac_"+"a"*16, "ac_"+"b"*16
        token = "d"*32
        with sqlite3.connect(self.path) as db:
            db.execute("CREATE TABLE journal_devices(device TEXT, entity TEXT, boundary_ms INTEGER, end_ms INTEGER)")
            db.execute("CREATE TABLE journal_enrollment(device TEXT, token TEXT)")
            db.executemany("INSERT INTO journal_devices VALUES (?,?,?,?)",[(first,"sensor.tv",100,200),(second,"sensor.phone",300,400)])
            db.executemany("INSERT INTO journal_enrollment VALUES (?,?)",[(first,token),(second,"e"*32)])
        result = module.overview(self.history, {"period":"week"}, self.now, first)
        self.assertEqual(result["journal_snapshot"]["enrollment_sha256"],hashlib.sha256(token.encode()).hexdigest())
        self.assertNotIn(token,json.dumps(result))
        self.assertNotIn("enrollment_sha256",json.dumps(module.overview(self.history, {"period":"week"}, self.now)))
        self.assertNotEqual(module.overview(self.history, {"period":"week"}, self.now, second)["journal_snapshot"]["enrollment_sha256"],result["journal_snapshot"]["enrollment_sha256"])

    def test_retention_unknown_genre_and_read_only(self):
        original = self.path.read_bytes()
        self.assertEqual(module.overview(self.history, {"period": "all"}, self.now)["seconds"], 210)
        self.assertEqual(module.overview(self.history, {"genre": "Unknown"}, self.now)["seconds"], 30)
        self.assertEqual(self.path.read_bytes(), original)

    def test_ranges_and_bad_inputs(self):
        today = date(2026, 4, 1)
        for period in module.PERIODS[:-1]:
            self.assertLessEqual(*module.date_range(today, 30, period))
        query = dict(period="custom", start="2026-03-31", end="2026-03-31")
        self.assertEqual(module.overview(self.history, query, self.now)["seconds"], 60)
        for invalid in (dict(period="custom", start="20260401", end="2026-04-01"),
                        dict(period="custom", start="2026-04-02", end="2026-04-02"),
                        dict(period="today", end="2026-03-31"), {"sql": "DROP"},
                        {"provider": "Plex\n"}):
            with self.assertRaises(ValueError):
                module.overview(self.history, invalid, self.now)
        self.assertEqual(module.overview(self.history, {"provider": "' OR 1=1"}, self.now)["seconds"], 0)

    def test_scoped_credentials(self):
        token = "01" * 32
        digest = hashlib.sha256(token.encode()).hexdigest()
        self.assertTrue(module.token_matches(digest, token))
        for invalid in (digest, token + "x", "", None):
            self.assertFalse(module.token_matches(digest, invalid))
        self.assertFalse(module.token_matches("", token))

    def test_real_journal_commit_during_overview_uses_one_snapshot(self):
        # Deterministically commit an actual journal interval after the read
        # transaction has seen its watermark, before it scans playback rows.
        import sys
        from unittest.mock import patch
        root = Path(__file__).resolve().parents[1] / "custom_components/avocardo_history"
        def load(name, filename):
            spec = importlib.util.spec_from_file_location(name, root / filename)
            obj = importlib.util.module_from_spec(spec)
            sys.modules[name] = obj
            spec.loader.exec_module(obj)
            return obj
        core = load("avocardo_atomic_accounting", "history.py")
        receiver = load("avocardo_atomic_receiver", "journal_receiver.py")
        store = core.History(Path(self.tmp.name)/"atomic.sqlite", "UTC", 30, True)
        store.initialize()
        with store.connect() as db:
            self.assertEqual(db.execute("PRAGMA journal_mode=WAL").fetchone()[0], "wal")
        now = int(datetime.now(timezone.utc).timestamp()*1000)
        start = now-30000
        device, entity = "ac_"+"a"*16, "sensor.fixture"
        server = receiver.JournalReceiver(store,core)
        enrollment = server.hello(device,"b"*32,{device:entity},{entity},start)["enrollment"]
        def record(offset, identity):
            a = dict(app="Plex",title="Synthetic film",content_type="film",state="playing",
                     captured_at_ms=start+offset,position_ms=offset,speed=1,genre="Drama")
            b = dict(a,captured_at_ms=start+offset+10000,position_ms=offset+10000)
            return json.dumps(dict(v=1,id=identity*32,before=a,after=b,elapsed_ms=10000)).encode()
        def accept(raw):
            return server.accept(device,raw,{entity},now,enrollment,{device:entity})
        first, second = record(0,"c"),record(10000,"d")
        accept(first)
        real_connect = sqlite3.connect
        committed = []
        class Interleaved:
            def __init__(self,*args,**kwargs): self.conn=real_connect(*args,**kwargs)
            def __getattr__(self,name): return getattr(self.conn,name)
            def execute(self,sql,*args):
                cursor=self.conn.execute(sql,*args)
                if sql.startswith("SELECT entity,boundary_ms,end_ms FROM journal_devices") and not committed:
                    committed.append(accept(second))
                return cursor
        instant = datetime.fromtimestamp(now/1000,timezone.utc)
        with patch.object(module,"sqlite3",SimpleNamespace(connect=Interleaved)):
            old = module.overview(store,{"period":"all"},instant,device)
        self.assertEqual(len(committed),1)
        self.assertAlmostEqual(old["seconds"],10,places=3)
        self.assertEqual(old["journal_snapshot"]["end_ms"],start+10000)
        latest = module.overview(store,{"period":"all"},instant,device)
        self.assertAlmostEqual(latest["seconds"],20,places=3)
        self.assertEqual(latest["journal_snapshot"]["end_ms"],start+20000)
        self.assertEqual(len(latest["recent"]),1)
        self.assertAlmostEqual(latest["recent"][0]["seconds"],20,places=3)
        self.assertEqual(committed[0],accept(second))
        self.assertEqual(module.overview(store,{"period":"all"},instant,device)["seconds"],latest["seconds"])
        self.assertNotIn(enrollment,json.dumps(latest))
        # A journal-owned device can attach matching artwork without crediting again.
        stamp=now/1000
        attrs=dict(schema_version=2,session_count=1,app="Plex",title="Synthetic film",
                   content_type="film",captured_at_ms=now,position_ms=20000,speed=1,
                   metadata_status="matched",metadata_source="TMDB",synopsis="Synthetic synopsis",
                   poster_url="https://image.tmdb.org/t/p/w500/fixture.jpg")
        store.remember_details(entity,"playing",dict(attrs,title="Unplayed fixture"),stamp)
        with store.connect() as db:
            self.assertEqual(db.execute("SELECT COUNT(*) FROM recent_details").fetchone()[0],0)
        store.remember_details(entity,"playing",attrs,stamp)
        enriched=module.overview(store,{"period":"all"},instant,device)
        self.assertEqual(enriched["seconds"],latest["seconds"])
        self.assertTrue(all(row["details"]["synopsis"]=="Synthetic synopsis" for row in enriched["recent"]))
        store.titles=False
        hidden=module.overview(store,{"period":"all"},instant,device)
        self.assertEqual(hidden["seconds"],latest["seconds"])
        self.assertTrue(all(row["title"] is None and "details" not in row for row in hidden["recent"]))

    def test_journal_display_sessions_preserve_details_and_receipts(self):
        import sys
        root = Path(__file__).resolve().parents[1] / "custom_components/avocardo_history"
        def load(name,filename):
            spec=importlib.util.spec_from_file_location(name,root/filename)
            obj=importlib.util.module_from_spec(spec)
            sys.modules[name]=obj
            spec.loader.exec_module(obj)
            return obj
        core=load("avocardo_group_accounting","history.py")
        receiver=load("avocardo_group_receiver","journal_receiver.py")
        store=core.History(Path(self.tmp.name)/"groups.sqlite","UTC",30,True)
        store.initialize()
        now=int(datetime.now(timezone.utc).timestamp()*1000)
        start=now-600000
        device,entity="ac_"+"a"*16,"sensor.fixture"
        approved,selected={device:entity},{entity}
        server=receiver.JournalReceiver(store,core)
        enrollment=server.hello(device,"b"*32,approved,selected,start)["enrollment"]
        def upload(index,offset,title,pos,kind="film"):
            a=dict(app="Plex",title=title,content_type=kind,state="playing",
                   captured_at_ms=start+offset,position_ms=pos,speed=1,genre="Drama")
            b=dict(a,captured_at_ms=start+offset+10000,position_ms=pos+10000)
            raw=json.dumps(dict(v=1,id=f"{index:032x}",before=a,after=b,elapsed_ms=10000)).encode()
            ack=server.accept(device,raw,selected,now,enrollment,approved)
            return raw,ack
        def enrich(title,offset):
            stamp=start+offset
            attrs=dict(schema_version=2,session_count=1,app="Plex",title=title,content_type="film",
                       captured_at_ms=stamp,position_ms=10000,speed=1,metadata_status="matched",
                       metadata_source="TMDB",synopsis="Story "+title)
            store.remember_details(entity,"playing",attrs,stamp/1000)
        upload(1,0,"Earlier film",0)
        enrich("Earlier film",10000)
        for i in range(25):
            if i==12:server=receiver.JournalReceiver(store,core)
            raw,ack=upload(i+2,(i+1)*10000,"Long film",i*10000)
            if i==24:self.assertEqual(server.accept(device,raw,selected,now,enrollment,approved),ack)
        instant=datetime.fromtimestamp(now/1000,timezone.utc)
        result=module.overview(store,{"period":"all"},instant,device)
        self.assertAlmostEqual(result["seconds"],260,places=3)
        self.assertEqual(len(result["recent"]),2)
        self.assertAlmostEqual(result["recent"][0]["seconds"],250,places=3)
        self.assertEqual(result["recent"][1]["details"]["synopsis"],"Story Earlier film")
        # Consecutive same-media display sessions may regroup after interruption;
        # intervening content still splits the activity. Ledger receipts stay separate.
        upload(27,260000,"Long film",999000)
        upload(28,280000,"Long film",1009000)
        upload(29,290000,"Different film",0)
        upload(30,300000,"Long film",1019000)
        result=module.overview(store,{"period":"all"},instant,device)
        self.assertAlmostEqual(result["seconds"],300,places=3)
        self.assertEqual(len(result["recent"]),4)
        self.assertAlmostEqual(sum(item["seconds"] for item in result["recent"]),300,places=3)
        with store.connect() as db:
            self.assertEqual(db.execute("SELECT COUNT(*) FROM journal_receipts").fetchone()[0],30)
            self.assertAlmostEqual(db.execute("SELECT SUM(seconds) FROM daily").fetchone()[0],300,places=3)
        # Twenty genuinely new activities remove the old extra metadata,
        # without removing any retained playback credit.
        for i in range(20):upload(31+i,310000+i*10000,f"New film {i}",0)
        with store.connect() as db:
            self.assertEqual(db.execute("SELECT COUNT(*) FROM recent_details").fetchone()[0],0)
            self.assertAlmostEqual(db.execute("SELECT SUM(seconds) FROM daily").fetchone()[0],500,places=3)

    def test_journal_sustained_upload_restart_and_atomic_rollback(self):
        import sys
        from datetime import timedelta
        from time import perf_counter
        root=Path(__file__).resolve().parents[1]/"custom_components/avocardo_history"
        def load(name,filename):
            spec=importlib.util.spec_from_file_location(name,root/filename)
            obj=importlib.util.module_from_spec(spec)
            sys.modules[name]=obj
            spec.loader.exec_module(obj)
            return obj
        core=load("avocardo_endurance_accounting","history.py")
        receiver=load("avocardo_endurance_receiver","journal_receiver.py")
        store=core.History(Path(self.tmp.name)/"endurance.sqlite","Europe/London",30,True)
        store.initialize()
        now=datetime.now(timezone.utc)
        # Fixed midnight within retained history, independent of runner time zone.
        midnight=(now.astimezone(store.zone)-timedelta(days=1)).replace(hour=0,minute=0,second=0,microsecond=0)
        start=int(midnight.timestamp()*1000)-1800000
        now_ms=int(now.timestamp()*1000)
        device="ac_"+"a"*16
        entity="sensor.fixture"
        approved,selected={device:entity},{entity}
        server=receiver.JournalReceiver(store,core)
        enrollment=server.hello(device,"b"*32,approved,selected,start)["enrollment"]
        def payload(i):
            a=dict(app="Plex",title="Synthetic endurance film",content_type="film",
                   state="playing",captured_at_ms=start+i*3000,position_ms=i*3000,speed=1,genre="Drama")
            b=dict(a,captured_at_ms=start+(i+1)*3000,position_ms=(i+1)*3000)
            return json.dumps(dict(v=1,id=f"{i+1:032x}",before=a,after=b,elapsed_ms=3000)).encode()
        def accept(raw):
            return server.accept(device,raw,selected,now_ms,enrollment,approved)
        def snapshot():
            with store.connect() as db:
                return (db.execute("SELECT * FROM daily ORDER BY day,session").fetchall(),
                        db.execute("SELECT * FROM journal_activity").fetchall(),
                        db.execute("SELECT * FROM journal_devices").fetchall(),
                        db.execute("SELECT COUNT(*) FROM journal_receipts").fetchone()[0])
        clock=perf_counter()
        for i in range(1200):
            if i%200==0:server=receiver.JournalReceiver(store,core)
            raw=payload(i)
            if i==600:
                # A receipt failure occurs after the daily/session writes;
                # all those writes must roll back before the sender can retry.
                before=snapshot()
                with store.connect() as db:
                    db.execute("CREATE TRIGGER fixture_fail BEFORE INSERT ON journal_receipts BEGIN SELECT RAISE(ABORT,'fixture rollback'); END")
                with self.assertRaises(sqlite3.IntegrityError):accept(raw)
                self.assertEqual(snapshot(),before)
                with store.connect() as db:db.execute("DROP TRIGGER fixture_fail")
            ack=accept(raw)
            if i%20==0:self.assertEqual(accept(raw),ack)
        elapsed=perf_counter()-clock
        rows,sessions,watermarks,receipts=snapshot()
        self.assertEqual(receipts,1200)
        self.assertEqual(len(rows),2)
        self.assertEqual(len(sessions),1)
        self.assertEqual(rows[0][5],rows[1][5])
        self.assertAlmostEqual(rows[0][7],1800,places=3)
        self.assertAlmostEqual(rows[1][7],1800,places=3)
        result=module.overview(store,{"period":"all"},now,device)
        self.assertEqual(len(result["recent"]),1)
        self.assertAlmostEqual(result["seconds"],3600,places=3)
        self.assertEqual(result["journal_snapshot"]["end_ms"],start+3600000)
        print(f"PASS 1200 sustained journal intervals, 60 duplicate receipts, 6 receiver restarts and atomic rollback in {elapsed:.3f}s; 3600 credited seconds, 2 daily rows")
