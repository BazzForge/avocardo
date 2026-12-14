"""Regression tests for local SmartTube thumbnail retention."""
import base64
import importlib.util
import sys
import unittest
from pathlib import Path
from types import SimpleNamespace

spec = importlib.util.spec_from_file_location("smarttube_history_core", Path(__file__).resolve().parents[1] / "custom_components/avocardo_history/history.py")
core = importlib.util.module_from_spec(spec)
sys.modules[spec.name] = core
spec.loader.exec_module(core)
IMAGE = "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAA4KCw0LCQ4NDA0QDw4RFiQXFhQUFiwgIRokNC43NjMuMjI6QVNGOj1OPjIySGJJTlZYXV5dOEVmbWVabFNbXVn/2wBDAQ8QEBYTFioXFypZOzI7WVlZWVlZWVlZWVlZWVlZWVlZWVlZWVlZWVlZWVlZWVlZWVlZWVlZWVlZWVlZWVlZWVn/wAARCAA2AGADASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwDFooorM4wooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKAP/Z"

class SmartTubeArtwork(unittest.TestCase):
    def setUp(self):
        self.current = SimpleNamespace(kind="video", app="SmartTube")
        self.attrs = {"metadata_source":"Android media session", "artwork_source":"Android media notification", "history_recording_allowed":True, "history_thumbnail_jpeg":IMAGE}

    def test_landscape_fixture(self):
        self.assertTrue(core.small_landscape_jpeg(base64.b64decode(IMAGE)))
        self.assertEqual(core.media_details(self.attrs,self.current),{"source":"Local SmartTube artwork","thumbnail_jpeg":IMAGE})
        self.assertEqual(core.media_details(dict(self.attrs,artwork_source="Android media session"),self.current)["thumbnail_jpeg"],IMAGE)

    def test_no_external_or_unconsented_artwork(self):
        for attrs in (dict(self.attrs,history_recording_allowed=False),dict(self.attrs,metadata_source="YouTube API"),dict(self.attrs,artwork_source="YouTube thumbnail"),dict(self.attrs,history_thumbnail_jpeg="https://i.ytimg.com/example"),dict(self.attrs,history_thumbnail_jpeg="A"*10928)):
            self.assertEqual(core.media_details(attrs,self.current),{})
        self.assertEqual(core.media_details(self.attrs,SimpleNamespace(kind="video",app="Grayjay")),{})

    def test_invalid_or_oversize_image(self):
        raw=bytearray(base64.b64decode(IMAGE))
        frame=raw.index(b"\xff\xc0")
        raw[frame+7:frame+9]=(4096).to_bytes(2,"big")
        self.assertFalse(core.small_landscape_jpeg(bytes(raw)))
        self.assertEqual(core.media_details(dict(self.attrs,history_thumbnail_jpeg=base64.b64encode(raw).decode()),self.current),{})
        self.assertFalse(core.small_landscape_jpeg(b"\xff\xd8\xff\xd9"))
        self.assertFalse(core.small_landscape_jpeg(b"not an image"))
