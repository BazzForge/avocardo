"""Private offline journal receiver core, independent of MQTT and HA runtime.

Call only from the single History writer with explicitly enrolled device/entity
mapping. No automatic activation or live deployment. The caller must coordinate
live-accounting ownership before enrollment.
"""
from __future__ import annotations
import hashlib
import json
import math
import re
import time
import secrets

ID = re.compile(r"(?:ac|mb)_[0-9a-f]{16}")
RECORD = re.compile(r"[0-9a-f]{32}")
ENTITY = re.compile(r"sensor\.[a-z0-9_]+")
MAX_AGE_MS = 30 * 86400 * 1000
MAX_BYTES = 8192
MAX_GAP_MS = 35000
RECEIPT_GRACE_MS = 86400000
FIELDS = {"app", "title", "artist", "series_name", "season_number", "episode_number", "content_type",
          "genre", "captured_at_ms", "position_ms", "speed", "state", "history_video_id"}
STRINGS = {"app", "title", "artist", "series_name", "content_type", "genre", "state"}
ALLOWED_APPS = {"Plex", "Spotify", "SmartTube", "YouTube (test)", "YouTube", "Grayjay", "TiviMate", "AntennaPod", "Smart AudioBook Player"}

class Refused(ValueError):
    pass

def require(ok, message):
    if not ok:
        raise Refused(message)

def integer(x):
    return type(x) is int

def numeric(x):
    return type(x) in (int,float) and math.isfinite(x)

def unique_pairs(pairs):
    result = {}
    for k,v in pairs:
        require(k not in result, "duplicate JSON key")
        result[k] = v
    return result

def parse(raw):
    require(isinstance(raw,bytes) and 0 < len(raw) <= MAX_BYTES, "invalid payload size")
    try:
        data = json.loads(raw.decode("utf-8"), object_pairs_hook=unique_pairs,
                          parse_constant=lambda _: (_ for _ in ()).throw(Refused("invalid number")))
    except (UnicodeError, ValueError, RecursionError) as exc:
        raise Refused("invalid JSON") from exc
    require(isinstance(data,dict) and set(data)=={"v","id","before","after","elapsed_ms"}, "invalid envelope")
    require(type(data["v"]) is int and data["v"] == 1 and isinstance(data["id"],str) and RECORD.fullmatch(data["id"]), "invalid record identity")
    for point in (data["before"],data["after"]):
        require(isinstance(point,dict) and set(point)<=FIELDS and {"app","title","captured_at_ms","position_ms","speed","state"}<=set(point), "invalid observation")
        for field in STRINGS & point.keys():
            value=point[field]
            require(isinstance(value,str) and len(value)<=300 and not re.search(r"https?://|content://|file://|rtsp://|bearer\s|x-plex-token",value,re.I), "invalid observation text")
        if "history_video_id" in point:
            require(point["app"] == "SmartTube" and isinstance(point["history_video_id"],str) and re.fullmatch(r"[A-Za-z0-9_-]{11}",point["history_video_id"]), "invalid SmartTube video identity")
        require(point["app"] in ALLOWED_APPS and point["state"]=="playing" and bool(point["title"].strip()), "unsupported playback")
        require(integer(point["captured_at_ms"]) and 0<point["captured_at_ms"]<10**14, "invalid timestamp")
        require(integer(point["position_ms"]) and 0<=point["position_ms"]<=10**10, "invalid position")
        require(numeric(point["speed"]) and .25<=point["speed"]<=4, "invalid speed")
        for field in ("season_number","episode_number"):
            if field in point: require(integer(point[field]) and 0<=point[field]<=100000, "invalid episode")
    a,b=data["before"],data["after"]
    gap=b["captured_at_ms"]-a["captured_at_ms"]
    require(integer(data["elapsed_ms"]) and 0<data["elapsed_ms"]<=MAX_GAP_MS and 0<gap<=MAX_GAP_MS and abs(gap-data["elapsed_ms"])<=1500,"clock change or gap")
    require(a.get("history_video_id")==b.get("history_video_id"), "video identity changed")
    require(a["app"]==b["app"] and a["title"]==b["title"] and a.get("artist")==b.get("artist") and a.get("series_name")==b.get("series_name") and a.get("season_number")==b.get("season_number") and a.get("episode_number")==b.get("episode_number") and a.get("content_type")==b.get("content_type") and a["speed"]==b["speed"],"media or speed changed")
    return data

