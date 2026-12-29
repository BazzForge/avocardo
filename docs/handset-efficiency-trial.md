# v0.9.43 handset efficiency trial (Beta)

Keep the Shield on its existing Stable release. No new permissions, wake locks,
persistent workers, or periodic diagnostic sampling. Active playback retains
the 3-second capture fallback; readers, local/offline recording, detailed
diagnostics, unknown or multiple sessions and uncertain listener registration
retain normal behavior. The 15-second confirmed empty screen-off fallback is
below the 45-second MQTT freshness limit. A known paused handset session with
registered callbacks can use a 6-second fallback. The single-controller
inventory expires within six elapsed seconds (including suspension); metadata
is still read fresh. Session-list, screen and relevant Plex events invalidate it.
The History option is opt-in; the default remains periodic downloading.
No changes to the Home Assistant Recorder or database are deployed here.

## Matched trials
1. Capture an explicit performance snapshot, Android battery details and
   starting battery level. Record version, screen, Wi-Fi, mobile, history and
   reader settings. Do not charge during each trial.
2. Run the same 6–8-hour screen-off home Wi-Fi idle trial on 0.9.42 and 0.9.43.
   Keep conditions matched; report battery points/hour, app-attributed battery,
   awake/elapsed time, CPU ms/hour, capture count, per-capture CPU, scans/reuses,
   MQTT publishes/discovery, network bytes/hour and stale/recovery episodes.
   Use deltas only within a single boot and process. Compare at least two runs.
3. In a separate trial enable optional on-demand History. Open household
   history, sync manually, disconnect network, play, reconnect and confirm
   acknowledged intervals and downloaded summaries without duplicates.
4. Exercise Wi-Fi off/on, approved and unapproved Wi-Fi, mobile data,
   screen off/on, media start/pause/resume/stop, app switch, broker and HA
   restart and listener permission removal/regrant. Confirm no stale media is
   republished, no incorrect online state, correct sensors and viewing totals.
   Include playback with recorded history enabled and Plex reader enabled.
5. Leave on Beta for seven ordinary days; check periodic explicit snapshots,
   HA history totals and reconnection evidence. Escalate regressions before
   Stable promotion. Optional matched ADB/Perfetto traces can attribute CPU,
   wakeups and network work; never infer an app battery saving from counters
   alone. No automatic logging or upload is installed as part of this trial.

## Pass criteria before Stable consideration
No regression in playback identification, live progress, user consent,
history accounting, network restrictions, cleanup or reconnect behavior;
Android unit/lint/build and TV manifest checks pass. Evidence of sustained
improvement is required before claiming battery savings.
