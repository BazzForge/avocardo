"""Optional native Lovelace dashboard; preserve user edits and history data."""
from copy import deepcopy
import asyncio
import hashlib
from pathlib import Path

from homeassistant.components import frontend, websocket_api
from homeassistant.components.lovelace import LOVELACE_DATA
from homeassistant.components.lovelace.dashboard import DashboardsCollection
from homeassistant.components.lovelace.resources import ResourceStorageCollection
from homeassistant.helpers.storage import Store

ROUTE = "avocardo-history"
RESOURCE = "/avocardo-history-assets/history-0110.js"
TITLE = "AvoCARDo History"
CANDIDATE = {"title": TITLE, "views":[{"title":"History", "path":"history",
    "icon":"mdi:chart-bar", "type":"panel", "cards":[{"type":"custom:avocardo-history-query-card"}]}]}
LOCK = "avocardo_history_dashboard_lock"

def _collections(hass):
    # HA 2026.12 exposes the actual loaded collection via its bound list command.
    # Do not create a second storage collection or edit .storage files directly.
    handler = hass.data[websocket_api.DOMAIN]["lovelace/dashboards/list"][0]
    collection = getattr(getattr(handler, "__self__", None), "storage_collection", None)
    data = hass.data[LOVELACE_DATA]
    if not isinstance(collection, DashboardsCollection):
        raise RuntimeError("Unsupported dashboard collection")
    return data, collection

async def reconcile_dashboard(hass, entry, config):
    store = Store(hass, 1, "avocardo_history_dashboard_" + entry.entry_id)
    async with hass.data.setdefault(LOCK, asyncio.Lock()):
        receipt = await store.async_load() or {}
        enabled = config.get("install_dashboard", False)
        if not enabled and not receipt.get("id"):
            return
        data, collection = _collections(hass)
        panel = data.dashboards.get(ROUTE)
        item = next((x for x in collection.async_items() if x.get("url_path") == ROUTE), None)
        owned = bool(panel and item and receipt.get("id") == item.get("id") and
                     panel.mode == "storage" and panel.config.get("id") == item["id"])
        if not enabled:
            if owned:
                current = await panel.async_load(False)
                # Do not delete a dashboard the user has customised or renamed.
                if current == receipt.get("config") and item.get("title") == TITLE:
                    await collection.async_delete_item(item["id"])
                    await store.async_remove()
            return
        if (panel or item or frontend.async_panel_exists(hass, ROUTE)) and not owned:
            raise RuntimeError("Dashboard route already exists; left unchanged")
        resources = data.resources
        # Content identity, not merely a release label: even a rebuilt candidate
        # must invalidate cached modules. Read the local packaged asset off-loop.
        asset = Path(__file__).with_name("history-card.js")
        digest = await hass.async_add_executor_job(lambda: hashlib.sha256(asset.read_bytes()).hexdigest())
        versioned_resource = RESOURCE + "?v=" + digest
        if isinstance(resources, ResourceStorageCollection):
            await resources.async_get_info()
            matching = [x for x in resources.async_items() if x.get("url", "").split("?", 1)[0] == RESOURCE]
            if matching and (len(matching) != 1 or matching[0].get("type") != "module"):
                raise RuntimeError("Resource conflict")
            if not matching:
                await resources.async_create_item({"url":versioned_resource, "res_type":"module"})
            elif matching[0]["url"] != versioned_resource:
                await resources.async_update_item(matching[0]["id"], {"url":versioned_resource, "res_type":"module"})
        elif not any(x.get("url")==versioned_resource and x.get("type")=="module" for x in resources.async_items()):
            raise RuntimeError("Register the packaged module in YAML resources first")
        sidebar = bool(config.get("dashboard_sidebar", True))
        if owned:
            if item.get("show_in_sidebar") != sidebar:
                await collection.async_update_item(item["id"], {"show_in_sidebar":sidebar})
            return
        created = await collection.async_create_item({"url_path":ROUTE, "title":TITLE,
            "icon":"mdi:chart-bar", "show_in_sidebar":sidebar, "require_admin":True})
        try:
            panel = data.dashboards[ROUTE]
            await panel.async_save(deepcopy(CANDIDATE))
            if await panel.async_load(False) != CANDIDATE:
                raise RuntimeError("Dashboard readback mismatch")
            await store.async_save({"id":created["id"], "config":deepcopy(CANDIDATE)})
        except Exception:
            # This ID was created in this call; never delete a pre-existing dashboard.
            await collection.async_delete_item(created["id"])
            raise
