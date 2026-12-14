"""Optional exact-ID display metadata, separate from local playback accounting."""
from collections import OrderedDict
import json
import re
import threading
import time
from urllib.parse import urlencode
from urllib.request import Request, build_opener, HTTPRedirectHandler

VIDEO_ID = re.compile(r"[A-Za-z0-9_-]{11}")
API_KEY = re.compile(r"[A-Za-z0-9_-]{20,200}")
API_URL = "https://www.googleapis.com/youtube/v3/videos"
TTL = 300
ERROR_TTL = 60

def valid_id(value):
    return isinstance(value, str) and VIDEO_ID.fullmatch(value) is not None

def needs_title(value):
    return not isinstance(value, str) or value.strip().casefold() in ("", "ok", "unknown", "unavailable", "none", "...") or value.strip().casefold().startswith("ok — ")

class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None

def fetch_titles(key, ids):
    if not isinstance(key,str) or not API_KEY.fullmatch(key) or not ids or len(ids)>20 or not all(valid_id(i) for i in ids):
        return {}
    query=urlencode({"part":"snippet","id":",".join(ids),"fields":"items(id,snippet(title))"})
    request=Request(API_URL+"?"+query, headers={"X-Goog-Api-Key":key,"Accept":"application/json"})
    with build_opener(NoRedirect()).open(request,timeout=8) as response:
        raw=response.read(128001)
    if len(raw)>128000:
        return {}
    result={}
    for item in json.loads(raw).get("items",[]):
        if not isinstance(item,dict) or item.get("id") not in ids:
            continue
        snippet=item.get("snippet")
        title=snippet.get("title") if isinstance(snippet,dict) else None
        if isinstance(title,str) and 0<len(title.strip())<=300 and not needs_title(title):
            result[item["id"]]=title.strip()
    return result

class VideoTitles:
    """Bounded, process-memory-only cache. Never writes API metadata to history."""
    def __init__(self,key="",enabled=False,fetch=fetch_titles,clock=time.monotonic):
        self.key=key.strip() if isinstance(key,str) else ""
        self.enabled=enabled is True and API_KEY.fullmatch(self.key) is not None
        self.fetch=fetch
        self.clock=clock
        self.cache=OrderedDict()
        self.lock=threading.Lock()
        self.closed=False
        self.calls=[]
    def resolve(self,ids):
        ids=list(dict.fromkeys(i for i in ids if valid_id(i)))[:20]
        if not ids:
            return {}
        with self.lock:
            if self.closed or not self.enabled:
                return {}
            now=self.clock()
            for i,(_,expiry) in list(self.cache.items()):
                if expiry<=now:
                    self.cache.pop(i,None)
            missing=[i for i in ids if i not in self.cache]
            self.calls=[t for t in self.calls if now-t<60]
            if missing and len(self.calls)<6:
                self.calls.append(now)
                try:
                    values=self.fetch(self.key,missing)
                except Exception:
                    values={}
                now=self.clock()
                for i in missing:
                    title=values.get(i)
                    self.cache[i]=(title,now+(TTL if title else ERROR_TTL))
                while len(self.cache)>128:
                    self.cache.popitem(last=False)
            return {i:self.cache[i][0] for i in ids if i in self.cache and self.cache[i][0]}
    def close(self):
        with self.lock:
            self.closed=True
            self.cache.clear()
            self.calls.clear()
            self.key=""
