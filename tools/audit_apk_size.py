#!/usr/bin/env python3
"""Measure the actual unsigned APK bytes and preserve critical embedded data."""
import argparse
from collections import defaultdict
from pathlib import Path
import zipfile

# ART profiles describe the actual DEX layout; R8 legitimately regenerates them.
PROFILES = {"assets/dexopt/baseline.prof", "assets/dexopt/baseline.profm"}
SERVICE_PREFIX = "META-INF/services/org.eclipse.paho"

def providers(payload):
    # Java ServiceLoader ignores comments and blank lines. Preserve exact order
    # and provider class names; do not treat removing a provider as acceptable.
    return tuple(line for raw in payload.decode("utf-8").splitlines()
                 if (line := raw.split("#", 1)[0].strip()))

def inventory(path):
    categories = defaultdict(int)
    with zipfile.ZipFile(path) as archive:
        assert archive.testzip() is None, "APK CRC failure"
        for e in archive.infolist():
            name = e.filename
            category = ("DEX" if name.startswith("classes") and name.endswith(".dex") else
                        "Android resources" if name.startswith("res/") or name == "resources.arsc" else
                        "App assets" if name.startswith("assets/") else
                        "Native libraries" if name.startswith("lib/") else "Other")
            categories[category] += e.compress_size
        # Existing local History UI, release notes, offline licences and Paho
        # service/logging resources must still be present with identical bytes.
        protected = {n: archive.read(n) for n in archive.namelist()
                     if not n.endswith("/") and n not in PROFILES and
                        (n.startswith("assets/") or n.startswith("org/eclipse/paho/"))}
        services = {n: providers(archive.read(n)) for n in archive.namelist()
                    if n.startswith(SERVICE_PREFIX) and not n.endswith("/")}
        profiles = {n for n in archive.namelist() if n in PROFILES and archive.getinfo(n).file_size > 0}
    return categories, protected, services, profiles

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("baseline", type=Path)
    parser.add_argument("candidate", type=Path)
    args = parser.parse_args()
    before, before_assets, before_services, before_profiles = inventory(args.baseline)
    after, after_assets, after_services, after_profiles = inventory(args.candidate)
    baseline, candidate = args.baseline.stat().st_size, args.candidate.stat().st_size
    print(f"APK_SIZE_BASELINE_BYTES={baseline}")
    print(f"APK_SIZE_OPTIMIZED_BYTES={candidate}")
    print(f"APK_SIZE_SAVED_BYTES={baseline-candidate}")
    print(f"APK_SIZE_SAVED_PERCENT={(baseline-candidate)*100/baseline:.2f}")
    for name in sorted(before.keys() | after.keys()):
        print(f"{name}: {before[name]} -> {after[name]} compressed payload bytes")
    if before_assets != after_assets:
        for name in sorted(before_assets.keys() | after_assets.keys()):
            if before_assets.get(name) != after_assets.get(name):
                print(f"PROTECTED_ENTRY_DIFF: {name} before={len(before_assets[name]) if name in before_assets else 'missing'} after={len(after_assets[name]) if name in after_assets else 'missing'}")
    assert before_assets == after_assets, "Protected assets or Paho resources differ"
    assert before_services == after_services, "Paho ServiceLoader provider names or order changed"
    assert before_profiles == after_profiles, "Expected ART profile files missing"
    print("PASS: identical app assets and Paho resources; provider names/order unchanged, regenerated ART profiles present")
    assert candidate < baseline, "No measurable size improvement"
    print("PASS: size reduced and all protected packaged data preserved")

if __name__ == "__main__":
    main()
