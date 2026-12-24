"""Regression coverage for permanent history metadata."""
import importlib.util
import json
import sys
import tempfile
import unittest
from datetime import datetime, timezone
from pathlib import Path
from types import SimpleNamespace

path = Path(__file__).resolve().parents[1] / "custom_components/avocardo_history/history.py"
spec = importlib.util.spec_from_file_location("metadata_history_under_test", path)
module = importlib.util.module_from_spec(spec)
sys.modules[spec.name] = module
spec.loader.exec_module(module)


class MetadataRetentionTests(unittest.TestCase):
    def test_channel_metadata_consent(self):
        for app in ("SmartTube", "YouTube"):
            current = SimpleNamespace(kind="video", app=app)
            attrs = {"metadata_source": "Android media session",
                     "history_recording_allowed": True,
                     "artist": "Example Channel",
                     "channel_id": "UC" + "a" * 22}
            details = module.media_details(attrs, current)
            self.assertEqual(details["channel_name"], "Example Channel")
            self.assertEqual(details["channel_id"], attrs["channel_id"])
            self.assertEqual(module.History.artwork_refs(details)["channel_name"], "Example Channel")
            self.assertEqual(module.media_details(dict(attrs, history_recording_allowed=False), current), {})
            invalid = module.media_details(dict(attrs, artist="https://example.com/private", channel_id="bad"), current)
            self.assertNotIn("channel_name", invalid)
            self.assertNotIn("channel_id", invalid)

    def test_retention_migration_and_privacy(self):
        with tempfile.TemporaryDirectory() as folder:
            history = module.History(Path(folder) / "history.sqlite", "UTC", 365, True)
            history.initialize()
            now = datetime.now(timezone.utc)
            with history.connect() as db:
                for i in range(30):
                    key = str(i)
                    db.execute("INSERT INTO daily VALUES (?,?,?,?,?,?,?,?,?)",
                               (now.date().isoformat(), "device", "Plex", "episode", key,
                                key, "Example", 60, now.timestamp() + i))
                    module.History.write_details(db, SimpleNamespace(key=key, ts=now.timestamp()+i),
                        {"release_date": "2026", "cast": "Example Actor", "genres": ["Drama"],
                         "thumbnail_jpeg": "not retained"})
                history.prune_details(db)
                self.assertLessEqual(db.execute("SELECT COUNT(*) FROM recent_details").fetchone()[0], 20)
                self.assertEqual(db.execute("SELECT COUNT(*) FROM artwork_refs").fetchone()[0], 30)
                details = json.loads(db.execute("SELECT details FROM artwork_refs WHERE media_key='0'").fetchone()[0])
                self.assertEqual(details["cast"], "Example Actor")
                self.assertNotIn("thumbnail_jpeg", details)
                db.execute("DELETE FROM daily WHERE media_key='0'")
                history.prune(db, now.timestamp())
                self.assertIsNone(db.execute("SELECT details FROM artwork_refs WHERE media_key='0'").fetchone())
                db.execute("UPDATE artwork_refs SET details=? WHERE media_key='29'",
                           (json.dumps({"poster_url": "https://static.tvmaze.com/example.jpg"}),))
            history.initialize()
            with history.connect() as db:
                details = json.loads(db.execute("SELECT details FROM artwork_refs WHERE media_key='29'").fetchone()[0])
                self.assertIn("poster_url", details)
                self.assertEqual(details["cast"], "Example Actor")
            history.titles = False
            history.initialize()
            with history.connect() as db:
                self.assertEqual(db.execute("SELECT COUNT(*) FROM artwork_refs").fetchone()[0], 0)


if __name__ == "__main__":
    unittest.main()
