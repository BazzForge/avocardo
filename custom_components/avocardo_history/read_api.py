"""Explicitly authorised, read-only overview access. No enrollment or upload RPC."""
import sqlite3
import time
from .video_titles import valid_id, needs_title
from homeassistant.components import websocket_api
import voluptuous as vol

from .const import DOMAIN
from .overview import FIELDS, overview

QUERY = {vol.Optional(key): str for key in ("period", "start", "end", *FIELDS)}


@websocket_api.websocket_command({vol.Required("type"): "avocardo_history/overview",
                                  vol.Optional("entry_id"): str, vol.Optional("query"): QUERY})
@websocket_api.require_admin
@websocket_api.async_response
async def dashboard_overview(hass, connection, message):
    entries = hass.data.get(DOMAIN, {})
    runtime = entries.get(message.get("entry_id")) if "entry_id" in message else next(iter(entries.values()), None)
    if runtime is None:
        connection.send_error(message["id"], "unavailable", "History is unavailable")
        return
    try:
        result = await hass.async_add_executor_job(overview, runtime.history, message.get("query", {}))
    except (ValueError, sqlite3.Error):
        connection.send_error(message["id"], "invalid_query", "History range is invalid or too large")
        return
    # Apply external titles only to the response, never to history accounting/storage.
    recent = result.get("recent",[])
    if runtime.titles and runtime.youtube_history_thumbnails:
        for item in recent:
            video_id = item.get("details",{}).get("history_video_id")
            if item.get("provider") == "SmartTube" and valid_id(video_id):
                item["display_thumbnail"] = "https://i.ytimg.com/vi/"+video_id+"/mqdefault.jpg"
                item["display_thumbnail_source"] = "YouTube"
    candidates = [item for item in recent if item.get("provider") == "SmartTube" and valid_id(item.get("details",{}).get("history_video_id"))]
    if runtime.video_titles.enabled and runtime.titles and candidates:
        ids = [item["details"]["history_video_id"] for item in candidates]
        metadata = await hass.async_add_executor_job(runtime.video_titles.resolve_metadata,ids)
        for item in candidates:
            value = metadata.get(item["details"]["history_video_id"],{})
            if value.get("title") and needs_title(item.get("title")):
                item["display_title"] = value["title"]
                item["display_title_source"] = "YouTube Data API"
            if value.get("description") and not item["details"].get("synopsis"):
                # Response only; older Android clients already display details.synopsis.
                item["details"] = dict(item["details"],synopsis=value["description"])
                item["display_synopsis_source"] = "YouTube Data API"
    connection.send_result(message["id"], result)

@websocket_api.websocket_command({vol.Required("type"): "avocardo_history/live_video_title", vol.Required("entity_id"): str})
@websocket_api.require_admin
@websocket_api.async_response
async def live_video_title(hass,connection,message):
    entity = message["entity_id"]
    runtime = next((r for r in hass.data.get(DOMAIN,{}).values() if entity in r.devices or any(source in r.devices and target == entity for source,target in r.history.aliases.items())),None)
    state = hass.states.get(entity)
    def candidate(value):
        if not value or value.state not in ("playing","paused"):
            return None
        a=value.attributes
        stamp=a.get("captured_at_ms")
        if not isinstance(stamp,(int,float)) or not -5 <= time.time()-stamp/1000 <= 90:
            return None
        if a.get("app")!="SmartTube" or a.get("video_id_status")!="identified" or not needs_title(a.get("title")):
            return None
        video=a.get("video_id")
        return video if valid_id(video) else None
    video=candidate(state)
    result={}
    if runtime and runtime.video_titles.enabled and video:
        names=await hass.async_add_executor_job(runtime.video_titles.resolve,[video])
        if names.get(video) and candidate(hass.states.get(entity))==video:
            result={"video_id":video,"title":names[video],"source":"YouTube Data API","ttl_seconds":300}
    connection.send_result(message["id"],result)

