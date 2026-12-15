"""Block unreviewed runtime coordinate/artifact changes, not certify licences."""
import argparse
import json
from pathlib import Path
import re


def pairs(rows):
    if not isinstance(rows, list) or not rows:
        raise ValueError("Missing dependency inventory")
    result = set()
    for row in rows:
        coordinate, artifact = row["coordinate"], row["artifact"]
        if not re.fullmatch(r"[\w.-]+:[\w.-]+:[\w.-]+", coordinate) or not re.fullmatch(r"[\w.-]+", artifact):
            raise ValueError("Invalid dependency identity")
        result.add((coordinate, artifact))
    return result


def differences(baseline, inventory):
    expected, actual = pairs(baseline), pairs(inventory)
    return sorted(actual - expected), sorted(expected - actual)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("inventory", type=Path)
    args = parser.parse_args()
    baseline = json.loads(args.baseline.read_text())["artifacts"]
    inventory = json.loads(args.inventory.read_text())
    added, removed = differences(baseline, inventory)
    if added or removed:
        for label, entries in (("Added", added), ("Removed", removed)):
            for coordinate, artifact in entries:
                print(f"{label}: {coordinate} / {artifact}")
        raise SystemExit("Dependency changes require explicit inventory and licence review")
    print(f"PASS: {len(pairs(inventory))} distinct runtime artifact identities match baseline; no licensing clearance implied")


if __name__ == "__main__":
    main()
