"""Conservative, local playback accounting. No Home Assistant imports."""
from __future__ import annotations
from dataclasses import dataclass
from datetime import datetime, timedelta, time, timezone
from zoneinfo import ZoneInfo
from contextlib import contextmanager
import hashlib
import hmac
import math
import json
import re
import os
import sqlite3
import uuid

MAX_GAP = 35
MAX_AGE = 45
SESSION_RESUME_WINDOW = 300
RECENT_LIMIT = 15
APPS = {"plex": "Plex", "smarttube": "SmartTube", "tivimate": "TiviMate",
        "spotify": "Spotify", "youtube": "YouTube", "youtube (test)": "YouTube"}
TYPES = {"film": "film", "movie": "film", "episode": "episode",
         "music": "music", "video": "video", "live_tv": "live_tv"}

def number(value):
    try:
        if isinstance(value, bool): return None
        n = float(value)
        return n if math.isfinite(n) else None
    except (TypeError, ValueError, OverflowError):
        return None

def clean(value, limit=240):
    return value.strip()[:limit] if isinstance(value, str) else ""

# Standardize common provider labels without guessing a genre from a title.
GENRES = {g.casefold(): g for g in ("Action","Adventure","Animation","Comedy","Crime","Documentary","Drama","Family","Fantasy","History","Horror","Music","Mystery","Romance","Science Fiction","Thriller","War","Western","Reality","Talk","News","Soap","Kids","Sport","Biography","Supernatural","Legal","Medical","Travel","Food")}
ALIASES = {"sci-fi": ("Science Fiction",), "science-fiction": ("Science Fiction",),
           "action & adventure": ("Action","Adventure"), "sci-fi & fantasy": ("Science Fiction","Fantasy"),
           "science fiction & fantasy": ("Science Fiction","Fantasy"), "war & politics": ("War","Politics"),
           "sports": ("Sport",), "children": ("Kids",), "reality tv": ("Reality",)}
def genres(value):
    values = value if isinstance(value,list) else re.split(r"[,;|]",clean(value,600))
    out = []
    for item in values[:20]:
        key = clean(item,80).casefold()
        for label in ALIASES.get(key,(GENRES[key],) if key in GENRES else ()):
            if label not in out: out.append(label)
    return tuple(out)

@dataclass(frozen=True)
class Sample:
    device: str
    ts: float
    app: str
    kind: str
    key: str
    title: str
    position: float
    speed: float
    genres: tuple[str, ...]

def sample(device, state, attrs, received, secret):
    if state != "playing" or (number(attrs.get("session_count")) or 0) < 1:
        return None
    if attrs.get("schema_version") != 2:
        return None
    app = APPS.get(clean(attrs.get("app")).lower())
    # Older versions could mix externally fetched data with local observations.
    if app in ("YouTube", "SmartTube") and ("youtube" in clean(attrs.get("metadata_source")).lower() or "youtube" in clean(attrs.get("artwork_source")).lower()):
        return None
    stamp = number(attrs.get("captured_at_ms"))
    pos = number(attrs.get("position_ms"))
    speed = number(attrs.get("speed"))
    if not app or stamp is None or pos is None or pos < 0 or speed is None or not .25 <= speed <= 4:
        return None
    ts = stamp / 1000
    if not -5 <= received-ts <= MAX_AGE:
        return None
    if app == "TiviMate" and (attrs.get("tivimate_mode") in ("live_tv", "vod") or attrs.get("tivimate_vod_progress_status")):
        # Overlay-derived timing and channel identity are not confirmed playback.
        return None
    title = clean(attrs.get("title"))
    if not title or title.lower() in ("unknown", "unavailable", "none"):
        return None
    series, artist = clean(attrs.get("series_name")), clean(attrs.get("artist"))
    season, episode = attrs.get("season_number"), attrs.get("episode_number")
    kind = TYPES.get(clean(attrs.get("content_type")).lower(), "other")
    if kind == "other" and app == "Spotify": kind = "music"
    if kind == "other" and app in ("YouTube", "SmartTube"): kind = "video"
    # An opaque identifier, not a plaintext title, when title retention is off.
    identity = repr((app, title.casefold(), series.casefold(), artist.casefold(), season, episode))
    key = hmac.new(secret, identity.encode(), hashlib.sha256).hexdigest()
    display = f"{series} — {title}" if series and series != title else title
    if artist and app == "Spotify": display = title + " — " + artist
    labels = genres(attrs.get("genre")) if kind in ("film","episode") else ()
    return Sample(device, ts, app, kind, key, display[:300], pos / 1000, speed, labels)

