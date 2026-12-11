"""Opt-in device selection and local retention policy."""
import voluptuous as vol
from homeassistant import config_entries
from homeassistant.helpers import selector
from .const import DOMAIN, CONF_DEVICES, CONF_RETENTION, CONF_TITLES, DEFAULT_RETENTION

def form(hass, defaults):
    devices = {s.entity_id: s.name for s in hass.states.async_all("sensor")
               if s.attributes.get("schema_version") == 2 and "captured_at_ms" in s.attributes
               and "session_count" in s.attributes}
    for entity in defaults.get(CONF_DEVICES, []):
        devices.setdefault(entity, entity)
    options = [selector.SelectOptionDict(value=k, label=f"{v} ({k})") for k,v in sorted(devices.items())]
    return vol.Schema({
        vol.Required(CONF_DEVICES, default=defaults.get(CONF_DEVICES, [])):
            selector.SelectSelector(selector.SelectSelectorConfig(options=options, multiple=True, mode=selector.SelectSelectorMode.DROPDOWN)),
        vol.Required(CONF_RETENTION, default=defaults.get(CONF_RETENTION, DEFAULT_RETENTION)): vol.In([30,90,365,730]),
        vol.Required(CONF_TITLES, default=defaults.get(CONF_TITLES, False)): bool,
    })

class ViewmetryConfigFlow(config_entries.ConfigFlow, domain=DOMAIN):
    VERSION = 1
    async def async_step_user(self, user_input=None):
        if self._async_current_entries():
            return self.async_abort(reason="single_instance_allowed")
        errors = {}
        if user_input is not None:
            if not user_input[CONF_DEVICES]: errors["base"] = "no_devices"
            else: return self.async_create_entry(title="AvoCARDo History", data=user_input)
        return self.async_show_form(step_id="user", data_schema=form(self.hass,user_input or {}), errors=errors)

    @staticmethod
    def async_get_options_flow(config_entry):
        return ViewmetryOptionsFlow()

class ViewmetryOptionsFlow(config_entries.OptionsFlow):
    async def async_step_init(self, user_input=None):
        errors = {}
        if user_input is not None:
            if not user_input[CONF_DEVICES]: errors["base"] = "no_devices"
            else: return self.async_create_entry(title="", data=user_input)
        defaults = {**self.config_entry.data, **self.config_entry.options}
        return self.async_show_form(step_id="init", data_schema=form(self.hass,user_input or defaults), errors=errors)
