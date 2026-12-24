"""Bounded, read-only history queries shared by the dashboard and mobile endpoint."""
from collections import defaultdict
from contextlib import closing
from datetime import date, datetime, timedelta, timezone
import hashlib
import hmac
import json
from pathlib import Path
import re
import sqlite3

FIELDS = ("provider", "device", "type", "genre")
PERIODS = ("today", "yesterday", "week", "month", "year", "all", "custom")
MAX_ROWS = 250_000
MAX_LABELS = 100
RESUME_SECONDS = 3600
RECENT_LIMIT = 100
TOKEN = re.compile(r"^[a-f0-9]{64}$")


def token_matches(digest, credential):
    return (
        isinstance(digest, str) and TOKEN.fullmatch(digest) is not None
        and isinstance(credential, str) and TOKEN.fullmatch(credential) is not None
        and hmac.compare_digest(digest, hashlib.sha256(credential.encode("ascii")).hexdigest())
    )


def date_range(today, retention, period, start=None, end=None):
    earliest = today - timedelta(days=retention - 1)
    if period not in PERIODS:
        raise ValueError("Unknown period")
    if period == "custom":
        if not all(isinstance(value, str) and re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", value)
                   for value in (start, end)):
            raise ValueError("Invalid date")
        first, last = date.fromisoformat(start), date.fromisoformat(end)
        if first > last or last > today or (last - first).days >= 730:
            raise ValueError("Invalid range")
    else:
        if start is not None or end is not None:
            raise ValueError("Dates require a custom range")
        last = today - timedelta(days=1) if period == "yesterday" else today
        first = {
            "today": today, "yesterday": last,
            "week": today - timedelta(days=today.weekday()),
            "month": today.replace(day=1), "year": today.replace(month=1, day=1),
            "all": earliest,
        }[period]
    return max(first, earliest), last


