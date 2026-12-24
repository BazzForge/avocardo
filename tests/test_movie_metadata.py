import importlib.util
import pathlib
import sqlite3
import tempfile
import unittest
from contextlib import contextmanager
from unittest.mock import Mock

spec = importlib.util.spec_from_file_location("movie_metadata", pathlib.Path(__file__).resolve().parents[1] / "custom_components/avocardo_history/movie_metadata.py")
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)

class Store:
    titles = True
    def __init__(self, path):
        self.path = path
    @contextmanager
    def connect(self):
        db = sqlite3.connect(self.path)
        try:
            with db:
                yield db
        finally:
            db.close()

class MovieRecovery(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.store = Store(self.tmp.name + "/test.sqlite")
        with self.store.connect() as db:
            db.execute("CREATE TABLE daily(media_key TEXT, title TEXT, kind TEXT, last_seen REAL)")
            db.execute("CREATE TABLE artwork_refs(media_key TEXT PRIMARY KEY, details TEXT)")
            db.execute("INSERT INTO daily VALUES ('a','Example (2020)','film',1)")
        self.engine = module.MovieMetadata(self.store, "test", True)
        self.match = {"id": 1, "title": "Example", "release_date": "2020-01-01"}
        self.movie = dict(self.match, overview="Synopsis", poster_path="/example.jpg")
    def test_recovery(self):
        self.engine.request = Mock(side_effect=[{"total_pages":1,"results":[self.match]}, self.movie])
        self.engine.recover()
        with self.store.connect() as db:
            raw = db.execute("SELECT details FROM artwork_refs").fetchone()[0]
        self.assertIn("Synopsis", raw)
        self.engine.recover()
        self.assertEqual(self.engine.request.call_count, 2)
    def test_ambiguous(self):
        self.engine.request = Mock(return_value={"total_pages":1,"results":[self.match, self.match]})
        self.engine.recover()
        with self.store.connect() as db:
            self.assertEqual(db.execute("SELECT COUNT(*) FROM artwork_refs").fetchone()[0],0)
    def test_missing_year(self):
        with self.store.connect() as db:
            db.execute("UPDATE daily SET title='Example'")
        self.engine.request = Mock()
        self.engine.recover()
        self.engine.request.assert_not_called()
    def test_disabled(self):
        self.engine.enabled = False
        self.engine.request = Mock()
        self.engine.recover()
        self.engine.request.assert_not_called()
    def test_failure(self):
        self.engine.request = Mock(side_effect=OSError("offline"))
        self.engine.recover()
        self.engine.recover()
        self.assertEqual(self.engine.request.call_count,1)
