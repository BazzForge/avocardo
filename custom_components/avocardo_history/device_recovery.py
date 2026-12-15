"""Administrator-approved, short-lived recovery of existing MQTT identities.

The HA entity registry is the persistent directory. Tickets are RAM-only.
This is not a broker fencing mechanism; admins must retire the old client.
"""
import asyncio
import hashlib
import json
import re
import secrets
import time

from aiohttp import web
from homeassistant.components import websocket_api
from homeassistant.components.http import HomeAssistantView
from homeassistant.helpers import entity_registry as er
import voluptuous as vol

from .const import DOMAIN

KEY = DOMAIN + "_device_recovery"
IDENTITY = re.compile(r"(?:ac|mb)_[0-9a-f]{16}")
TOKEN = re.compile(r"[0-9a-f]{64}")
TTL = 180
STALE_MS = 180000
MAX_DEVICES = 64


class Tickets:
    """One outstanding ticket, one successful claim, no persisted secrets."""
    def __init__(self, clock=time.monotonic):
        self.clock = clock
        self.ticket = None
        self.reserved = {}

    def issue(self, ids):
        ids = frozenset(ids)
        if not ids or len(ids) > MAX_DEVICES or not all(IDENTITY.fullmatch(i) for i in ids):
            raise ValueError("Invalid device selection")
        token = secrets.token_hex(32)
        self.ticket = (hashlib.sha256(token.encode()).digest(), self.clock() + TTL, ids)
        return token

    def allowed(self, token):
        if not isinstance(token, str) or not TOKEN.fullmatch(token) or self.ticket is None:
            return frozenset()
        digest, expiry, ids = self.ticket
        if self.clock() >= expiry:
            self.ticket = None
            return frozenset()
        if not secrets.compare_digest(digest, hashlib.sha256(token.encode()).digest()):
            return frozenset()
        return ids

    def available(self, identity):
        now = self.clock()
        self.reserved = {i: expiry for i, expiry in self.reserved.items() if expiry > now}
        return identity not in self.reserved

    def consume(self, token, identity):
        if identity not in self.allowed(token) or not self.available(identity):
            return False
        self.ticket = None
        self.reserved[identity] = self.clock() + 600
        return True


def status(captured, state, now_ms, enrolled, reserved, disabled, reported=None):
    if disabled:
        return "disabled"
    if enrolled:
        return "offline_history_enrolled"
    if reserved:
        return "recently_recovered"
    # HA receipt time also blocks clients whose own clock is incorrect.
    if isinstance(reported, (int, float)) and not now_ms - reported >= STALE_MS:
        return "active"
    if isinstance(captured, (int, float)) and not isinstance(captured, bool):
        # Future timestamps fail closed too.
        if not now_ms - captured >= STALE_MS:
            return "active"
    elif state not in (None, "unknown", "unavailable"):
        return "activity_unknown"
    return "available"


class Recovery:
    def __init__(self, hass):
        self.hass = hass
        self.tickets = Tickets()
        self.lock = asyncio.Lock()

    async def directory(self):
        records = {}
        runtime = list(self.hass.data.get(DOMAIN, {}).values())
        if not runtime or any(r.stopping or r.journal is None for r in runtime):
            raise ValueError("History unavailable")
        now_ms = int(time.time() * 1000)
        for entry in list(er.async_get(self.hass).entities.values()):
            if entry.domain != "sensor" or entry.platform != "mqtt":
                continue
            uid = entry.unique_id
            if not isinstance(uid, str) or not uid.endswith("_state") or not IDENTITY.fullmatch(uid[:-6]):
                continue
            identity = uid[:-6]
            if identity in records:
                records[identity]["status"] = "ambiguous"
                continue
            state = self.hass.states.get(entry.entity_id)
            attrs = state.attributes if state else {}
            enrolled = any(identity in r.approved for r in runtime)
            if not enrolled:
                for r in runtime:
                    if await self.hass.async_add_executor_job(r.journal.identity_enrolled, identity, entry.entity_id):
                        enrolled = True
                        break
            # Re-read activity after the executor call; a fresh heartbeat blocks recovery.
            state = self.hass.states.get(entry.entity_id)
            attrs = state.attributes if state else {}
            now_ms = int(time.time() * 1000)
            name = entry.name or attrs.get("friendly_name") or entry.original_name or entry.entity_id
            name = str(name)[:160]
            name = re.sub(r"\s+(?:AvoCARDo\s+(?:Bridge\s+)?state)$", "", name, flags=re.I)
            records[identity] = {
                "id": identity, "name": name or identity,
                "status": status(attrs.get("captured_at_ms"), state.state if state else None,
                                 now_ms, enrolled, not self.tickets.available(identity),
                                 entry.disabled_by is not None,
                                 getattr(state, "last_reported", state.last_updated).timestamp() * 1000 if state else None),
            }
            if len(records) > MAX_DEVICES:
                raise ValueError("Device directory exceeds supported limit")
        if list(self.hass.data.get(DOMAIN, {}).values()) != runtime or any(r.stopping for r in runtime):
            raise ValueError("History changed")
        return sorted(records.values(), key=lambda d: (d["name"].casefold(), d["id"]))


