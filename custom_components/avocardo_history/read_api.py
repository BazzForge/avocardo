"""Explicitly authorised, read-only overview access. No enrollment or upload RPC."""
import sqlite3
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
    connection.send_result(message["id"], result)

