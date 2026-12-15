"""Exact-ID title recovery must never write provider data into history."""
import importlib.util
from pathlib import Path
import unittest

spec=importlib.util.spec_from_file_location("video_titles",Path(__file__).resolve().parents[1]/"custom_components/avocardo_history/video_titles.py")
module=importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)

class VideoTitles(unittest.TestCase):
    def test_opt_in_exact_ids_cache_expiry_and_close(self):
        calls=[]
        now=[0]
        def fetch(key,ids):
            calls.append(list(ids))
            return {"AbCdEf123_-":"First video","ZyXwVu987_-":"Second video","other":"Ignored"}
        key="a"*30
        disabled=module.VideoTitles(key,False,fetch,lambda:now[0])
        self.assertEqual(disabled.resolve(["AbCdEf123_-"]),{})
        self.assertEqual(calls,[])
        resolver=module.VideoTitles(key,True,fetch,lambda:now[0])
        self.assertEqual(resolver.resolve(["AbCdEf123_-","ZyXwVu987_-","invalid","AbCdEf123_-"]),{"AbCdEf123_-":"First video","ZyXwVu987_-":"Second video"})
        self.assertEqual(calls,[["AbCdEf123_-","ZyXwVu987_-"]])
        now[0]=100
        self.assertEqual(resolver.resolve(["AbCdEf123_-"]),{"AbCdEf123_-":"First video"})
        self.assertEqual(len(calls),1)
        now[0]=301
        self.assertEqual(resolver.resolve(["AbCdEf123_-"]),{"AbCdEf123_-":"First video"})
        self.assertEqual(len(calls),2)
        resolver.close()
        self.assertEqual(resolver.resolve(["AbCdEf123_-"]),{})
        self.assertEqual(resolver.cache,{})
        self.assertEqual(resolver.key,"")

    def test_description_and_title_share_cache(self):
        calls=[]
        def fetch(key,ids):
            calls.append(ids)
            return {"AbCdEf123_-":{"title":"Video","description":"Line one\nLine two"},"ZyXwVu987_-":{"description":"x"*2500}}
        resolver=module.VideoTitles("a"*30,True,fetch)
        ids=["AbCdEf123_-","ZyXwVu987_-"]
        self.assertEqual(resolver.resolve(ids),{"AbCdEf123_-":"Video"})
        metadata=resolver.resolve_metadata(ids)
        self.assertEqual(metadata["AbCdEf123_-"]["description"],"Line one\nLine two")
        self.assertEqual(len(metadata["ZyXwVu987_-"]["description"]),2400)
        metadata["AbCdEf123_-"]["description"]="changed"
        self.assertEqual(resolver.resolve_metadata(ids)["AbCdEf123_-"]["description"],"Line one\nLine two")
        self.assertEqual(len(calls),1)

    def test_rate_limit_and_negative_cache(self):
        calls=[]
        now=[0]
        def fetch(key,ids):
            calls.append(ids)
            raise OSError("unavailable")
        resolver=module.VideoTitles("a"*30,True,fetch,lambda:now[0])
        for i in range(10):
            self.assertEqual(resolver.resolve(["abcdefghij"+str(i)]),{})
        self.assertEqual(len(calls),6)
        self.assertEqual(resolver.resolve(["abcdefghij0"]),{})
        self.assertEqual(len(calls),6)
        now[0]=61
        self.assertEqual(resolver.resolve(["abcdefghij0"]),{})
        self.assertEqual(len(calls),7)

    def test_idle_maintenance_removes_expired_metadata_without_network(self):
        calls=[]
        now=[0]
        def fetch(key,ids):
            calls.append(list(ids))
            return {"AbCdEf123_-":{"title":"Example","description":"Sample viewing context"}}
        resolver=module.VideoTitles("a"*30,True,fetch,lambda:now[0])
        resolver.resolve_metadata(["AbCdEf123_-","ZyXwVu987_-"])
        self.assertEqual(len(resolver.cache),2)
        now[0]=61
        resolver.expire()
        self.assertEqual(list(resolver.cache),["AbCdEf123_-"])
        self.assertEqual(resolver.calls,[])
        now[0]=300
        resolver.expire()
        self.assertEqual(resolver.cache,{})
        self.assertEqual(len(calls),1)
        resolver.close()
        resolver.expire()
        self.assertEqual(resolver.cache,{})
        self.assertEqual(resolver.key,"")

    def test_placeholder_titles(self):
        for name in (None,"OK"," ok ","OK — Creator","Unknown",""):
            self.assertTrue(module.needs_title(name))
        self.assertFalse(module.needs_title("OK Go DEBUNK"))

if __name__=="__main__":
    unittest.main()
