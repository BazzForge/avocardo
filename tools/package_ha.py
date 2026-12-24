#!/usr/bin/env python3
"""Build narrowly scoped experimental HA distribution trees from one git commit.

No network, credentials, source checkout modification or publication.
"""
import argparse
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import re
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
HISTORY = "custom_components/avocardo_history/"
HISTORY_MIN_HA = "2026.12.2"
PLAYER_FILENAME = "avocardo-now-playing.js"
NOTICE_FILES = ("LICENSE", "NOTICE", "THIRD_PARTY_NOTICES.md", "docs/licensing-review.md")
HISTORY_REQUIRED = ("__init__.py", "config_flow.py", "const.py", "dashboard_install.py",
                    "history-card.js", "history.py", "journal_receiver.py", "journal_router.py",
                    "manifest.json", "mqtt_overview.py", "overview.py", "read_api.py", "sensor.py",
                    "strings.json", "translations/en.json", "video_titles.py", "brand/icon.png")
                    "strings.json", "translations/en.json", "movie_metadata.py", "brand/icon.png")
def git(*args):
    return subprocess.check_output(["git", "-C", str(ROOT), *args])

def digest(data):
    return hashlib.sha256(data).hexdigest()

def safe_name(name):
    p = PurePosixPath(name)
    return bool(name) and not p.is_absolute() and ".." not in p.parts and "\\" not in name

def zip_bytes(files):
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for name, data in sorted(files.items()):
            if not safe_name(name):
                raise ValueError("Unsafe archive member")
            info = zipfile.ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            info.create_system = 3
            info.external_attr = 0o100644 << 16
            z.writestr(info, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)
    return out.getvalue()

def json_bytes(value):
    return (json.dumps(value, sort_keys=True, indent=2) + "\n").encode()

def validate_repository_tree(files, kind):
    """Local structural preflight, not official HACS/Marketplace validation."""
    metadata = json.loads(files["hacs.json"])
    if not isinstance(metadata.get("name"), str) or not metadata["name"].strip():
        raise ValueError("Missing Marketplace name")
    if not files.get("README.md") or not set(NOTICE_FILES).issubset(files):
        raise ValueError("Missing documentation or notices")
    if metadata.get("render_readme") is not True or metadata.get("zip_release", False) or metadata.get("content_in_root", False):
        raise ValueError("Unexpected distribution layout")
    if kind == "history":
        domains = {p.split("/")[1] for p in files if p.startswith("custom_components/")}
        if domains != {"avocardo_history"} or any(p.startswith("dist/") for p in files):
            raise ValueError("Expected a single branded integration")
        if metadata.get("homeassistant") != HISTORY_MIN_HA or "filename" in metadata:
            raise ValueError("Unexpected History compatibility metadata")
        manifest = json.loads(files[HISTORY + "manifest.json"])
        for key in ("domain", "name", "documentation", "issue_tracker", "version"):
            if not isinstance(manifest.get(key), str) or not manifest[key].strip():
                raise ValueError("Missing integration manifest field: " + key)
        if manifest["domain"] != "avocardo_history" or not re.fullmatch(r"\d+\.\d+\.\d+", manifest["version"]):
            raise ValueError("Invalid integration manifest")
        owners = manifest.get("codeowners")
        if not isinstance(owners, list) or not owners or not all(isinstance(x, str) and x.startswith("@") for x in owners):
            raise ValueError("Missing integration codeowners")
        for key in ("documentation", "issue_tracker"):
            if not manifest[key].startswith("https://github.com/BazzForge/avocardo/"):
                raise ValueError("Unexpected upstream support link")
        if {p for p in files if p.startswith(HISTORY)} != {HISTORY + n for n in HISTORY_REQUIRED}:
            raise ValueError("Incomplete or unexpected integration inventory")
    elif kind == "player":
        if any(p.startswith("custom_components/") for p in files):
            raise ValueError("Dashboard package contains integration")
        if metadata.get("filename") != PLAYER_FILENAME:
            raise ValueError("Dashboard filename mismatch")
        if {p for p in files if p.startswith("dist/") and p.endswith(".js")} != {"dist/" + PLAYER_FILENAME}:
            raise ValueError("Expected one dashboard module")
        if not files.get("dist/attribution/youtube.svg"):
            raise ValueError("Missing attribution asset")
    else:
        raise ValueError("Unknown repository type")
    allowed_root = set(NOTICE_FILES) | {"SOURCE.json", "hacs.json", "README.md"}
    prefix = HISTORY if kind == "history" else "dist/"
    if any(not safe_name(p) or (p not in allowed_root and not p.startswith(prefix)) for p in files):
        raise ValueError("Unexpected repository member")

