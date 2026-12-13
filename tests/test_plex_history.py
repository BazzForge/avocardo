"""Replay synthetic state messages through the shipped history engine."""
import importlib.util
import json
from pathlib import Path
import sqlite3
import sys
import tempfile
import unittest

path = Path(__file__).resolve().parents[1] / "custom_components/avocardo_history/history.py"
spec = importlib.util.spec_from_file_location("plex_history_test_core", path)
core = importlib.util.module_from_spec(spec)
sys.modules[spec.name] = core
spec.loader.exec_module(core)


class PlexHistoryTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.path = Path(temp.name) / "history.sqlite"
        self.history = core.History(self.path, "UTC", 365, False)
        self.history.initialize()

    def send(self, device, second, state, **attributes):
        stamp = 1800000000 + second
        payload = dict(state=state, schema_version=2, captured_at_ms=stamp * 1000, **attributes)
        data = json.loads(json.dumps(payload, allow_nan=False))
        return self.history.observe(device, data.pop("state"), data, stamp)

    def rows(self):
        with sqlite3.connect(self.path) as db:
            return db.execute("SELECT device, kind, sum(seconds) FROM daily GROUP BY device, kind").fetchall()

    def test_unidentified_audio_does_not_contaminate_concurrent_native_history(self):
        for i, (music, movie) in enumerate([(1, 0), (0, 0), (0, 1), (0, 0), (0, 1), (0, 1)]):
            self.assertFalse(self.send("tv", i * 3, "idle", session_count=0,
                plex_audio_probe="anonymous_device_activity", plex_audio_media_count=music + movie,
                plex_audio_music_count=music, plex_audio_movie_count=movie,
                plex_notification_check="no_session_token", android_plex_session_count=0))
            self.send("phone", i * 3, "playing", session_count=1, android_plex_session_count=1,
                      app="Plex", title="Example", content_type="episode", series_name="Series",
                      speed=1, position_ms=i * 3000)
        self.assertEqual(self.rows(), [("phone", "episode", 15)])

    def test_native_pause_resume_and_missing_session_break_the_anchor(self):
        for i, state in enumerate(["playing", "playing", "paused", "playing", "playing",
                                   "idle", "playing", "playing"]):
            if state == "idle":
                self.send("tv", i * 3, state, session_count=0, plex_audio_movie_count=1,
                          plex_notification_check="no_plex_notice")
                continue
            position = [0, 3, 3, 3, 6, 0, 12, 15][i]
            self.send("tv", i * 3, state, session_count=1, android_plex_session_count=1,
                      app="Plex", title="Example", content_type="film", speed=1,
                      position_ms=position * 1000)
        self.assertEqual(self.rows(), [("tv", "film", 9)])
