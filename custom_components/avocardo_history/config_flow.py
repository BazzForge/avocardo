"""Opt-in device selection and local retention policy."""
import voluptuous as vol
import re
from .journal_receiver import ID, ENTITY
from homeassistant import config_entries
from homeassistant.helpers import selector, entity_registry as er
from .const import DOMAIN, CONF_DEVICES, CONF_RETENTION, CONF_TITLES, DEFAULT_RETENTION

def approved_mapping(value, selected):
    mapping={}
    if not isinstance(value,str) or len(value)>4096: raise ValueError("invalid mapping")
    for line in value.splitlines():
        if not line.strip(): continue
        parts=line.split("=")
        if len(parts)!=2: raise ValueError("invalid mapping")
        device,entity=(part.strip() for part in parts)
        if not ID.fullmatch(device) or not ENTITY.fullmatch(entity) or entity not in selected or device in mapping or entity in mapping.values():
            raise ValueError("invalid mapping")
        mapping[device]=entity
    if len(mapping)>16: raise ValueError("too many approved devices")
    return mapping

def device_aliases(value):
    # Presentation only; never change journal enrollment or stored identities.
    if not isinstance(value,str) or len(value)>4096:
        raise ValueError("invalid aliases")
    aliases={}
    for line in value.splitlines():
        if not line.strip():
            continue
        parts=[part.strip() for part in line.split("=")]
        if len(parts)!=2 or not all(ENTITY.fullmatch(part) for part in parts) or parts[0]==parts[1] or parts[0] in aliases:
            raise ValueError("invalid aliases")
        aliases[parts[0]]=parts[1]
    if len(aliases)>32 or set(aliases).intersection(aliases.values()):
        raise ValueError("alias chains or cycles are not supported")
    return aliases

def discover_devices(hass, defaults):
    # Discovery must not depend on current MQTT availability or playback.
    # Only registered AvoCARDo/legacy state sensors match this exact identity.
    devices = {s.entity_id: s.name for s in hass.states.async_all("sensor")
               if s.attributes.get("schema_version") == 2 and "captured_at_ms" in s.attributes
               and "session_count" in s.attributes}
    for entry in er.async_get(hass).entities.values():
        if (entry.domain == "sensor" and entry.platform == "mqtt"
                and re.fullmatch(r"(?:ac|mb)_[0-9a-f]{16}_state", entry.unique_id)
                and entry.disabled_by is None):
            state = hass.states.get(entry.entity_id)
            devices[entry.entity_id] = (state.name if state else entry.name or entry.original_name or entry.entity_id)
    # Retain previously selected devices even if removed or disabled in HA.
    for entity in defaults.get(CONF_DEVICES, []):
        state = hass.states.get(entity)
        devices.setdefault(entity, state.name if state else entity)
    return devices

def form(hass, defaults):
    devices = discover_devices(hass, defaults)
    options = [selector.SelectOptionDict(value=k, label=f"{v} ({k})") for k,v in sorted(devices.items(), key=lambda item: (item[1].casefold(),item[0]))]
    return vol.Schema({
        vol.Required(CONF_DEVICES, default=defaults.get(CONF_DEVICES, [])):
            selector.SelectSelector(selector.SelectSelectorConfig(options=options, multiple=True, mode=selector.SelectSelectorMode.DROPDOWN)),
        vol.Required(CONF_RETENTION, default=defaults.get(CONF_RETENTION, DEFAULT_RETENTION)): vol.In([30,90,365,730]),
        vol.Required(CONF_TITLES, default=defaults.get(CONF_TITLES, False)): bool,
        vol.Optional("install_dashboard", default=defaults.get("install_dashboard", False)): bool,
        vol.Optional("dashboard_sidebar", default=defaults.get("dashboard_sidebar", True)): bool,
        vol.Optional("device_aliases",default=defaults.get("device_aliases","")): selector.TextSelector(selector.TextSelectorConfig(multiline=True)),
        vol.Optional("youtube_history_thumbnails",default=defaults.get("youtube_history_thumbnails",False)): bool,
        vol.Optional("youtube_title_recovery",default=defaults.get("youtube_title_recovery",False)): bool,
        vol.Optional("youtube_title_api_key",default=defaults.get("youtube_title_api_key","")): selector.TextSelector(selector.TextSelectorConfig(type=selector.TextSelectorType.PASSWORD)),
        vol.Optional("tmdb_metadata_recovery",default=defaults.get("tmdb_metadata_recovery",False)): bool,
        vol.Optional("tmdb_api_key",default=defaults.get("tmdb_api_key","")): selector.TextSelector(selector.TextSelectorConfig(type=selector.TextSelectorType.PASSWORD)),
        vol.Optional("offline_devices",default=defaults.get("offline_devices","")): selector.TextSelector(selector.TextSelectorConfig(multiline=True)),
    })

class AvocardoConfigFlow(config_entries.ConfigFlow, domain=DOMAIN):
    VERSION = 1
    async def async_step_user(self, user_input=None):
        if self._async_current_entries():
            return self.async_abort(reason="single_instance_allowed")
        errors = {}
        if user_input is not None:
            if not user_input[CONF_DEVICES]: errors["base"] = "no_devices"
            else:
                try: approved_mapping(user_input.get("offline_devices",""),user_input[CONF_DEVICES])
                except ValueError: errors["base"]="invalid_offline_devices"
                else:
                    try: device_aliases(user_input.get("device_aliases",""))
                    except ValueError: errors["base"]="invalid_device_aliases"
                    else: return self.async_create_entry(title="AvoCARDo History", data=user_input)
        return self.async_show_form(step_id="user", data_schema=form(self.hass,user_input or {}), errors=errors)

    @staticmethod
    def async_get_options_flow(config_entry):
        return AvocardoOptionsFlow()

class AvocardoOptionsFlow(config_entries.OptionsFlow):
    async def async_step_init(self, user_input=None):
        errors = {}
        if user_input is not None:
            if not user_input[CONF_DEVICES]: errors["base"] = "no_devices"
            else:
                try: approved_mapping(user_input.get("offline_devices",""),user_input[CONF_DEVICES])
                except ValueError: errors["base"]="invalid_offline_devices"
                else:
                    try: device_aliases(user_input.get("device_aliases",""))
                    except ValueError: errors["base"]="invalid_device_aliases"
                    else: return self.async_create_entry(title="", data=user_input)
        defaults = {**self.config_entry.data, **self.config_entry.options}
        return self.async_show_form(step_id="init", data_schema=form(self.hass,user_input or defaults), errors=errors)