def overview(history, params, now=None, journal_device=None):
    if set(params) - {"period", "start", "end", *FIELDS}:
        raise ValueError("Unknown query parameter")
    filters = {}
    for key in FIELDS:
        val = params.get(key, "")
        if not isinstance(val, str) or len(val) > 255 or any(ord(c) < 32 for c in val):
            raise ValueError("Invalid filter")
        filters[key] = val
    aliases = getattr(history,"aliases",{})
    filters["device"] = aliases.get(filters["device"],filters["device"])
    today = (now or datetime.now(timezone.utc)).astimezone(history.zone).date()
    first, last = date_range(today, history.retention, params.get("period", "today"),
                             params.get("start"), params.get("end"))
    by_day = defaultdict(float)
    groups = {key: defaultdict(float) for key in (*FIELDS, "film_genres", "tv_genres")}
    unclassified = {"film": 0.0, "episode": 0.0}
    options = {key: set() for key in FIELDS}
    recent = []
    previous = {}
    details = {}
    total = 0.0
    video_total = 0.0
    video_hours = [0.0] * 24
    heatmap = [[0.0] * 24 for _ in range(7)]
    ranked = defaultdict(float)
    title_names = {}
    distinct = {kind: set() for kind in ('film', 'episode', 'video')}
    unidentified = False
    series = set()
    missing_series = False
    video_sessions = 0
    coverage_days = set()
    video_kinds = ("film","episode","video","live_tv")
    coverage = None
    journal = None
    with closing(sqlite3.connect(Path(history.path).resolve().as_uri() + "?mode=ro", uri=True, timeout=3)) as db:
        db.execute("PRAGMA query_only=ON")
        db.execute("BEGIN")
        # Read the accounting watermark in the SAME SQLite snapshot as totals.
        # The MQTT caller derives this identity from the request topic.
        if journal_device is not None:
            if not re.fullmatch(r"(?:ac|mb)_[0-9a-f]{16}", journal_device):
                raise ValueError("Invalid journal device")
            if db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name='journal_devices'").fetchone():
                row = db.execute("SELECT entity,boundary_ms,end_ms FROM journal_devices WHERE device=?", (journal_device,)).fetchone()
                if row:
                    journal = {"entity": row[0], "boundary_ms": row[1], "end_ms": row[2]}
                    if row[0] in aliases:
                        journal["display_entity"] = aliases[row[0]]
                    # Proof of the requester-scoped enrollment, not its secret.
                    if db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name='journal_enrollment'").fetchone():
                        token = db.execute("SELECT token FROM journal_enrollment WHERE device=?", (journal_device,)).fetchone()
                        if token and isinstance(token[0],str) and re.fullmatch(r"[a-f0-9]{32}",token[0]):
                            journal["enrollment_sha256"] = hashlib.sha256(token[0].encode("ascii")).hexdigest()
        db.set_progress_handler(_limit_query(), 1000)
        rows = db.execute(
            """SELECT d.day,d.app,d.device,d.kind,g.labels,
                      CASE WHEN ? THEN d.title ELSE NULL END,d.seconds,d.last_seen,d.session,d.media_key
                 FROM daily d LEFT JOIN media_genres g USING(media_key)
                WHERE d.day BETWEEN ? AND ?
                ORDER BY d.last_seen ASC, d.device, d.session LIMIT ?""",
            (history.titles, first.isoformat(), last.isoformat(), MAX_ROWS + 1))
        for index, (day, app, dev, kind, raw, title, seconds, seen, session, media_key) in enumerate(rows):
            if index == MAX_ROWS:
                raise ValueError("Range contains too many entries. Select a shorter range.")
            labels = tuple(json.loads(raw)) if raw else ("Unknown",)
            canonical = aliases.get(dev,dev)
            dimensions = {"provider": (app,), "device": (canonical,), "type": (kind,), "genre": labels}
            for key, values in dimensions.items():
                options[key].update(values)
            coverage = min(coverage, day) if coverage is not None else day
            if any(filters[key] and filters[key] not in dimensions[key] for key in FIELDS):
                previous.pop(dev, None)
                continue
            total += seconds
            coverage_days.add(day)
            if history.titles and title and kind in ('film','episode','video','music','podcast','audiobook','live_tv'):
                key = (kind, media_key)
                ranked[key] += seconds
                title_names[key] = title
            if kind in distinct and seconds > 0:
                if history.titles and title and title.strip():
                    distinct[kind].add(media_key)
                else:
                    unidentified = True
                # The historical store contains only an opaque media key and display title.
                # Do not guess a series from a display title or split on punctuation.
                if kind == 'episode':
                    missing_series = True
            if kind in video_kinds:
                video_total += seconds
            by_day[day] += seconds
            for key, values in dimensions.items():
                for value in values:
                    groups[key][value] += seconds
            if kind in unclassified:
                target = groups["film_genres" if kind == "film" else "tv_genres"]
                known = tuple(dict.fromkeys(label for label in labels if label and label != "Unknown"))
                if known:
                    for label in known:
                        target[label] += seconds
                else:
                    unclassified[kind] += seconds
            # Retained daily rows expose credited seconds and end, not exact start.
            # Group only consecutive media on each physical device; never credit a gap.
            prior = previous.get(dev)
            start = seen - seconds
            identity = (app, kind, media_key)
            if (prior is not None and prior["_identity"] == identity
                    and (prior["_session"] == session or
                         (prior["_day"] == day and 0 <= start - prior["last_seen"] <= RESUME_SECONDS))):
                prior["seconds"] += seconds
                prior["last_seen"] = max(prior["last_seen"], seen)
                prior["_session"] = session
                prior["_day"] = day
                if prior in recent:
                    recent.remove(prior)
                recent.append(prior)
                if len(recent) > RECENT_LIMIT:
                    recent.pop(0)
            else:
                if kind in video_kinds and seconds > 0:
                    video_sessions += 1
                item = {"provider": app, "device": canonical, "type": kind, "title": title,
                        "seconds": seconds, "last_seen": seen, "_key": media_key,
                        "_identity": identity, "_session": session, "_day": day}
                previous[dev] = item
                recent.append(item)
                if len(recent) > RECENT_LIMIT:
                    recent.pop(0)
        # Never infer historical clock hours from daily totals or last_seen.
        if db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name='video_hourly'").fetchone():
            hours = db.execute("""SELECT h.day,h.hour,h.app,h.device,h.kind,g.labels,SUM(h.seconds)
                FROM video_hourly h JOIN daily d
                  ON h.day=d.day AND h.device=d.device AND h.app=d.app
                  AND h.media_key=d.media_key AND h.session=d.session AND h.kind=d.kind
                LEFT JOIN media_genres g ON h.media_key=g.media_key
                WHERE h.day BETWEEN ? AND ? AND h.zone=?
                GROUP BY h.day,h.hour,h.app,h.device,h.kind,g.labels LIMIT ?""",
                (first.isoformat(),last.isoformat(),str(history.zone),MAX_ROWS+1))
            for index,(day,hour,app,dev,kind,raw,seconds) in enumerate(hours):
                if index == MAX_ROWS:
                    raise ValueError("Range contains too many hourly entries. Select a shorter range.")
                labels = tuple(json.loads(raw)) if raw else ("Unknown",)
                dimensions = {"provider": (app,), "device": (aliases.get(dev,dev),), "type": (kind,), "genre": labels}
                if kind in video_kinds and 0 <= hour < 24 and not any(filters[key] and filters[key] not in dimensions[key] for key in FIELDS):
                    video_hours[hour] += seconds
                    heatmap[date.fromisoformat(day).weekday()][hour] += seconds
        if history.titles and db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name='recent_details'").fetchone():
            for key, raw in db.execute("SELECT media_key,details FROM recent_details ORDER BY last_seen DESC LIMIT 20"):
                try:
                    parsed = json.loads(raw)
                    if isinstance(parsed,dict):
                        details[key] = parsed
                except (ValueError, TypeError):
                    pass
        artwork = {}
        if history.titles and db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name='artwork_refs'").fetchone():
            keys = {k[1] for k,v in sorted(ranked.items(),key=lambda pair:-pair[1])[:100]}
            keys.update(item["_key"] for item in recent)
            for key in keys:
                row = db.execute("SELECT details FROM artwork_refs WHERE media_key=?", (key,)).fetchone()
                if row:
                    try:
                        artwork[key] = json.loads(row[0])
                    except (ValueError, TypeError):
                        continue
    selected_recent = sorted(recent, key=lambda item: -item["last_seen"])[:RECENT_LIMIT]
    for item in selected_recent:
        key = item.pop("_key")
        item.pop("_identity", None)
        item.pop("_session", None)
        item.pop("_day", None)
        if history.titles and item["title"] and key in details:
            item["details"] = details[key]
    daily = {}
    for offset in range(max(0, (last - first).days + 1)):
        key = (first + timedelta(days=offset)).isoformat()
        daily[key] = round(by_day[key], 3)
    result = {"scope": "household", "from": first.isoformat(), "to": last.isoformat(),
            "zone": str(history.zone), "coverage_start": coverage, "seconds": round(total, 3),
            "daily": daily,
            "video_hours": {"seconds": [round(value,3) for value in video_hours],
                            "unknown_seconds": round(max(0.0,video_total-sum(video_hours)),3),
                            "days": len(daily)},
            "insights": {"viewing_stats": {"films": len(distinct["film"]), "episodes": len(distinct["episode"]),
                              "videos": len(distinct["video"]), "series": len(series),
                              "titles_partial": unidentified or not history.titles,
                              "series_partial": missing_series or not history.titles,
                              "video_sessions": video_sessions, "video_seconds": round(video_total, 3)},
                         "heatmap": [[round(v,3) for v in row] for row in heatmap],
                         "ranked": [{"type": k[0], "title": title_names[k], "seconds": round(v,3), **({"artwork": {field: value for field, value in artwork[k[1]].items() if field in ("poster_url", "metadata_url", "history_video_id")}, "metadata": artwork[k[1]]} if k[1] in artwork else {})} for k,v in sorted(ranked.items(),key=lambda pair:-pair[1])[:100]],
                         "title_history_enabled": bool(history.titles), "active_days": len(coverage_days)},
            "breakdowns": {key: dict(sorted(value.items(), key=lambda pair: (-pair[1], pair[0]))[:MAX_LABELS])
                           for key, value in groups.items()},
            "unclassified": {key: round(value, 3) for key, value in unclassified.items()},
            "options": {key: sorted(value)[:MAX_LABELS] for key, value in options.items()},
            "recent": selected_recent}
    if journal_device is not None:
        result["journal_snapshot"] = journal
        result["title_history_enabled"] = bool(history.titles)
    return result


def _limit_query():
    from time import monotonic
    deadline = monotonic() + 3
    return lambda: int(monotonic() >= deadline)
