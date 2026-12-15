#!/usr/bin/env python3
"""Check the unsigned CI artifact against the exact candidate source.

This is an integrity preflight, not signing verification or device acceptance.
"""
import argparse
import json
from pathlib import Path
import re
import zipfile

ROOT = Path(__file__).resolve().parents[1]
LEGAL = ("LICENSE", "NOTICE", "THIRD_PARTY_NOTICES.md")
DASHBOARD = ("index.html", "adapter.js", "history-card.js")


def expected_assets(root):
    result = {f"assets/legal/{name}": (root / name).read_bytes() for name in LEGAL}
    assets = root / "app/src/main/assets"
    for name in DASHBOARD:
        result[f"assets/history-dashboard/{name}"] = (assets / "history-dashboard" / name).read_bytes()
    notes = (assets / "release-notes.json").read_bytes()
    gradle = (root / "app/build.gradle").read_text(encoding="utf-8")
    version = re.search(r"versionName '([0-9]+\.[0-9]+\.[0-9]+)'", gradle)
    if not version:
        raise ValueError("Missing app version")
    entries = json.loads(notes).get(version.group(1))
    if not isinstance(entries, list) or not entries or not all(isinstance(x, str) and 0 < len(x.strip()) <= 300 for x in entries):
        raise ValueError("Missing or invalid candidate release notes")
    result["assets/release-notes.json"] = notes
    return result


def verify(apk, root=ROOT):
    expected = expected_assets(root)
    with zipfile.ZipFile(apk) as archive:
        names = archive.namelist()
        if len(set(names)) != len(names):
            raise ValueError("Duplicate APK entries")
        if archive.testzip() is not None:
            raise ValueError("Corrupt APK entry")
        if not {"AndroidManifest.xml", "classes.dex"}.issubset(names):
            raise ValueError("Missing APK runtime entry")
        for name, data in expected.items():
            if name not in names or archive.read(name) != data:
                raise ValueError("Candidate asset differs: " + name)
    return len(expected)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    args = parser.parse_args()
    count = verify(args.apk)
    print(f"PASS: APK archive and {count} embedded assets match candidate source")


if __name__ == "__main__":
    main()
