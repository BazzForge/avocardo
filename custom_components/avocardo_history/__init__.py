"""Local AvoCARDo history integration."""
from __future__ import annotations
import asyncio
from datetime import timedelta
import logging
from pathlib import Path
import time
from homeassistant.const import Platform
from homeassistant.core import callback
from homeassistant.helpers.event import async_track_state_change_event, async_track_time_interval
from homeassistant.helpers.dispatcher import async_dispatcher_send
from .const import DOMAIN, CONF_DEVICES, CONF_RETENTION, CONF_TITLES
from .history import History
from . import history as accounting
from .journal_receiver import JournalReceiver, Refused
from .journal_router import process
from .config_flow import approved_mapping, device_aliases
from .dashboard_install import reconcile_dashboard
from .read_api import dashboard_overview, live_video_title
from .video_titles import VideoTitles
from .movie_metadata import MovieMetadata
from .mqtt_overview import HistoryQueries
from homeassistant.components import websocket_api
from homeassistant.components.http import StaticPathConfig
from homeassistant.components import mqtt

_LOGGER = logging.getLogger(__name__)
PLATFORMS = [Platform.SENSOR]

class Runtime:
    def __init__(self, hass, entry):
        self.hass = hass
        self.signal = f"{DOMAIN}_{entry.entry_id}"
        config = {**entry.data, **entry.options}
        self.devices = set(config[CONF_DEVICES])
        self.titles = config[CONF_TITLES]
        self.history = History(hass.config.path(".storage",f"avocardo_history_{entry.entry_id}.sqlite"),
                               hass.config.time_zone, config[CONF_RETENTION], self.titles)
        self.history.aliases = device_aliases(config.get("device_aliases",""))
        self.approved = approved_mapping(config.get("offline_devices",""),self.devices)
        self.journal = None
        self.queue = asyncio.Queue(maxsize=512)
        self.summary = {}
        self.healthy = True
        self.dropped = 0
        self.task = None
        self.stops = []
        self.stopping = False
        self.queries = HistoryQueries(hass, self.history)
        self.youtube_history_thumbnails = config.get("youtube_history_thumbnails",False) is True
        self.video_titles = VideoTitles(config.get("youtube_title_api_key",""), config.get("youtube_title_recovery",False))
        self.movie_metadata = MovieMetadata(self.history, config.get("tmdb_api_key", ""), config.get("tmdb_metadata_recovery", False))
        self.queries.runtime = self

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
    def journal_message(self, message):
        if message.retain or not isinstance(message.payload,bytes) or len(message.payload)>8192: return
        self.enqueue(("journal",message.topic,message.payload))

    def observe(self, device, state, attrs, received):
        # Journal ownership persists across restart, disabling the option or removing approval.
        if self.journal.owns(device):
            self.history.remember_details(device,state,attrs,received)
            return False
        return self.history.observe(device,state,attrs,received)

    def accept_journal(self, topic, raw):
        return process(self.journal,topic,raw,False,self.approved,self.devices,int(time.time()*1000))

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
                    changed = await self.hass.async_add_executor_job(self.observe,*item[1:])
                    if changed: await self.refresh()
                elif item[0] == "journal":
                    try:
                        topic, payload = await self.hass.async_add_executor_job(self.accept_journal,*item[1:])
                    except Refused:
                        # Untrusted input is never logged, acknowledged or counted.
                        self.dropped += 1
                        continue
                    await mqtt.async_publish(self.hass,topic,payload,qos=1,retain=False,encoding=None)
                    await self.refresh()
                else:
                    # Existing minute maintenance: expire display-only metadata
                    # independently of lookups, without making network requests.
                    await self.hass.async_add_executor_job(self.video_titles.expire)
                    await self.refresh()
            except Exception:
                self.healthy = False
                self.history.previous.clear()
                self.history.sessions.clear()
                _LOGGER.exception("AvoCARDo history storage error")
                async_dispatcher_send(self.hass,self.signal)

    async def stop(self):
        self.stopping = True
        self.queries.close()
        await self.hass.async_add_executor_job(self.video_titles.close)
        for unsub in self.stops: unsub()
        self.stops.clear()
        if self.task:
            await self.queue.put(("stop",))
            await self.task