def credited(previous, current):
    if previous is None or current is None or previous.device != current.device or previous.key != current.key:
        return 0.0
    dt = current.ts-previous.ts
    advance = current.position-previous.position
    if not 0 < dt <= MAX_GAP or advance <= 0:
        return 0.0
    # Credit wall time, never skipped media time; reject obvious seeks and resets.
    expected = dt * previous.speed
    if abs(advance-expected) > max(2.5, expected*.40):
        return 0.0
    return min(dt, advance / previous.speed)

def split_days(start, end, zone):
    while start < end:
        local = datetime.fromtimestamp(start, zone)
        boundary = datetime.combine(local.date()+timedelta(days=1), time.min, zone).timestamp()
        stop = min(end, boundary)
        if stop <= start: break
        yield local.date().isoformat(), stop-start
        start = stop

def recent_playback(db):
    """Group adjacent playback fragments for display only; never credit the gap.
    Existing records lack a start timestamp, so infer the earliest possible
    contiguous start from credited seconds. Only merge consecutive matching
    media identities on the same device and app within a short interval.
    """
    rows = db.execute("""SELECT MAX(title),app,device,media_key,SUM(seconds),MAX(last_seen)
                          FROM daily WHERE title IS NOT NULL
                          GROUP BY session,device,app,media_key
                          ORDER BY MAX(last_seen) DESC LIMIT 500""").fetchall()
    grouped = []
    previous = {}
    for title, app, device, key, seconds, end in reversed(rows):
        prior = previous.get(device)
        start = end-seconds
        if (prior is not None
                and prior["app"] == app and prior["key"] == key
                and 0 <= start-prior["end"] <= SESSION_RESUME_WINDOW):
            prior["seconds"] += seconds
            prior["end"] = end
            prior["title"] = title
        else:
            prior = {"title":title,"app":app,"device":device,"key":key,"seconds":seconds,"end":end}
            grouped.append(prior)
            previous[device] = prior
    grouped.sort(key=lambda item:item["end"],reverse=True)
    return [{"title":item["title"],"app":item["app"],"device":item["device"],
             "minutes":round(item["seconds"]/60,1),
             "last_seen":datetime.fromtimestamp(item["end"],timezone.utc).isoformat()}
            for item in grouped[:RECENT_LIMIT]]