@websocket_api.websocket_command({vol.Required("type"): "avocardo_history/recovery/list"})
@websocket_api.require_admin
@websocket_api.async_response
async def directory_command(hass, connection, msg):
    try:
        records = await hass.data[KEY].directory()
    except Exception:
        connection.send_error(msg["id"], "unavailable", "Device directory unavailable")
        return
    connection.send_result(msg["id"], {"devices": records})


@websocket_api.websocket_command({
    vol.Required("type"): "avocardo_history/recovery/issue",
    vol.Required("devices"): [str],
    vol.Required("retired"): bool,
})
@websocket_api.require_admin
@websocket_api.async_response
async def issue_command(hass, connection, msg):
    recovery = hass.data[KEY]
    try:
        if msg["retired"] is not True or not 1 <= len(msg["devices"]) <= MAX_DEVICES:
            raise ValueError()
        async with recovery.lock:
            allowed = {d["id"] for d in await recovery.directory() if d["status"] == "available"}
            if not set(msg["devices"]).issubset(allowed):
                raise ValueError()
            token = recovery.tickets.issue(msg["devices"])
    except Exception:
        connection.send_error(msg["id"], "unavailable", "Recovery approval unavailable")
        return
    connection.send_result(msg["id"], {"code": token, "expires_in": TTL})


class RecoveryView(HomeAssistantView):
    # Authentication is the random short-lived bearer capability issued by an
    # authenticated HA administrator; no credentials or token in the URL.
    url = "/api/avocardo_history/v1/device_recovery"
    name = "api:avocardo_history:device_recovery"
    requires_auth = False

    def __init__(self, recovery):
        self.recovery = recovery

    async def post(self, request):
        headers = {"Cache-Control": "no-store"}
        auth = request.headers.get("Authorization", "")
        token = auth[7:] if auth.startswith("Bearer ") else ""
        recovery = self.recovery
        if not recovery.tickets.allowed(token):
            return web.json_response({"error": "unavailable"}, status=403, headers=headers)
        try:
            if request.content_type != "application/json":
                raise ValueError()
            raw = bytearray()
            async with asyncio.timeout(5):
                async for chunk in request.content.iter_chunked(1024):
                    raw.extend(chunk)
                    if len(raw) > 1024:
                        raise ValueError()
            data = json.loads(raw)
            if not isinstance(data, dict):
                raise ValueError()
            async with recovery.lock:
                allowed = recovery.tickets.allowed(token)
                if not allowed:
                    raise ValueError()
                records = [d for d in await recovery.directory() if d["id"] in allowed]
                if data == {"action": "list"}:
                    result = {"devices": records}
                elif set(data) == {"action", "id"} and data["action"] == "claim" and isinstance(data["id"], str):
                    match = next((d for d in records if d["id"] == data["id"] and d["status"] == "available"), None)
                    if match is None or not recovery.tickets.consume(token, match["id"]):
                        raise ValueError()
                    result = {"device": match}
                else:
                    raise ValueError()
            return web.json_response(result, headers=headers)
        except Exception:
            return web.json_response({"error": "unavailable"}, status=400, headers=headers)


def register(hass):
    recovery = hass.data[KEY] = Recovery(hass)
    hass.http.register_view(RecoveryView(recovery))
    websocket_api.async_register_command(hass, directory_command)
    websocket_api.async_register_command(hass, issue_command)
