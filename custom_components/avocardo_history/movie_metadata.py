"""Bounded opt-in TMDB enrichment for retained film identities."""
import json
import re
import time
import unicodedata
from urllib.parse import urlencode
from urllib.request import urlopen

def normalized(value):
    return " ".join(re.findall(r"\w+", unicodedata.normalize("NFKC", value).casefold()))

class MovieMetadata:
    def __init__(self, history, key, enabled):
        self.history = history
        self.key = key.strip() if isinstance(key, str) else ""
        self.enabled = enabled is True and history.titles and bool(self.key)
        self.retry = {}
        self.next_run = 0

    def request(self, path, **params):
        params["api_key"] = self.key
        with urlopen("https://api.themoviedb.org/3/" + path + "?" + urlencode(params), timeout=8) as response:
            return json.loads(response.read(2000000))

    def recover(self):
        now = time.monotonic()
        if not self.enabled or now < self.next_run:
            return
        self.next_run = now + 3600
        with self.history.connect() as db:
            rows = db.execute("""SELECT d.media_key, MIN(d.title), a.details
                FROM daily d LEFT JOIN artwork_refs a ON a.media_key=d.media_key
                WHERE d.kind='film' AND d.title IS NOT NULL
                GROUP BY d.media_key, a.details ORDER BY MAX(d.last_seen) DESC""").fetchall()
        attempted = 0
        for key, title, raw in rows:
            if attempted >= 3:
                break
            details = json.loads(raw) if raw else {}
            if details.get("poster_url") and details.get("release_date") and details.get("synopsis"):
                continue
            if self.retry.get(key, 0) > now:
                continue
            self.retry[key] = now + 86400
            attempted += 1
            try:
                match = re.fullmatch(r"(.+?)\s*\((\d{4})\)", title)
                name = match.group(1) if match else title
                year = match.group(2) if match else str(details.get("release_date", ""))[:4]
                ref = re.fullmatch(r"https://www\.themoviedb\.org/movie/(\d+)(?:-[^/?#]+)?/?", details.get("metadata_url", ""))
                if ref:
                    movie_id = int(ref.group(1))
                else:
                    params = {"query": name, "include_adult": "false"}
                    if year.isdigit() and len(year) == 4:
                        params["year"] = year
                    else:
                        continue  # Never infer a remake's year from viewing date.
                    result = self.request("search/movie", **params)
                    if result.get("total_pages", 0) > 1:
                        continue
                    matches = [m for m in result.get("results", []) if normalized(m.get("title", "")) == normalized(name) and m.get("release_date", "")[:4] == year]
                    if len(matches) != 1:
                        continue
                    movie_id = int(matches[0]["id"])
                movie = self.request("movie/" + str(movie_id), append_to_response="credits")
                if normalized(movie.get("title", "")) != normalized(name):
                    continue
                if year and movie.get("release_date", "")[:4] != year:
                    continue
                credits = movie.get("credits", {})
                poster = movie.get("poster_path") or ""
                fields = {
                    "metadata_url": "https://www.themoviedb.org/movie/" + str(movie_id),
                    "poster_url": "https://image.tmdb.org/t/p/w500" + poster if re.fullmatch(r"/[A-Za-z0-9_.-]+", poster) else "",
                    "source": "TMDB",
                    "release_date": movie.get("release_date"),
                    "synopsis": (movie.get("overview") or "")[:2400],
                    "director": ", ".join(c.get("name", "") for c in credits.get("crew", []) if c.get("job") == "Director")[:240],
                    "cast": ", ".join(c.get("name", "") for c in credits.get("cast", [])[:12])[:600],
                    "genres": [g["name"] for g in movie.get("genres", [])][:12],
                    "rating": movie.get("vote_average"),
                }
                with self.history.connect() as db:
                    db.execute("BEGIN IMMEDIATE")
                    if not db.execute("SELECT 1 FROM daily WHERE media_key=? AND title IS NOT NULL LIMIT 1", (key,)).fetchone():
                        continue
                    row = db.execute("SELECT details FROM artwork_refs WHERE media_key=?", (key,)).fetchone()
                    current = json.loads(row[0]) if row else {}
                    for field, value in fields.items():
                        if value and not current.get(field):
                            current[field] = value
                    db.execute("INSERT OR REPLACE INTO artwork_refs VALUES (?,?)", (key, json.dumps(current)))
            except Exception:
                # Never log request URLs, credentials, or private titles.
                self.next_run = now + 3600
                break
        self.retry = {k: v for k, v in self.retry.items() if v > now}