class JournalReceiver:
    def __init__(self, history, accounting):
        self.history=history
        self.accounting=accounting
        with history.connect() as db:
            db.execute("CREATE TABLE IF NOT EXISTS journal_devices (device TEXT PRIMARY KEY, entity TEXT UNIQUE NOT NULL, boundary_ms INTEGER NOT NULL, end_ms INTEGER NOT NULL)")
            db.execute("CREATE TABLE IF NOT EXISTS journal_receipts (device TEXT NOT NULL, record TEXT NOT NULL, digest TEXT NOT NULL, end_ms INTEGER NOT NULL, PRIMARY KEY(device,record))")
            db.execute("CREATE INDEX IF NOT EXISTS journal_receipts_end ON journal_receipts(end_ms)")
            db.execute("CREATE TABLE IF NOT EXISTS journal_enrollment (device TEXT PRIMARY KEY, token TEXT UNIQUE NOT NULL)")
            db.execute("CREATE TABLE IF NOT EXISTS journal_activity (device TEXT PRIMARY KEY, media_key TEXT NOT NULL, kind TEXT NOT NULL, session TEXT NOT NULL, end_ms INTEGER NOT NULL, position_ms INTEGER NOT NULL)")

    def enroll(self, device, entity, boundary_ms, selected, now_ms):
        """Explicit coordinated enrollment only. Existing binding cannot be overwritten."""
        require(isinstance(device,str) and ID.fullmatch(device) and isinstance(entity,str) and ENTITY.fullmatch(entity) and entity in selected,"device not selected")
        require(integer(boundary_ms) and integer(now_ms) and abs(now_ms-boundary_ms)<=5000,"invalid activation boundary")
        with self.history.connect() as db:
            db.execute("BEGIN IMMEDIATE")
            previous=db.execute("SELECT entity,boundary_ms FROM journal_devices WHERE device=?",(device,)).fetchone()
            if previous:
                require(previous==(entity,boundary_ms),"existing enrollment cannot change")
                return
            require(not db.execute("SELECT 1 FROM journal_devices WHERE entity=?",(entity,)).fetchone(),"entity already enrolled")
            db.execute("INSERT INTO journal_devices VALUES (?,?,?,?)",(device,entity,boundary_ms,boundary_ms))
        self.history.previous.pop(entity,None)
        self.history.sessions.pop(entity,None)

    def hello(self, device, nonce, approved, selected, now_ms):
        """Only the serial writer may call; approved is an explicit ID/entity mapping.
        Enrollment and ownership are persisted before responding. A lost hello reply
        is retried with a new nonce and the same original boundary and token.
        """
        require(isinstance(device,str) and ID.fullmatch(device) and isinstance(nonce,str) and RECORD.fullmatch(nonce),"invalid hello")
        entity=approved.get(device)
        require(isinstance(entity,str) and ENTITY.fullmatch(entity) and entity in selected,"device not approved")
        require(integer(now_ms) and now_ms>0,"invalid clock")
        with self.history.connect() as db:
            db.execute("BEGIN IMMEDIATE")
            bound=db.execute("SELECT entity,boundary_ms FROM journal_devices WHERE device=?",(device,)).fetchone()
            token=db.execute("SELECT token FROM journal_enrollment WHERE device=?",(device,)).fetchone()
            if bound:
                require(bound[0]==entity and token is not None,"existing enrollment must be resolved explicitly")
                boundary=bound[1]
                enrollment=token[0]
            else:
                require(token is None and not db.execute("SELECT 1 FROM journal_devices WHERE entity=?",(entity,)).fetchone(),"conflicting enrollment")
                boundary=now_ms
                enrollment=secrets.token_hex(16)
                db.execute("INSERT INTO journal_devices VALUES (?,?,?,?)",(device,entity,boundary,boundary))
                db.execute("INSERT INTO journal_enrollment VALUES (?,?)",(device,enrollment))
        self.history.previous.pop(entity,None)
        self.history.sessions.pop(entity,None)
        return {"v":1,"nonce":nonce,"enrollment":enrollment,"boundary_ms":boundary,"status":"enrolled"}

    def identity_enrolled(self, device, entity):
        with self.history.connect() as db:
            return db.execute("SELECT 1 FROM journal_devices WHERE device=? OR entity=?",(device,entity)).fetchone() is not None

    def owns(self, entity):
        with self.history.connect() as db:
            return db.execute("SELECT 1 FROM journal_devices WHERE entity=?",(entity,)).fetchone() is not None

    def accept(self, device, raw, selected, now_ms=None, enrollment=None, approved=None):
        require(isinstance(device,str) and ID.fullmatch(device),"invalid device")
        now_ms=int(time.time()*1000) if now_ms is None else now_ms
        data=parse(raw)
        a,b=data["before"],data["after"]
        start,end=a["captured_at_ms"],b["captured_at_ms"]
        require(now_ms-MAX_AGE_MS<=start<end<=now_ms+5000,"expired or future interval")
        cutoff=self.accounting.datetime.fromtimestamp(now_ms/1000,self.history.zone).date()-self.accounting.timedelta(days=self.history.retention-1)
        require(self.accounting.datetime.fromtimestamp(start/1000,self.history.zone).date()>=cutoff,"outside server retention")
        digest=hashlib.sha256(raw).hexdigest()
        with self.history.connect() as db:
            db.execute("BEGIN IMMEDIATE")
            binding=db.execute("SELECT entity,boundary_ms,end_ms FROM journal_devices WHERE device=?",(device,)).fetchone()
            require(binding is not None and binding[0] in selected,"device not enrolled or selected")
            entity,boundary,watermark=binding
            token=db.execute("SELECT token FROM journal_enrollment WHERE device=?",(device,)).fetchone()
            if token is not None or enrollment is not None or approved is not None:
                require(token is not None and isinstance(enrollment,str) and secrets.compare_digest(token[0],enrollment) and approved is not None and approved.get(device)==entity,"wrong enrollment or device approval removed")
            previous=db.execute("SELECT digest FROM journal_receipts WHERE device=? AND record=?",(device,data["id"])).fetchone()
            if previous:
                require(previous[0]==digest,"record identity collision")
                return {"v":1,"id":data["id"],"sha256":digest,"status":"committed"}
            require(start>=boundary and start>=watermark,"overlapping or out-of-order interval")
            def observation(p):
                attrs=dict(p,schema_version=2,session_count=1,metadata_source="Android media session",history_recording_allowed=True)
                return self.accounting.sample(entity,p["state"],attrs,p["captured_at_ms"]/1000,self.history.secret)
            old,new=observation(a),observation(b)
            seconds=self.accounting.credited(old,new)
            require(seconds>0 and new is not None,"unconfirmed playback")
            # Receipt IDs stay unique for exactly-once upload; display sessions
            # are separate and survive receiver restarts. Never join a seek,
            # gap, different title/type, or different physical device.
            last=db.execute("SELECT media_key,kind,session,end_ms,position_ms FROM journal_activity WHERE device=?",(device,)).fetchone()
            session=data["id"]
            if last and last[0]==new.key and last[1]==new.kind and last[3]==start and last[4]==a["position_ms"]:
                session=last[2]
            # Record, display session, watermark and receipt commit atomically.
            for day,amount in self.accounting.split_days(new.ts-seconds,new.ts,self.history.zone):
                db.execute("""INSERT INTO daily VALUES (?,?,?,?,?,?,?,?,?)
                    ON CONFLICT(day,device,app,media_key,session) DO UPDATE SET
                    seconds=seconds+excluded.seconds,last_seen=excluded.last_seen,
                    title=excluded.title,kind=excluded.kind""",
                    (day,entity,new.app,new.kind,new.key,session,new.title if self.history.titles else None,amount,new.ts))
            self.history.record_video_hours(db,new,session,seconds)
            if self.history.titles and new.app == "SmartTube" and b.get("history_video_id"):
                # The verified journal carries a locally observed ID, not API metadata.
                db.execute("INSERT INTO recent_details VALUES (?,?,?) ON CONFLICT(media_key) DO NOTHING",
                           (new.key,json.dumps({"history_video_id":b["history_video_id"]}),new.ts))
            db.execute("""INSERT INTO journal_activity VALUES (?,?,?,?,?,?)
                ON CONFLICT(device) DO UPDATE SET media_key=excluded.media_key,kind=excluded.kind,
                session=excluded.session,end_ms=excluded.end_ms,position_ms=excluded.position_ms""",
                (device,new.key,new.kind,session,end,b["position_ms"]))
            if new.genres:
                db.execute("INSERT INTO media_genres VALUES (?,?,?) ON CONFLICT(media_key) DO UPDATE SET labels=excluded.labels,last_seen=excluded.last_seen WHERE excluded.last_seen>=media_genres.last_seen",
                           (new.key,json.dumps(new.genres),new.ts))
            db.execute("INSERT INTO journal_receipts VALUES (?,?,?,?)",(device,data["id"],digest,end))
            db.execute("UPDATE journal_devices SET end_ms=? WHERE device=?",(end,device))
            db.execute("DELETE FROM journal_receipts WHERE end_ms<?",(now_ms-MAX_AGE_MS-RECEIPT_GRACE_MS,))
            self.history.prune(db,now_ms/1000)
        return {"v":1,"id":data["id"],"sha256":digest,"status":"committed"}
