"""Inventory embedded notices in resolved JAR/AAR artifacts. No licence guessing.
This is a review aid, not a complete distribution notice bundle."""
import hashlib
import io
import json
from pathlib import Path
import re
import sys
import zipfile

index, destination = map(Path, sys.argv[1:3])
destination.mkdir(parents=True, exist_ok=True)
report = []
notice_name = re.compile(r"^(LICENSE|LICENCE|NOTICE|COPYING|COPYRIGHT|DEPENDENCIES)([._-].*)?$", re.I)

def scan(z, prefix, directory, found):
    for member in sorted(z.namelist()):
        info = z.getinfo(member)
        if info.is_dir():
            continue
        name = member.rsplit("/", 1)[-1]
        if notice_name.fullmatch(name):
            if info.file_size > 4 * 1024 * 1024:
                found.append({"entry": prefix + member, "status": "oversize-review-required"})
                continue
            data = z.read(member)
            key = hashlib.sha256(data).hexdigest()
            target = directory / (key[:16] + "-" + re.sub(r"[^A-Za-z0-9._-]", "_", name))
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(data)
            found.append({"entry": prefix + member, "file": target.relative_to(destination).as_posix(), "sha256": key})
        elif name.lower().endswith(".jar") and not prefix:
            if info.file_size > 64 * 1024 * 1024:
                found.append({"entry": member, "status": "nested-jar-review-required"})
                continue
            with zipfile.ZipFile(io.BytesIO(z.read(member))) as nested:
                scan(nested, member + "!/", directory, found)

def artifact_digest(path):
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()

for item in json.loads(index.read_text()):
    coordinate = item["coordinate"]
    artifact = Path(item["path"])
    directory = destination / re.sub(r"[^A-Za-z0-9._-]", "_", coordinate)
    found = []
    if artifact.suffix.lower() in (".aar", ".jar", ".zip"):
        with zipfile.ZipFile(artifact) as archive:
            scan(archive, "", directory, found)
    report.append({"coordinate": coordinate, "artifact": artifact.name,
                   "sha256": artifact_digest(artifact), "bytes": artifact.stat().st_size,
                   "embedded_notices": found,
                   "status": "review-embedded-notices" if found else "obtain-upstream-licence-and-notices"})
(destination / "inventory.json").write_text(json.dumps(report, indent=2) + "\n")
lines = ["# Resolved runtime artifact notice inventory", "", "Embedded files only; every artifact requires human review.", ""]
for item in report:
    lines.append("- " + item["coordinate"] + " — " + item["artifact"] + " — " + item["status"] + " (" + str(len(item["embedded_notices"])) + " entries)")
(destination / "inventory.md").write_text("\n".join(lines) + "\n")
print("\n".join(lines))
print("Artifact count:", len(report))
assert report, "Empty runtime artifact inventory"