def packages(read, names, commit):
    if not re.fullmatch(r"[0-9a-f]{40}", commit):
        raise ValueError("Invalid source commit")
    version = re.search(r"versionName '([0-9]+\.[0-9]+\.[0-9]+)'", read("app/build.gradle").decode()).group(1)
    shared = {name: read(name) for name in NOTICE_FILES}
    shared["SOURCE.json"] = (json.dumps({"repository":"https://github.com/BazzForge/avocardo",
                                          "commit":commit,"buddy_version":version,
                                          "status":"experimental; catalogue not validated"},
                                         sort_keys=True, indent=2) + "\n").encode()
    history = dict(shared)
    # Only tracked, known runtime files in the branded domain. Fail closed when
    # a new runtime file is introduced, so its distribution is reviewed explicitly.
    expected = {HISTORY + name for name in HISTORY_REQUIRED}
    actual = {name for name in names if name.startswith(HISTORY)}
    if actual != expected:
        raise ValueError("Review integration file inventory: " + repr(sorted(actual ^ expected)))
    history.update({name: read(name) for name in sorted(expected)})
    manifest = json.loads(history[HISTORY + "manifest.json"])
    if manifest["domain"] != "avocardo_history" or not re.fullmatch(r"\d+\.\d+\.\d+", manifest["version"]):
        raise ValueError("Invalid integration manifest")
    history["hacs.json"] = json_bytes({"name": "AvoCARDo History", "render_readme": True,
                                      "homeassistant": HISTORY_MIN_HA})
    history["README.md"] = (
        "# AvoCARDo History\n\nExperimental package, not an approved HACS listing.\n\n"
        "Manual install: copy custom_components/avocardo_history into your Home Assistant "
        "configuration directory. Back up first; restart and add AvoCARDo History. "
        "Never run the legacy and branded integrations against the same sensors.\n\n"
        "Full setup: https://github.com/BazzForge/avocardo/blob/main/docs/home-assistant-install.md\n"
        "Support: https://github.com/BazzForge/avocardo/issues\n"
    ).encode()
    player = dict(shared)
    # Keep the original custom element registration for existing dashboards.
    player["dist/" + PLAYER_FILENAME] = read("home-assistant-card/viewmetry-card.js")
    player["dist/attribution/youtube.svg"] = read("home-assistant-card/attribution/youtube.svg")
    player["hacs.json"] = json_bytes({"name": "AvoCARDo Now Playing", "render_readme": True,
                                     "filename": PLAYER_FILENAME})
    player["README.md"] = (
        "# AvoCARDo Now Playing\n\nExperimental package, not an approved HACS listing.\n\n"
        "Manual install: copy dist/avocardo-now-playing.js to your Home Assistant www directory "
        "and register that file as a JavaScript module. Replace the old resource instead of "
        "registering both. The card type remains custom:media-bridge-card.\n\n"
        "Full setup: https://github.com/BazzForge/avocardo/blob/main/docs/home-assistant-install.md\n"
        "Support: https://github.com/BazzForge/avocardo/issues\n"
    ).encode()
    validate_repository_tree(history, "history")
    validate_repository_tree(player, "player")
    return {f"AvoCARDo-History-{manifest['version']}.zip": zip_bytes(history),
            f"AvoCARDo-Now-Playing-{version}.zip": zip_bytes(player)}

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--commit", default="HEAD")
    args = parser.parse_args()
    commit = git("rev-parse", "--verify", args.commit + "^{commit}").decode().strip()
    names = git("ls-tree", "-r", "--name-only", "-z", commit).decode().rstrip("\0").split("\0")
    def read(name):
        if not safe_name(name) or name not in names:
            raise ValueError("Unexpected source member: " + name)
        return git("show", commit + ":" + name)
    outputs = packages(read, names, commit)
    args.output.mkdir(parents=True, exist_ok=True)
    for name, data in outputs.items():
        (args.output / name).write_bytes(data)
    (args.output / "SHA256SUMS").write_text("".join(
        f"{digest(data)}  {name}\n" for name, data in sorted(outputs.items())), encoding="ascii")
    print("Generated two experimental HA packages from", commit)

if __name__ == "__main__":
    main()