async def async_setup(hass, config):
    await hass.http.async_register_static_paths([StaticPathConfig(
        "/avocardo-history-assets/history-0110.js", str(Path(__file__).with_name("history-card.js")), False)])
    websocket_api.async_register_command(hass, dashboard_overview)
    websocket_api.async_register_command(hass, live_video_title)
    return True


async def async_setup_entry(hass, entry):
    runtime = Runtime(hass,entry)
    await hass.async_add_executor_job(runtime.history.initialize)
    runtime.journal = await hass.async_add_executor_job(JournalReceiver,runtime.history,accounting)
    await runtime.refresh()
    hass.data.setdefault(DOMAIN,{})[entry.entry_id] = runtime
    await hass.config_entries.async_forward_entry_setups(entry,PLATFORMS)
    runtime.task = entry.async_create_background_task(hass,runtime.run(),"AvoCARDo history writer")
    runtime.stops = [async_track_state_change_event(hass,list(runtime.devices),runtime.changed),
                     async_track_time_interval(hass,runtime.tick,timedelta(seconds=60))]
    async def recover_movies():
        while not runtime.stopping:
            try:
                await hass.async_add_executor_job(runtime.movie_metadata.recover)
            except Exception:
                _LOGGER.warning("AvoCARDo film metadata recovery unavailable")
            await asyncio.sleep(3600)
    if runtime.movie_metadata.enabled:
        entry.async_create_background_task(hass, recover_movies(), "AvoCARDo film metadata recovery")
    # History and its dashboard must still load on systems without an MQTT broker.
    # Subscribe when the configured MQTT client becomes available; retry from the
    # native connection signal without spawning periodic network polling.
    mqtt_stops = []
    mqtt_lock = asyncio.Lock()
    async def attach_mqtt():
        async with mqtt_lock:
            if runtime.stopping or mqtt_stops or not await mqtt.async_wait_for_mqtt_client(hass):
                return
            if runtime.stopping:
                return
            try:
                mqtt_stops.append(await mqtt.async_subscribe(hass, "avocardo/+/history/query/+", runtime.queries.receive, qos=1, encoding=None))
                for device in runtime.approved:
                    base=f"avocardo/{device}/history/v1"
                    for topic in (base+"/hello",base+"/+/record"):
                        mqtt_stops.append(await mqtt.async_subscribe(hass,topic,runtime.journal_message,qos=1,encoding=None))
            except Exception:
                for unsub in mqtt_stops:
                    unsub()
                mqtt_stops.clear()
                _LOGGER.warning("AvoCARDo MQTT History subscriptions unavailable; local accounting remains active")
    @callback
    def connection_changed(connected):
        if connected and not runtime.stopping and not mqtt_stops:
            entry.async_create_background_task(hass,attach_mqtt(),"AvoCARDo MQTT subscription")
    @callback
    def detach_mqtt():
        for unsub in mqtt_stops:
            unsub()
        mqtt_stops.clear()
    runtime.stops.append(mqtt.async_subscribe_connection_status(hass,connection_changed))
    runtime.stops.append(detach_mqtt)
    await attach_mqtt()
    try:
        await reconcile_dashboard(hass, entry, config={**entry.data, **entry.options})
    except Exception as err:
        _LOGGER.warning("AvoCARDo dashboard setup stopped; history recording unaffected (%s)", type(err).__name__)
    entry.async_on_unload(entry.add_update_listener(_reload))
    return True

async def _reload(hass, entry):
    await hass.config_entries.async_reload(entry.entry_id)

async def async_unload_entry(hass, entry):
    if not await hass.config_entries.async_unload_platforms(entry,PLATFORMS): return False
    runtime = hass.data[DOMAIN].pop(entry.entry_id)
    await runtime.stop()
    return True
