#!/usr/bin/env python3
"""Read-only, endpoint-only ADB evidence collector for AvoCARDo.
No battery reset, installation, app launch, forced idle, or device settings changes.
Keep raw output local; Android diagnostic dumps can include private device data.
"""
import argparse
import datetime as dt
import json
import pathlib
import re
import subprocess
import time

PACKAGE = "uk.co.avocardo"

def run(adb, args):
    try:
        p = subprocess.run(adb + args, capture_output=True, text=True,
                           errors="replace", timeout=60)
        return p.returncode, p.stdout, p.stderr
    except (OSError, subprocess.TimeoutExpired) as exc:
        return 1, "", str(exc)

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--serial", required=True, help="Explicit authorized adb device serial")
    p.add_argument("--scenario", required=True, choices=[
        "idle-visible", "idle-background", "screen-off", "active-playback",
        "mqtt-unreachable", "network-unavailable", "history-navigation",
        "tv-standby", "features-disabled", "playback-transitions"])
    p.add_argument("--phase", required=True, choices=["start", "end"])
    p.add_argument("--out", required=True, type=pathlib.Path)
    args = p.parse_args()
    adb = ["adb", "-s", args.serial]
    rc, state, _ = run(adb, ["get-state"])
    if rc or state.strip() != "device":
        print("FAIL: specified ADB device is not connected and authorized")
        return 1
    rc, pkg, err = run(adb, ["shell", "dumpsys", "package", PACKAGE])
    version = re.search(r"(?m)^\s*versionName=(\S+)", pkg)
    code = re.search(r"(?m)^\s*versionCode=(\d+)", pkg)
    uid = re.search(r"(?m)^\s*(?:userId|appId)=(\d+)", pkg)
    if rc or not version or not code:
        print("FAIL: cannot establish installed AvoCARDo version")
        return 1
    dest = args.out / args.scenario / args.phase
    try:
        dest.mkdir(parents=True, exist_ok=False)
    except FileExistsError:
        print("FAIL: evidence directory already exists; choose a fresh run")
        return 1
    manifest = {"schema": 1, "package": PACKAGE, "scenario": args.scenario,
                "phase": args.phase, "captured_utc": dt.datetime.now(dt.timezone.utc).isoformat(),
                "host_epoch_seconds": time.time(), "version": version.group(1),
                "version_code": int(code.group(1)), "app_id": int(uid.group(1)) if uid else None,
                "commands": {}}
    commands = {
        "meminfo": ["shell", "dumpsys", "meminfo", "-d", PACKAGE],
        "batterystats": ["shell", "dumpsys", "batterystats", "--charged", PACKAGE],
        "services": ["shell", "dumpsys", "activity", "services", PACKAGE],
        "pid": ["shell", "pidof", PACKAGE],
        "model": ["shell", "getprop", "ro.product.model"],
        "sdk": ["shell", "getprop", "ro.build.version.sdk"],
        "uptime": ["shell", "cat", "/proc/uptime"],
    }
    for name, cmd in commands.items():
        rc, out, err = run(adb, cmd)
        invalid = bool(re.search(r"(?im)^.*(?:permission denial|permission denied|can't find service|unknown option).*$", out + err))
        (dest / (name + ".txt")).write_text(out + ("\nSTDERR:\n" + err if err else ""), encoding="utf-8")
        manifest["commands"][name] = {"exit": rc, "usable": rc == 0 and bool(out.strip()) and not invalid}
    # No resident process can be a legitimate standby result, not zero PSS.
    # Keep missing metrics as null; never silently turn them into a zero.
    raw = (dest / "meminfo.txt").read_text(encoding="utf-8")
    pss = re.search(r"(?m)^\s*TOTAL PSS:\s*(\d+)", raw)
    if not pss:
        pss = re.search(r"(?m)^\s*TOTAL\s+(\d+)\s+", raw)
    manifest["pss_kb"] = int(pss.group(1)) if pss and manifest["commands"]["meminfo"]["usable"] else None
    manifest["measurement_status"] = "PARTIAL" if any(not x["usable"] for x in manifest["commands"].values()) or manifest["pss_kb"] is None else "CAPTURED"
    (dest / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(manifest, indent=2))
    print("PASS: endpoint evidence collected; performance acceptance NOT assessed" if manifest["measurement_status"] == "CAPTURED" else "PARTIAL: endpoint evidence collected; inspect unavailable metrics")
    return 0 if manifest["measurement_status"] == "CAPTURED" else 2

if __name__ == "__main__":
    raise SystemExit(main())
