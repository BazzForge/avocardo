"""Real HA runtime smoke test. Run only in a disposable, network-isolated container."""
import asyncio
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import time
import sys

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

async def recovery_smoke(hass):
    # The immutable old upgrade fixture predates this feature.
    if not (CONFIG/"custom_components"/DOMAIN/"device_recovery.py").is_file():
        return
    from custom_components.avocardo_history.device_recovery import KEY, Tickets, status
    from homeassistant.helpers import entity_registry as er
    assert "avocardo_history/recovery/list" in hass.data["websocket_api"]
    assert "avocardo_history/recovery/issue" in hass.data["websocket_api"]
    clock = [0]
    tickets = Tickets(lambda: clock[0])
    a, b = "ac_0123456789abcdef", "mb_0123456789abcdef"
    token = tickets.issue([a,b])
    assert tickets.allowed(token) == {a,b}
    assert not tickets.allowed("0"*64)
    assert not tickets.consume(token,"ac_1111111111111111")
    assert tickets.consume(token,a) and not tickets.consume(token,b)
    assert not tickets.available(a)
    token = tickets.issue([b])
    clock[0] = 180
    assert not tickets.allowed(token)
    assert status(1,"idle",200000,False,False,False,199999) == "active"
    assert status(1,"idle",200000,True,False,False) == "offline_history_enrolled"
    assert status(1,"idle",200000,False,True,False) == "recently_recovered"
    assert status(1,"idle",200000,False,False,True) == "disabled"
    assert status(1,"idle",200000,False,False,False) == "available"
    registry = er.async_get(hass)
    entry = registry.async_get_or_create("sensor","mqtt",a+"_state",
        suggested_object_id="avocardo_recovery_test", original_name="Synthetic recovery device")
    await hass.async_block_till_done()
    hass.states.async_remove(entry.entity_id)
    recovery = hass.data[KEY]
    endpoint = "http://127.0.0.1:8123/api/avocardo_history/v1/device_recovery"
    try:
        rows = await recovery.directory()
        assert any(d["id"] == a and d["status"] == "available" for d in rows), rows
        # Use only the disposable local HTTP endpoint; Buddy requires HTTPS.
        async with ClientSession() as session:
            async with session.post(endpoint,json={"action":"list"}) as response:
                assert response.status == 403, response.status
            token = recovery.tickets.issue([a])
            headers = {"Authorization":"Bearer "+token}
            async with session.post(endpoint,json={"action":"list"},headers=headers) as response:
                assert response.status == 200, response.status
                assert response.headers["Cache-Control"] == "no-store"
                rows = (await response.json())["devices"]
                assert len(rows)==1 and rows[0]["id"]==a
                assert set(rows[0])=={"id","name","status"}
            hass.states.async_set(entry.entity_id,"idle",{"captured_at_ms":time.time()*1000})
            async with session.post(endpoint,json={"action":"claim","id":a},headers=headers) as response:
                assert response.status == 400, response.status
            hass.states.async_remove(entry.entity_id)
            async with session.post(endpoint,json={"action":"claim","id":a},headers=headers) as response:
                assert response.status == 200, response.status
                assert (await response.json())["device"]["id"] == a
            async with session.post(endpoint,json={"action":"claim","id":a},headers=headers) as response:
                assert response.status == 403, response.status
    finally:
        hass.states.async_remove(entry.entity_id)
        registry.async_remove(entry.entity_id)
    print("PASS: device directory, capability scope, expiry, active refusal and single-use claim", flush=True)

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
        await recovery_smoke(hass)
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
        resource = next(x for x in data.resources.async_items() if x["url"].split("?")[0] == RESOURCE)
        # This fixture is written only inside the disposable configuration.
        # It is deliberately independent of the SQLite and Lovelace stores.
        (CONFIG / ".avocardo-upgrade-fixture.json").write_text(json.dumps({
            "entry_id": entry.entry_id,
            "entry_data": dict(entry.data),
            "entry_options": dict(entry.options),
            "seconds": after["seconds"],
            "provider": after["breakdowns"]["provider"],
            "title": after["recent"][0]["title"],
            "dashboard": modified,
            "dashboard_id": item["id"],
            "resource_id": resource["id"],
        }, sort_keys=True))
        print("HA_RUNTIME_SMOKE_PASS", flush=True)
    finally:
        await hass.async_stop(force=True)

async def verify_upgrade():
    assert __version__ == "2026.12.2", __version__
    assert (CONFIG / ".avocardo-disposable-test").is_file()
    assert (CONFIG / ".storage").is_dir(), "No prior configuration to upgrade"
    fixture = json.loads((CONFIG / ".avocardo-upgrade-fixture.json").read_text())
    hass = await async_setup_hass(RuntimeConfig(str(CONFIG), skip_pip=True, log_no_color=True))
    assert hass is not None
    try:
        await hass.async_start()
        await hass.async_block_till_done()
        assert not hass.config.recovery_mode
        entries = hass.config_entries.async_entries(DOMAIN)
        assert len(entries) == 1, "Upgrade duplicated or lost the entry"
        entry = entries[0]
        assert entry.entry_id == fixture["entry_id"]
        assert dict(entry.data) == fixture["entry_data"]
        assert dict(entry.options) == fixture["entry_options"]
        await eventually(lambda: entry.state == ConfigEntryState.LOADED, "Upgraded History failed to load")
        runtime = hass.data[DOMAIN][entry.entry_id]
        assert runtime.healthy and not runtime.video_titles.enabled
        from custom_components.avocardo_history.dashboard_install import _collections, ROUTE, RESOURCE
        from custom_components.avocardo_history.overview import overview
        report = await hass.async_add_executor_job(overview, runtime.history, {"period":"all"})
        assert abs(report["seconds"] - fixture["seconds"]) < 0.01
        assert report["breakdowns"]["provider"] == fixture["provider"]
        assert report["recent"][0]["title"] == fixture["title"]
        data, collection = _collections(hass)
        items = [x for x in collection.async_items() if x["url_path"] == ROUTE]
        assert len(items) == 1
        assert items[0]["id"] == fixture["dashboard_id"]
        assert items[0]["require_admin"] and items[0]["show_in_sidebar"]
        assert await data.dashboards[ROUTE].async_load(False) == fixture["dashboard"]
        resources = [x for x in data.resources.async_items() if x["url"].split("?")[0] == RESOURCE]
        assert len(resources) == 1 and resources[0]["id"] == fixture["resource_id"]
        digest = hashlib.sha256((CONFIG/"custom_components"/DOMAIN/"history-card.js").read_bytes()).hexdigest()
        assert resources[0]["url"] == RESOURCE+"?v="+digest
        async with ClientSession() as session:
            async with session.get("http://127.0.0.1:8123"+RESOURCE+"?v="+digest) as response:
                assert response.status == 200
                assert hashlib.sha256(await response.read()).hexdigest() == digest
        await recovery_smoke(hass)
        print("HA_UPGRADE_SMOKE_PASS: entry, settings, recorded history, dashboard and resource preserved", flush=True)
    finally:
        await hass.async_stop(force=True)


if __name__ == "__main__":
    if sys.argv[1:] == ["--verify-upgrade"]:
        asyncio.run(verify_upgrade())
    elif not sys.argv[1:]:
        asyncio.run(main())
    else:
        raise SystemExit("Usage: ha_runtime_smoke.py [--verify-upgrade]")
