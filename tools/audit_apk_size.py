#!/usr/bin/env python3
"""Measure the actual unsigned APK bytes and preserve critical embedded data."""
import argparse
from collections import defaultdict
from pathlib import Path
import zipfile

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
                     if not n.endswith("/") and (n.startswith("assets/") or
                        n.startswith("org/eclipse/paho/") or
                        n.startswith("META-INF/services/org.eclipse.paho"))}
    return categories, protected

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("baseline", type=Path)
    parser.add_argument("candidate", type=Path)
    args = parser.parse_args()
    before, before_assets = inventory(args.baseline)
    after, after_assets = inventory(args.candidate)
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
                if name.startswith("META-INF/services/org.eclipse.paho"):
                    print("Provider descriptor before:", repr(before_assets.get(name)))
                    print("Provider descriptor after:", repr(after_assets.get(name)))
    assert before_assets == after_assets, "Protected assets or Paho resources differ"
    assert candidate < baseline, "No measurable size improvement"
    print("PASS: size reduced and all protected packaged data preserved")

if __name__ == "__main__":
    main()
