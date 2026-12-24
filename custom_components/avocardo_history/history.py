"""Conservative, local playback accounting. No Home Assistant imports."""
from __future__ import annotations
from dataclasses import dataclass
from datetime import datetime, timedelta, time, timezone
from zoneinfo import ZoneInfo
from contextlib import contextmanager
import base64
import binascii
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
SESSION_RESUME_WINDOW = 900
RECENT_LIMIT = 15
APPS = {"plex": "Plex", "smarttube": "SmartTube", "tivimate": "TiviMate",
        "spotify": "Spotify", "grayjay": "Grayjay", "youtube": "YouTube", "youtube (test)": "YouTube", "antennapod": "AntennaPod", "smart audiobook player": "Smart AudioBook Player"}
TYPES = {"film": "film", "movie": "film", "episode": "episode",
         "music": "music", "podcast": "podcast", "audiobook": "audiobook", "video": "video", "live_tv": "live_tv"}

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

DETAIL_LIMIT = 20
POSTERS = {
    "TMDB": re.compile(r"https://image\.tmdb\.org/t/p/(?:w[0-9]+|original)/[A-Za-z0-9._-]+"),
    "TVmaze": re.compile(r"https://static\.tvmaze\.com/uploads/images/[A-Za-z0-9_./-]+\.(?:jpg|jpeg|png)", re.I),
}
DETAIL_LINKS = {
    "TMDB": re.compile(r"https://www\.themoviedb\.org/(?:movie|tv)/[0-9]+(?:/season/[0-9]+/episode/[0-9]+)?"),
    "TVmaze": re.compile(r"https://www\.tvmaze\.com/(?:episodes|shows)/[0-9]+(?:/[A-Za-z0-9_-]+)?"),
}

def small_landscape_jpeg(data):
    """Bound the JPEG frame header; actual decoding is delegated to the browser."""
    if not isinstance(data, bytes) or not 4 <= len(data) <= 8192 or not data.startswith(b"\xff\xd8\xff") or not data.endswith(b"\xff\xd9"):
        return False
    i = 2
    frame = None
    while i < len(data)-2:
        if data[i] != 255:
            return False
        while i < len(data) and data[i] == 255:
            i += 1
        if i >= len(data):
            return False
        marker = data[i]
        i += 1
        if marker in (0, 1, 216, 217) or 208 <= marker <= 215 or i+2 > len(data):
            return False
        length = int.from_bytes(data[i:i+2], "big")
        if length < 2 or i+length > len(data)-2:
            return False
        if marker in (192, 193, 194):
            if frame is not None or length < 8 or data[i+2] != 8:
                return False
            h = int.from_bytes(data[i+3:i+5], "big")
            w = int.from_bytes(data[i+5:i+7], "big")
            if not (1 <= w <= 192 and 1 <= h <= 153 and w >= 1.25*h):
                return False
            frame = (w, h)
        elif marker in (195, 197, 198, 199, 201, 202, 203, 205, 206, 207):
            return False
        if marker == 218:
            return frame is not None and length >= 6 and i+length < len(data)-2
        i += length
    return False

