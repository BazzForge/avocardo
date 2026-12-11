"""Read-only History requests via the configured MQTT broker; no extra login."""
import json
import re
import sqlite3
from homeassistant.core import callback
from homeassistant.components import mqtt
from .overview import overview

TOPIC = re.compile(r"avocardo/((?:ac|mb)_[0-9a-f]{16})/history/query/([0-9a-f]{32})")

def parse_request(topic, payload, retained=False):
    match = TOPIC.fullmatch(topic)
    if retained or not match or not isinstance(payload, bytes) or len(payload) > 4096:
        raise ValueError("Invalid request")
    query = json.loads(payload)
    if not isinstance(query, dict) or len(query) > 7 or not all(isinstance(value,str) for value in query.values()):
        raise ValueError("Invalid query")
    return "avocardo/" + match[1] + "/history/result/" + match[2], query

class HistoryQueries:
    def __init__(self, hass, history):
        self.hass, self.history = hass, history
        self.tasks = set()
        self.closed = False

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
            result = await self.hass.async_add_executor_job(overview, self.history, query, None, device)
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

    def close(self):
        self.closed = True
        for task in tuple(self.tasks):
            task.cancel()