class History:
    def __init__(self, path, tz, retention, titles):
        self.path = str(path)
        self.zone = ZoneInfo(tz)
        self.retention = int(retention)
        self.titles = bool(titles)
        self.previous = {}
        self.sessions = {}
        self.secret = None

    @contextmanager
    def connect(self):
        conn = sqlite3.connect(self.path, timeout=10)
        try:
            conn.execute("PRAGMA busy_timeout=10000")
            conn.execute("PRAGMA secure_delete=ON")
            with conn:
                yield conn
        finally:
            conn.close()

    def initialize(self):
        fd = os.open(self.path, os.O_CREAT | os.O_RDWR, 0o600)
        os.close(fd)
        os.chmod(self.path, 0o600)
        with self.connect() as db:
            db.execute("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
            db.execute("""CREATE TABLE IF NOT EXISTS daily (
              day TEXT NOT NULL, device TEXT NOT NULL, app TEXT NOT NULL,
              kind TEXT NOT NULL, media_key TEXT NOT NULL, session TEXT NOT NULL,
              title TEXT, seconds REAL NOT NULL, last_seen REAL NOT NULL,
              PRIMARY KEY(day, device, app, media_key, session))""")
            db.execute("CREATE INDEX IF NOT EXISTS daily_seen ON daily(last_seen)")
            db.execute("CREATE TABLE IF NOT EXISTS media_genres (media_key TEXT PRIMARY KEY, labels TEXT NOT NULL, last_seen REAL NOT NULL)")
            db.execute("INSERT OR IGNORE INTO meta VALUES ('secret', ?)", (os.urandom(32).hex(),))
            self.secret = bytes.fromhex(db.execute("SELECT value FROM meta WHERE key='secret'").fetchone()[0])
            if not self.titles:
                db.execute("UPDATE daily SET title=NULL WHERE title IS NOT NULL")
            self.prune(db, datetime.now(timezone.utc).timestamp())

    def prune(self, db, now):
        cutoff = datetime.fromtimestamp(now, self.zone).date() - timedelta(days=self.retention-1)
        db.execute("DELETE FROM daily WHERE day < ?", (cutoff.isoformat(),))
        # Delete orphan genre cache entries with no retained playback.
        db.execute("DELETE FROM media_genres WHERE media_key NOT IN (SELECT media_key FROM daily) AND last_seen < ?", (now-MAX_GAP*2,))

    def observe(self, device, state, attrs, received):
        current = sample(device, state, attrs, received, self.secret)
        old = self.previous.get(device)
        if current is None:
            self.previous.pop(device, None)
            self.sessions.pop(device, None)
            return False
        # Ignore exact duplicates; never move an anchor backwards.
        if old and current.ts <= old.ts:
            return False
        seconds = credited(old, current)
        if not seconds:
            if old is None or old.key != current.key or current.ts-old.ts > MAX_GAP or current.position < old.position:
                self.sessions[device] = uuid.uuid4().hex
            self.previous[device] = current
            return False
        session = self.sessions.setdefault(device, uuid.uuid4().hex)
        # Allocate only the credited portion of the interval, ending at the newer sample.
        with self.connect() as db:
            for day, amount in split_days(current.ts-seconds, current.ts, self.zone):
                db.execute("""INSERT INTO daily VALUES (?,?,?,?,?,?,?,?,?)
                    ON CONFLICT(day,device,app,media_key,session) DO UPDATE SET
                    seconds=seconds+excluded.seconds, last_seen=excluded.last_seen,
                    title=excluded.title,kind=excluded.kind""",
                    (day, device, current.app, current.kind, current.key, session,
                     current.title if self.titles else None, amount, current.ts))
            labels = current.genres or (old.genres if old and old.key == current.key else ())
            if labels:
                db.execute("""INSERT INTO media_genres VALUES (?,?,?) ON CONFLICT(media_key) DO UPDATE SET
                    labels=excluded.labels,last_seen=excluded.last_seen""",
                    (current.key,json.dumps(labels),current.ts))
            self.prune(db, received)
        self.previous[device] = current
        return True

    def summary(self, now):
        today = datetime.fromtimestamp(now, self.zone).date()
        start = today.isoformat()
        month = today.replace(day=1).isoformat()
        year = today.replace(month=1,day=1).isoformat()
        result = {}
        with self.connect() as db:
            self.prune(db, now)
            for name, first in (("today",start),("month",month),("year",year)):
                where = " WHERE day>=? AND day<=?"
                args = (first,start)
                total = db.execute("SELECT COALESCE(SUM(seconds),0) FROM daily"+where,args).fetchone()[0]
                group = lambda key: {k:round(v/3600,3) for k,v in db.execute(
                    "SELECT "+key+",SUM(seconds) FROM daily"+where+" GROUP BY "+key+" ORDER BY SUM(seconds) DESC",args)}
                types = {k:v for k,v in db.execute("SELECT kind,COUNT(DISTINCT media_key) FROM daily"+where+" GROUP BY kind",args)}
                tagged, split, by_kind, unclassified, unclassified_by_kind = {}, {}, {"film":{},"episode":{}}, 0.0, {"film":0.0,"episode":0.0}
                for kind, labels, amount in db.execute("""SELECT d.kind,g.labels,SUM(d.seconds)
                        FROM daily d LEFT JOIN media_genres g ON d.media_key=g.media_key
                        WHERE d.day>=? AND d.day<=? AND d.kind IN ('film','episode')
                        GROUP BY d.kind,g.labels""",args):
                    tags=json.loads(labels) if labels else []
                    if not tags:
                        unclassified+=amount
                        unclassified_by_kind[kind]+=amount
                        continue
                    for label in tags:
                        tagged[label]=tagged.get(label,0)+amount
                        split[label]=split.get(label,0)+amount/len(tags)
                        by_kind[kind][label]=by_kind[kind].get(label,0)+amount
                hours = lambda v: {k:round(s/3600,4) for k,s in sorted(v.items(),key=lambda x:-x[1])}
                result[name] = {"hours":round(total/3600,3),"seconds":round(total,1),
                                "apps":group("app"),"devices":group("device"),"types":types,
                                "genres":hours(tagged),"genres_exclusive":hours(split),
                                "film_genres":hours(by_kind["film"]),"tv_genres":hours(by_kind["episode"]),
                                "unclassified_genre_hours":round(unclassified/3600,4),
                                "unclassified_film_hours":round(unclassified_by_kind["film"]/3600,4),
                                "unclassified_tv_hours":round(unclassified_by_kind["episode"]/3600,4)}
            first = today-timedelta(days=30)
            values = dict(db.execute("SELECT day,SUM(seconds) FROM daily WHERE day>=? AND day<=? GROUP BY day",(first.isoformat(),start)))
            result["daily"] = [{"date":(first+timedelta(days=i)).isoformat(),"hours":round(values.get((first+timedelta(days=i)).isoformat(),0)/3600,3)} for i in range(31)]
            result["recent"] = recent_playback(db) if self.titles else []
            result["coverage_start"] = db.execute("SELECT MIN(day) FROM daily").fetchone()[0]
        return result