def media_details(attrs, current):
    # The details belong to the same credited media identity; never guess from
    # another playback session. No private artwork URLs or credentials retained.
    source = clean(attrs.get("metadata_source"), 40)
    if current.kind == "video" and current.app == "SmartTube":
        video_id = smarttube_history_id(attrs)
        result = {"history_video_id":video_id} if video_id and source == "Android media session" and attrs.get("history_recording_allowed") is True else {}
        if source == "Android media session" and attrs.get("history_recording_allowed") is True:
            channel = clean(attrs.get("channel_name") or attrs.get("artist"), 240)
            if channel and channel.casefold() not in ("unknown", "unavailable", "none", "ok") and not re.search(r"https?://|content://|file://|bearer\s|x-plex-token", channel, re.I):
                result["channel_name"] = channel
            channel_id = clean(attrs.get("channel_id"), 40)
            if re.fullmatch(r"UC[A-Za-z0-9_-]{22}", channel_id):
                result["channel_id"] = channel_id
        # Accept only a bounded local image explicitly attached to this sample.
        if (source != "Android media session" or attrs.get("history_recording_allowed") is not True
                or attrs.get("artwork_source") not in ("Android media session", "Android media notification")):
            return result
        value = attrs.get("history_thumbnail_jpeg")
        if not isinstance(value, str) or not 4 <= len(value) <= 10924:
            return result
        try:
            image = base64.b64decode(value, validate=True)
        except (ValueError, binascii.Error):
            return result
        if not 4 <= len(image) <= 8192 or not image.startswith(b"\xff\xd8\xff") or not image.endswith(b"\xff\xd9"):
            return result
        if not small_landscape_jpeg(image):
            return result
        return {**result,"source": "Local SmartTube artwork", "thumbnail_jpeg": base64.b64encode(image).decode("ascii")}
    if current.kind == "video" and current.app == "YouTube":
        if source != "Android media session" or attrs.get("history_recording_allowed") is not True:
            return {}
        result = {}
        channel = clean(attrs.get("channel_name") or attrs.get("artist"), 240)
        if channel and channel.casefold() not in ("unknown", "unavailable", "none", "ok") and not re.search(r"https?://|content://|file://|bearer\s|x-plex-token", channel, re.I):
            result["channel_name"] = channel
        channel_id = clean(attrs.get("channel_id"), 40)
        if re.fullmatch(r"UC[A-Za-z0-9_-]{22}", channel_id):
            result["channel_id"] = channel_id
        return result
    if current.kind not in ("film", "episode") or attrs.get("metadata_status") != "matched" or source not in ("TMDB", "TVmaze", "Plex server"):
        return {}
    result = {"source": source}
    for key, limit in (("synopsis", 2400), ("director", 300), ("cast", 600), ("release_date", 30)):
        value = clean(attrs.get(key), limit)
        if value and not re.search(r"https?://|content://|file://|bearer\s|x-plex-token", value, re.I):
            result[key] = value
    rating = number(attrs.get("rating"))
    if rating is not None and 0 < rating <= 10:
        result["rating"] = round(rating, 1)
    poster = clean(attrs.get("poster_url"), 300)
    if source in POSTERS and POSTERS[source].fullmatch(poster):
        result["poster_url"] = poster
    link = clean(attrs.get("metadata_url"), 300)
    if source in DETAIL_LINKS and DETAIL_LINKS[source].fullmatch(link):
        result["metadata_url"] = link
    if current.kind == "episode":
        series = clean(attrs.get("series_name"), 240)
        if series and not re.search(r"https?://|content://|file://|bearer\\s|x-plex-token", series, re.I):
            result["series_name"] = series
        for field in ("season_number", "episode_number"):
            value = number(attrs.get(field))
            if value is not None and 0 <= value <= 10000 and value.is_integer():
                result[field] = int(value)
    if current.genres:
        result["genres"] = list(current.genres)
    return result if len(result)>1 else {}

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

def smarttube_history_id(attrs):
    """Versioned, locally observed identity; older journal records remain valid."""
    value = attrs.get("history_video_id")
    return value if isinstance(value, str) and re.fullmatch(r"[A-Za-z0-9_-]{11}", value) else None

def sample(device, state, attrs, received, secret):
    if state != "playing" or (number(attrs.get("session_count")) or 0) < 1:
        return None
    if attrs.get("schema_version") != 2:
        return None
    app = APPS.get(clean(attrs.get("app")).lower())
    # New clients explicitly declare their recording preference; legacy clients retain behaviour.
    if app in ("AntennaPod", "Smart AudioBook Player") and attrs.get("history_recording_allowed") is not True:
        return None
    if app == "Spotify" and "history_recording_allowed" in attrs and attrs["history_recording_allowed"] is not True:
        return None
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
    if kind == "other" and app == "AntennaPod": kind = "podcast"
    if kind == "other" and app == "Smart AudioBook Player": kind = "audiobook"
    if kind == "other" and app in ("YouTube", "SmartTube", "Grayjay"): kind = "video"
    # An opaque identifier, not a plaintext title, when title retention is off.
    video_id = smarttube_history_id(attrs) if app == "SmartTube" and kind == "video" else None
    identity = repr((app, "video_id_v1", video_id)) if video_id else repr((app, title.casefold(), series.casefold(), artist.casefold(), season, episode))
    key = hmac.new(secret, identity.encode(), hashlib.sha256).hexdigest()
    display = f"{series} — {title}" if series and series != title else title
    if artist and app in ("Spotify", "AntennaPod", "Smart AudioBook Player"): display = title + " — " + artist
    if video_id and artist and title.casefold() == "ok": display = title + " — " + artist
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

VIDEO_KINDS = frozenset(("film", "episode", "video", "live_tv"))

