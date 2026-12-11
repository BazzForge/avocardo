"""Live summary entities. Do not record detailed history attributes in HA Recorder."""
from homeassistant.components.sensor import SensorEntity
from homeassistant.helpers.dispatcher import async_dispatcher_connect
from .const import DOMAIN

async def async_setup_entry(hass,entry,async_add_entities):
    r = hass.data[DOMAIN][entry.entry_id]
    async_add_entities([HistorySensor(r,entry.entry_id,k) for k in ("today","month","year","overview")])

class HistorySensor(SensorEntity):
    _attr_should_poll = False
    _attr_icon = "mdi:play-box-multiple"
    _unrecorded_attributes = frozenset({"apps","devices","types","genres","genres_exclusive","film_genres","tv_genres","unclassified_genre_hours","unclassified_film_hours","unclassified_tv_hours","daily","recent","coverage_start","dropped_observations","title_history_enabled"})
    def __init__(self,runtime,entry_id,key):
        self.runtime = runtime
        self.key = key
        self._attr_unique_id = f"{entry_id}_{key}"
        self._attr_name = f"Viewmetry History {key.title()}"
        if key != "overview": self._attr_native_unit_of_measurement = "h"

    @property
    def available(self): return self.runtime.healthy
    @property
    def native_value(self):
        if self.key == "overview": return "recording" if self.runtime.healthy else "error"
        return self.runtime.summary.get(self.key,{}).get("hours",0)
    @property
    def extra_state_attributes(self):
        data = self.runtime.summary
        if self.key != "overview":
            section = data.get(self.key,{})
            return {**{k:section.get(k,{}) for k in ("apps","devices","types","genres","genres_exclusive","film_genres","tv_genres")}, **{k:section.get(k,0) for k in ("unclassified_genre_hours","unclassified_film_hours","unclassified_tv_hours")}}
        return {"daily":data.get("daily",[]),"recent":data.get("recent",[]),
                "coverage_start":data.get("coverage_start"),"dropped_observations":self.runtime.dropped,
                "title_history_enabled":self.runtime.titles}

    async def async_added_to_hass(self):
        self.async_on_remove(async_dispatcher_connect(self.hass,self.runtime.signal,self.async_write_ha_state))
