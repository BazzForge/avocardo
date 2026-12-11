"""Local AvoCARDo history integration."""
from __future__ import annotations
import asyncio
from datetime import timedelta
import logging
import time
from homeassistant.const import Platform
from homeassistant.core import callback
from homeassistant.helpers.event import async_track_state_change_event, async_track_time_interval
from homeassistant.helpers.dispatcher import async_dispatcher_send
from .const import DOMAIN, CONF_DEVICES, CONF_RETENTION, CONF_TITLES
from .history import History

_LOGGER = logging.getLogger(__name__)
PLATFORMS = [Platform.SENSOR]

class Runtime:
    def __init__(self, hass, entry):
        self.hass = hass
        self.signal = f"{DOMAIN}_{entry.entry_id}"
        config = {**entry.data, **entry.options}
        self.devices = set(config[CONF_DEVICES])
        self.titles = config[CONF_TITLES]
        self.history = History(hass.config.path(".storage",f"viewmetry_history_{entry.entry_id}.sqlite"),
                               hass.config.time_zone, config[CONF_RETENTION], self.titles)
        self.queue = asyncio.Queue(maxsize=512)
        self.summary = {}
        self.healthy = True
        self.dropped = 0
        self.task = None
        self.stops = []
        self.stopping = False

    @callback
    def enqueue(self, item):
        if self.stopping: return
        try: self.queue.put_nowait(item)
        except asyncio.QueueFull:
            self.dropped += 1
            # Drop queued observations and reset anchors to avoid bridging missing transitions.
            while not self.queue.empty():
                self.queue.get_nowait()
            self.queue.put_nowait(("reset",))

    @callback
    def changed(self, event):
        device = event.data["entity_id"]
        state = event.data.get("new_state")
        self.enqueue(("sample",device,state.state if state else "unavailable",
                      dict(state.attributes) if state else {},time.time()))

    @callback
    def tick(self, _now):
        self.enqueue(("refresh",))

    async def refresh(self):
        self.summary = await self.hass.async_add_executor_job(self.history.summary,time.time())
        self.healthy = True
        async_dispatcher_send(self.hass,self.signal)

    async def run(self):
        while True:
            item = await self.queue.get()
            if item[0] == "stop": return
            try:
                if item[0] == "reset":
                    self.history.previous.clear()
                    self.history.sessions.clear()
                elif item[0] == "sample":
                    changed = await self.hass.async_add_executor_job(self.history.observe,*item[1:])
                    if changed: await self.refresh()
                else: await self.refresh()
            except Exception:
                self.healthy = False
                self.history.previous.clear()
                self.history.sessions.clear()
                _LOGGER.exception("AvoCARDo history storage error")
                async_dispatcher_send(self.hass,self.signal)

    async def stop(self):
        self.stopping = True
        for unsub in self.stops: unsub()
        self.stops.clear()
        if self.task:
            await self.queue.put(("stop",))
            await self.task

async def async_setup_entry(hass, entry):
    runtime = Runtime(hass,entry)
    await hass.async_add_executor_job(runtime.history.initialize)
    await runtime.refresh()
    hass.data.setdefault(DOMAIN,{})[entry.entry_id] = runtime
    await hass.config_entries.async_forward_entry_setups(entry,PLATFORMS)
    runtime.task = entry.async_create_background_task(hass,runtime.run(),"AvoCARDo history writer")
    runtime.stops = [async_track_state_change_event(hass,list(runtime.devices),runtime.changed),
                     async_track_time_interval(hass,runtime.tick,timedelta(seconds=60))]
    entry.async_on_unload(entry.add_update_listener(_reload))
    return True

async def _reload(hass, entry):
    await hass.config_entries.async_reload(entry.entry_id)

async def async_unload_entry(hass, entry):
    if not await hass.config_entries.async_unload_platforms(entry,PLATFORMS): return False
    runtime = hass.data[DOMAIN].pop(entry.entry_id)
    await runtime.stop()
    return True

async def async_remove_entry(hass, entry):
    # Removing the integration explicitly deletes its own database, not HA Recorder.
    from pathlib import Path
    path = Path(hass.config.path(".storage",f"viewmetry_history_{entry.entry_id}.sqlite"))
    def remove():
        for suffix in ("","-journal","-wal","-shm"):
            Path(str(path)+suffix).unlink(missing_ok=True)
    await hass.async_add_executor_job(remove)