def split_hours(start, end, zone):
    """Split credited intervals at actual clock-hour boundaries, including DST."""
    if end <= start:
        return
    first = datetime.fromtimestamp(start, zone)
    last = datetime.fromtimestamp(end, zone)
    if (first.date(), first.hour, first.utcoffset()) == (last.date(), last.hour, last.utcoffset()):
        yield first.date().isoformat(), first.hour, end-start
        return
    # Credited intervals are at most MAX_GAP seconds; timezone transitions
    # and civil hour boundaries occur on integer epoch seconds.
    parts = {}
    while start < end:
        local = datetime.fromtimestamp(start, zone)
        stop = min(end, math.floor(start)+1)
        key = (local.date().isoformat(), local.hour)
        parts[key] = parts.get(key, 0.0) + stop-start
        start = stop
    for (day, hour), amount in parts.items():
        yield day, hour, amount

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
        self.aliases = {}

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
            db.execute("CREATE INDEX IF NOT EXISTS daily_media_key ON daily(media_key)")
            db.execute("""CREATE TABLE IF NOT EXISTS video_hourly (
                day TEXT NOT NULL, device TEXT NOT NULL, app TEXT NOT NULL,
                media_key TEXT NOT NULL, session TEXT NOT NULL, kind TEXT NOT NULL,
                zone TEXT NOT NULL, hour INTEGER NOT NULL CHECK(hour BETWEEN 0 AND 23),
                seconds REAL NOT NULL,
                PRIMARY KEY(day,device,app,media_key,session,kind,zone,hour))""")
            db.execute("CREATE TABLE IF NOT EXISTS media_genres (media_key TEXT PRIMARY KEY, labels TEXT NOT NULL, last_seen REAL NOT NULL)")
            db.execute("CREATE TABLE IF NOT EXISTS recent_details (media_key TEXT PRIMARY KEY, details TEXT NOT NULL, last_seen REAL NOT NULL)")
            db.execute("CREATE TABLE IF NOT EXISTS artwork_refs (media_key TEXT PRIMARY KEY, details TEXT NOT NULL)")
            for key, raw in db.execute("SELECT media_key,details FROM recent_details"):
                try:
                    refs = History.artwork_refs(json.loads(raw))
                    row = db.execute("SELECT details FROM artwork_refs WHERE media_key=?", (key,)).fetchone()
                    merged = json.loads(row[0]) if row else {}
                    merged.update(refs)
                    if merged:
                        db.execute("INSERT OR REPLACE INTO artwork_refs VALUES (?,?)", (key,json.dumps(merged)))
                except (ValueError, TypeError, KeyError):
                    continue
            db.execute("INSERT OR IGNORE INTO meta VALUES ('secret', ?)", (os.urandom(32).hex(),))
            self.secret = bytes.fromhex(db.execute("SELECT value FROM meta WHERE key='secret'").fetchone()[0])
            if not self.titles:
                db.execute("UPDATE daily SET title=NULL WHERE title IS NOT NULL")
                db.execute("DELETE FROM recent_details")
                db.execute("DELETE FROM artwork_refs")
            self.prune(db, datetime.now(timezone.utc).timestamp())

    def prune(self, db, now):
        cutoff = datetime.fromtimestamp(now, self.zone).date() - timedelta(days=self.retention-1)
        db.execute("DELETE FROM daily WHERE day < ?", (cutoff.isoformat(),))
        db.execute("DELETE FROM video_hourly WHERE day < ?", (cutoff.isoformat(),))
        # Delete orphan genre cache entries with no retained playback.
        db.execute("DELETE FROM media_genres WHERE media_key NOT IN (SELECT media_key FROM daily) AND last_seen < ?", (now-MAX_GAP*2,))
        # Discard extra metadata when its media leaves the unfiltered recent
        # feed. A date/filter selection never deletes playback or metadata.
        db.execute("DELETE FROM artwork_refs WHERE NOT EXISTS (SELECT 1 FROM daily WHERE daily.media_key=artwork_refs.media_key AND daily.title IS NOT NULL)")
        self.prune_details(db)

    def prune_details(self, db):
        if not self.titles:
            db.execute("DELETE FROM recent_details")
            return
        if db.execute("SELECT 1 FROM recent_details LIMIT 1").fetchone():
            db.execute("""DELETE FROM recent_details WHERE media_key NOT IN (
                SELECT media_key FROM daily WHERE title IS NOT NULL
                GROUP BY device,session,media_key
                ORDER BY MAX(last_seen) DESC,device,session,media_key LIMIT ?)""", (DETAIL_LIMIT,))

    def remember_details(self, device, state, attrs, received):
        """Journal-owned devices may enrich an already credited media identity.
        No new playback is credited and no unplayed item is retained."""
        if not self.titles:
            return
        current = sample(device, state, attrs, received, self.secret)
        if current is None:
            return
        details = media_details(attrs, current)
        if not details:
            return
        with self.connect() as db:
            if db.execute("SELECT 1 FROM daily WHERE device=? AND media_key=? AND title IS NOT NULL LIMIT 1",
                          (device,current.key)).fetchone():
                self.write_details(db, current, details)
                self.prune_details(db)

    @staticmethod
    def artwork_refs(details):
        return {key: details[key] for key in ("poster_url", "metadata_url", "history_video_id", "source", "synopsis", "director", "cast", "release_date", "rating", "genres", "series_name", "season_number", "episode_number", "channel_name", "channel_id") if key in details}

    @staticmethod
    def write_details(db, current, details):
        refs = History.artwork_refs(details)
        if refs:
            row = db.execute("SELECT details FROM artwork_refs WHERE media_key=?", (current.key,)).fetchone()
            merged = json.loads(row[0]) if row else {}
            merged.update(refs)
            db.execute("INSERT OR REPLACE INTO artwork_refs VALUES (?,?)", (current.key,json.dumps(merged)))
        db.execute("INSERT INTO recent_details VALUES (?,?,?) ON CONFLICT(media_key) DO UPDATE SET details=excluded.details,last_seen=excluded.last_seen WHERE excluded.last_seen>=recent_details.last_seen",
                   (current.key,json.dumps(details),current.ts))

    def record_video_hours(self, db, current, session, seconds):
        if current.kind not in VIDEO_KINDS:
            return
        for day, hour, amount in split_hours(current.ts-seconds, current.ts, self.zone):
            db.execute("""INSERT INTO video_hourly VALUES (?,?,?,?,?,?,?,?,?)
                ON CONFLICT(day,device,app,media_key,session,kind,zone,hour)
                DO UPDATE SET seconds=seconds+excluded.seconds""",
                (day,current.device,current.app,current.key,session,current.kind,str(self.zone),hour,amount))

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
            self.record_video_hours(db,current,session,seconds)
            labels = current.genres or (old.genres if old and old.key == current.key else ())
            if labels:
                db.execute("""INSERT INTO media_genres VALUES (?,?,?) ON CONFLICT(media_key) DO UPDATE SET
                    labels=excluded.labels,last_seen=excluded.last_seen""",
                    (current.key,json.dumps(labels),current.ts))
            if self.titles:
                details = media_details(attrs, current)
                if details:
                    self.write_details(db, current, details)
                else:
                    db.execute("UPDATE recent_details SET last_seen=? WHERE media_key=? AND last_seen<?", (current.ts,current.key,current.ts))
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
                device_totals = {}
                for device, seconds in db.execute("SELECT device,SUM(seconds) FROM daily"+where+" GROUP BY device",args):
                    canonical = self.aliases.get(device,device)
                    device_totals[canonical] = device_totals.get(canonical,0)+seconds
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
                                "apps":group("app"),"devices":{k:round(v/3600,3) for k,v in sorted(device_totals.items(),key=lambda x:-x[1])},"types":types,
                                "genres":hours(tagged),"genres_exclusive":hours(split),
                                "film_genres":hours(by_kind["film"]),"tv_genres":hours(by_kind["episode"]),
                                "unclassified_genre_hours":round(unclassified/3600,4),
                                "unclassified_film_hours":round(unclassified_by_kind["film"]/3600,4),
                                "unclassified_tv_hours":round(unclassified_by_kind["episode"]/3600,4)}
            first = today-timedelta(days=30)
            values = dict(db.execute("SELECT day,SUM(seconds) FROM daily WHERE day>=? AND day<=? GROUP BY day",(first.isoformat(),start)))
            result["daily"] = [{"date":(first+timedelta(days=i)).isoformat(),"hours":round(values.get((first+timedelta(days=i)).isoformat(),0)/3600,3)} for i in range(31)]
            result["recent"] = recent_playback(db) if self.titles else []
            for item in result["recent"]:
                item["device"] = self.aliases.get(item["device"],item["device"])
            result["coverage_start"] = db.execute("SELECT MIN(day) FROM daily").fetchone()[0]
        return result
