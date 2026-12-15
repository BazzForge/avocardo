"""Read-only History requests via the configured MQTT broker; no extra login."""
import json
import re
import sqlite3
import time
from contextlib import closing
from .video_titles import valid_id, needs_title
from homeassistant.core import callback
from homeassistant.components import mqtt
from .overview import overview

TOPIC = re.compile(r"avocardo/((?:ac|mb)_[0-9a-f]{16})/history/query/([0-9a-f]{32})")

def unique_fields(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("Duplicate query field")
        result[key] = value
    return result


def parse_request(topic, payload, retained=False):
    match = TOPIC.fullmatch(topic)
    if retained or not match or not isinstance(payload, bytes) or len(payload) > 4096:
        raise ValueError("Invalid request")
    try:
        query = json.loads(payload, object_pairs_hook=unique_fields)
    except RecursionError:
        raise ValueError("Query nesting too deep") from None
    if not isinstance(query, dict) or len(query) > 8 or not all(isinstance(value,str) for value in query.values()):
        raise ValueError("Invalid query")
    return "avocardo/" + match[1] + "/history/result/" + match[2], query

def retained_video_ids(history, requested):
    # recent_details is bounded by the local history retention policy.
    # history_video_id is written only for validated SmartTube observations.
    allowed = set()
    with closing(history.connect()) as db:
        for (raw,) in db.execute("SELECT details FROM recent_details ORDER BY last_seen DESC LIMIT 20"):
            try:
                item = json.loads(raw)
                video = item.get("history_video_id") if isinstance(item,dict) else None
            except (TypeError,ValueError):
                continue
            if valid_id(video) and video in requested:
                allowed.add(video)
    return allowed


class HistoryQueries:
    def __init__(self, hass, history):
        self.hass, self.history = hass, history
        self.tasks = set()
        self.closed = False
        self.runtime = None

    @callback
    def receive(self, message):
        if self.closed or len(self.tasks) >= 2:
            return
        try:
            response, query = parse_request(message.topic, message.payload, message.retain)
        except (ValueError, TypeError, UnicodeError):
            return
        task = self.hass.async_create_task(self.respond(response, query))
        self.tasks.add(task)
        task.add_done_callback(self.tasks.discard)

    async def respond(self, response, query):
        try:
            # Include only the requesting device's committed boundary, atomically
            # with its household totals, to reconcile its offline queue.
            device = response.split("/")[1]
            if set(query) == {"display_ids"}:
                result = await self.display_titles(query["display_ids"])
                payload = json.dumps(result, separators=(",",":"), ensure_ascii=True).encode("utf-8")
                if not self.closed:
                    await mqtt.async_publish(self.hass, response, payload, qos=1, retain=False, encoding=None)
                return
            # Legacy clients save the unfiltered weekly report to disk. Keep
            # that exact request raw; interactive clients can opt in separately.
            if "display_titles" in query and query["display_titles"] not in ("0","1"):
                raise ValueError("Invalid display option")
            decorate = query.get("display_titles", "0" if query == {"period":"week"} else "1") == "1"
            params = {k:v for k,v in query.items() if k != "display_titles"}
            result = await self.hass.async_add_executor_job(overview, self.history, params, None, device)
            if decorate:
                await self.decorate_titles(result)
            # Resolve friendly names only for entities already returned by History.
            # Keep raw IDs as stable query keys, not UI labels.
            names = {}
            devices = set(result.get("options", {}).get("device", []))
            for item in result.get("recent", []):
                devices.add(item["device"])
            for entity in devices:
                state = self.hass.states.get(entity)
                if state is not None:
                    name = state.attributes.get("friendly_name")
                    if isinstance(name, str) and name.strip():
                        names[entity] = name.strip()[:160]
            result["device_names"] = names
            payload = json.dumps(result, separators=(",",":"), ensure_ascii=True).encode("utf-8")
            if len(payload) > 1048576:
                raise ValueError("Response too large")
        except (ValueError, sqlite3.Error):
            payload = b'{"error":"invalid_query"}'
        if not self.closed:
            await mqtt.async_publish(self.hass, response, payload, qos=1, retain=False, encoding=None)

    async def decorate_titles(self, result):
        runtime = self.runtime
        if not runtime or not runtime.titles or not runtime.video_titles.enabled:
            return
        candidates = []
        for item in result.get("recent", []):
            details = item.get("details") or {}
            video = details.get("history_video_id")
            if item.get("provider") == "SmartTube" and valid_id(video):
                candidates.append((item,video))
        if not candidates:
            return
        metadata = await self.hass.async_add_executor_job(runtime.video_titles.resolve_metadata,[video for _,video in candidates])
        for item,video in candidates:
            value = metadata.get(video,{})
            if value.get("title") and needs_title(item.get("title")):
                item["display_title"] = value["title"]
                item["display_title_source"] = "YouTube Data API"
            if value.get("description") and not item["details"].get("synopsis"):
                item["details"] = dict(item["details"],synopsis=value["description"])
                item["display_synopsis_source"] = "YouTube Data API"

    async def display_titles(self, raw):
        # Same household read boundary as the existing broker endpoint.
        # Never offer a general-purpose Google proxy; only match IDs already
        # observed on configured active sessions or in retained recent history.
        ids = list(dict.fromkeys(raw.split(",")))
        result = {"scope":"video_display","titles":{},"descriptions":{}}
        runtime = self.runtime
        if not runtime or not runtime.video_titles.enabled or not ids or len(ids)>10 or not all(valid_id(i) for i in ids):
            return result
        allowed = set()
        for entity in runtime.devices:
            state = self.hass.states.get(entity)
            if state is None or state.state not in ("playing","paused"):
                continue
            attrs = state.attributes
            stamp = attrs.get("captured_at_ms")
            if (attrs.get("app")=="SmartTube" and attrs.get("video_id_status")=="identified"
                    and needs_title(attrs.get("title")) and isinstance(stamp,(int,float))
                    and -5<=time.time()-stamp/1000<=90 and attrs.get("video_id") in ids):
                allowed.add(attrs["video_id"])
        if runtime.titles and any(i not in allowed for i in ids):
            allowed.update(await self.hass.async_add_executor_job(retained_video_ids,self.history,ids))
        metadata = await self.hass.async_add_executor_job(runtime.video_titles.resolve_metadata,[i for i in ids if i in allowed])
        result["titles"] = {i:value["title"] for i,value in metadata.items() if value.get("title")}
        # Descriptions are history-only and follow the history title opt-in.
        if runtime.titles:
            result["descriptions"] = {i:value["description"] for i,value in metadata.items() if value.get("description")}
        return result

    def close(self):
        self.closed = True
        for task in tuple(self.tasks):
            task.cancel()
