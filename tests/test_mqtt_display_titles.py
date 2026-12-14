"""Exercise the actual MQTT reply path, not just the WebSocket title resolver."""
import asyncio
import importlib.util
import json
from pathlib import Path
import sys
from types import SimpleNamespace, ModuleType
import unittest
from unittest.mock import patch

ROOT=Path(__file__).resolve().parents[1]/"custom_components/avocardo_history"
def load(name,path):
    spec=importlib.util.spec_from_file_location(name,path)
    module=importlib.util.module_from_spec(spec)
    sys.modules[name]=module
    spec.loader.exec_module(module)
    return module

class MqttTitles(unittest.IsolatedAsyncioTestCase):
    async def test_interactive_response_and_raw_weekly_cache(self):
        sent=[]
        calls=[]
        async def publish(hass,topic,payload,**kwargs):
            sent.append(json.loads(payload))
        async def execute(fn,*args):
            return fn(*args)
        package=ModuleType("mqtt_title_test")
        package.__path__=[str(ROOT)]
        core=ModuleType("homeassistant.core")
        core.callback=lambda fn:fn
        components=ModuleType("homeassistant.components")
        components.mqtt=SimpleNamespace(async_publish=publish)
        ha=ModuleType("homeassistant")
        video="AbCdEf123_-"
        def report(history,query,now,device):
            return {"scope":"household","recent":[
                {"device":"sensor.tv","provider":"SmartTube","title":"OK — Creator","details":{"history_video_id":video}},
                {"device":"sensor.tv","provider":"SmartTube","title":"OK"},
                {"device":"sensor.tv","provider":"Plex","title":"OK","details":{"history_video_id":video}}]}
        overview=ModuleType("mqtt_title_test.overview")
        overview.overview=report
        def resolve(ids):
            calls.append(ids)
            return {video:{"title":"Correct video title","description":"The video description"}}
        with patch.dict(sys.modules,{"mqtt_title_test":package,"homeassistant":ha,
                  "homeassistant.core":core,"homeassistant.components":components,
                  "mqtt_title_test.overview":overview}):
            mod=load("mqtt_title_test.mqtt_overview",ROOT/"mqtt_overview.py")
            obj=mod.HistoryQueries(SimpleNamespace(async_add_executor_job=execute,states={}),object())
            obj.runtime=SimpleNamespace(titles=True,video_titles=SimpleNamespace(enabled=True,resolve_metadata=resolve))
            topic="avocardo/ac_0123456789abcdef/history/result/"+"a"*32
            await obj.respond(topic,{"period":"month"})
            self.assertEqual(sent[-1]["recent"][0]["display_title"],"Correct video title")
            self.assertEqual(sent[-1]["recent"][0]["title"],"OK — Creator")
            self.assertEqual(sent[-1]["recent"][0]["details"]["synopsis"],"The video description")
            self.assertEqual(sent[-1]["recent"][0]["display_synopsis_source"],"YouTube Data API")
            self.assertNotIn("display_title",sent[-1]["recent"][1])
            self.assertNotIn("display_title",sent[-1]["recent"][2])
            await obj.respond(topic,{"period":"week"})
            self.assertNotIn("display_title",sent[-1]["recent"][0])
            self.assertNotIn("synopsis",sent[-1]["recent"][0]["details"])
            self.assertEqual(len(calls),1)
            await obj.respond(topic,{"period":"week","display_titles":"1"})
            self.assertEqual(sent[-1]["recent"][0]["display_title"],"Correct video title")
            obj.runtime.video_titles.enabled=False
            await obj.respond(topic,{"period":"month"})
            self.assertNotIn("display_title",sent[-1]["recent"][0])
