"""Real HA runtime smoke test. Run only in a disposable, network-isolated container."""
import asyncio
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import time

from aiohttp import ClientSession
from homeassistant.bootstrap import async_setup_hass
from homeassistant.config_entries import ConfigEntryState, SOURCE_USER
from homeassistant.const import __version__
from homeassistant.runner import RuntimeConfig

DOMAIN = "avocardo_history"
DEVICE = "sensor.avocardo_test_playback"
CONFIG = Path("/config")
async def eventually(predicate, description, timeout=45):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        if predicate():
            return
        await asyncio.sleep(0.2)
    raise AssertionError(description)

async def main():
    assert __version__ == "2026.12.2", __version__
    assert (CONFIG / ".avocardo-disposable-test").is_file()
    assert not (CONFIG / ".storage").exists(), "Not a clean configuration"
    hass = await async_setup_hass(RuntimeConfig(str(CONFIG), skip_pip=True, log_no_color=True))
    assert hass is not None
    try:
        await hass.async_start()
        await hass.async_block_till_done()
        assert not hass.config.recovery_mode, "HA started in recovery mode"
        now = time.time()
        attrs = dict(schema_version=2, session_count=1, app="Plex",
                     title="Synthetic test film", content_type="film", genre="Drama",
                     captured_at_ms=(now-12)*1000, position_ms=1000, speed=1,
                     metadata_source="Android media session")
        hass.states.async_set(DEVICE, "playing", attrs)
        flow = await hass.config_entries.flow.async_init(DOMAIN, context={"source": SOURCE_USER})
        assert flow["type"] == "form", flow["type"]
        result = await hass.config_entries.flow.async_configure(flow["flow_id"], {
            "devices":[DEVICE], "retention_days":30, "track_titles":True,
            "install_dashboard":True, "dashboard_sidebar":True,
            "device_aliases":"", "offline_devices":"",
            "youtube_history_thumbnails":False, "youtube_title_recovery":False,
            "youtube_title_api_key":""
        })
        assert result["type"] == "create_entry", result["type"]
        entry = result["result"]
        await eventually(lambda: entry.state == ConfigEntryState.LOADED, "History failed to load")
        assert DOMAIN in hass.data and entry.entry_id in hass.data[DOMAIN]
        runtime = hass.data[DOMAIN][entry.entry_id]
        assert runtime.healthy and not runtime.video_titles.enabled
        from custom_components.avocardo_history.dashboard_install import _collections, ROUTE, RESOURCE
        from custom_components.avocardo_history.overview import overview
        data, collection = _collections(hass)
        panel = data.dashboards[ROUTE]
        dashboard = await panel.async_load(False)
        item = next(x for x in collection.async_items() if x["url_path"] == ROUTE)
        assert item["require_admin"] and item["show_in_sidebar"]
        assert dashboard["views"][0]["cards"][0]["type"] == "custom:avocardo-history-query-card"
        digest = hashlib.sha256((CONFIG/"custom_components"/DOMAIN/"history-card.js").read_bytes()).hexdigest()
        assert any(x["url"] == RESOURCE+"?v="+digest for x in data.resources.async_items())
        assert "avocardo_history/overview" in hass.data["websocket_api"]
        async with ClientSession() as session:
            async with session.get("http://127.0.0.1:8123"+RESOURCE+"?v="+digest) as response:
                assert response.status == 200, response.status
                assert hashlib.sha256(await response.read()).hexdigest() == digest
        print("PASS: real config flow, administrator dashboard, versioned resource and read API registration", flush=True)
        # Synthetic advancing samples through the installed runtime; no broker,
        # devices or third-party services are used. Avoid crossing midnight.
        stamp = time.time()
        attrs.update(captured_at_ms=(stamp-10)*1000, position_ms=1000)
        await hass.async_add_executor_job(runtime.observe, DEVICE, "playing", attrs, stamp-10)
        attrs = dict(attrs, captured_at_ms=stamp*1000, position_ms=11000)
        credited = await hass.async_add_executor_job(runtime.observe, DEVICE, "playing", attrs, stamp)
        assert credited
        report = await hass.async_add_executor_job(overview, runtime.history, {"period":"all"})
        assert abs(report["seconds"]-10)<0.01, report["seconds"]
        assert report["breakdowns"]["provider"]["Plex"] == 10
        assert report["recent"][0]["title"] == "Synthetic test film"
        print("PASS: installed runtime records and reports synthetic advancing playback", flush=True)
        # User-customised dashboard must survive reload and keep its identity.
        modified = dict(dashboard, title="Synthetic customised dashboard")
        await panel.async_save(modified)
        assert await hass.config_entries.async_reload(entry.entry_id)
        await eventually(lambda: entry.state == ConfigEntryState.LOADED, "History reload failed")
        runtime = hass.data[DOMAIN][entry.entry_id]
        after = await hass.async_add_executor_job(overview, runtime.history, {"period":"all"})
        assert abs(after["seconds"]-report["seconds"])<0.01
        data, collection = _collections(hass)
        assert next(x for x in collection.async_items() if x["url_path"] == ROUTE)["id"] == item["id"]
        assert await data.dashboards[ROUTE].async_load(False) == modified
        assert sum(x["url"].split("?")[0] == RESOURCE for x in data.resources.async_items()) == 1
        print("PASS: reload preserves recorded history, dashboard edits and resource identity", flush=True)
        print("HA_RUNTIME_SMOKE_PASS", flush=True)
    finally:
        await hass.async_stop(force=True)

if __name__ == "__main__":
    asyncio.run(main())
