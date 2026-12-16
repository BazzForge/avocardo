# Android performance baseline and release gate

Baseline: public main a0b633ba884638aa1ceaaf0ee546539c84f3f0ae, application 0.9.21 (160). This branch adds evidence collection, not runtime changes.

## Physical device runs

Use a computer with an explicitly authorized ADB connection to each target. Keep device OS version, installed app version/signing, enabled sources, history enrollment, persistent monitoring consent, MQTT configuration, network and playback content equivalent across the two runs. Record power/charging state, screen brightness, other apps and ambient conditions. Use separate output directories per device/version/trial. Raw evidence stays local; do not commit dumps.

For each scenario capture two endpoints. Example (replace SERIAL):
```sh
python3 tools/capture_android_performance.py --serial SERIAL --scenario screen-off --phase start --out evidence/phone-baseline-run1
# Set the intended state manually; leave device undisturbed for the test window.
python3 tools/capture_android_performance.py --serial SERIAL --scenario screen-off --phase end --out evidence/phone-baseline-run1
```
For screen-off and standby, start endpoint immediately before entering the state and end after the timed interval. ADB itself can wake the device; use endpoint snapshots rather than polling, note interruptions, and disconnect the diagnostic transport during the observation interval if practical. Wired charging can invalidate a battery comparison. Never force Doze or reset battery statistics on a personal device as part of this collector.

| Scenario | Minimum window | Acceptance evidence |
| --- | --- | --- |
| Idle visible | 30 min | PSS, CPU, network, no false playing |
| Idle background | 60 min | Same plus wakeups and detection on return |
| Screen off | 2 h; extend to overnight | Background audio preserved, no spurious history |
| Active playback | 30 min per source | Start/pause/resume/seek/stop, metadata, history |
| MQTT unavailable | 30 min | Backoff, local queue durability, reconnect recovery |
| Network unavailable | 30 min | Offline history; no busy retries |
| History navigation | 20 repeated enter/exit cycles | PSS slope, WebView and thread release |
| TV standby | 2 h | No unnecessary polling; prompt detection on wake |
| Features disabled | 30 min per relevant combination | No feature-specific network or periodic callbacks |
| Playback transitions | 20 representative transitions per source | No missed or duplicate playback; detection latency |

Repeat baseline and candidate trials at least three times where practical. Compare median PSS and peak measured samples, interval CPU time and app UID network-byte deltas from compatible cumulative counters, wakeup/wakelock deltas, and battery estimates only when supported. Capture a separate Perfetto trace with scheduler/process/thread events if permitted; traces change workload and should not substitute for undisturbed idle tests. Check counters for resets or unavailable fields. No process at an endpoint means nonresident, not a measured PSS of zero. No Shield battery estimate: report N/A (mains powered). App-reported estimates must be labelled as estimates. Never invent missing metrics.

## Static findings at pinned baseline

- MediaListener.java: 125–150, 310–458: capture every 3 or 10 s; active-session-list callback but not per-controller state/metadata callbacks; eager feature object construction; full raw session serialization and artwork/diagnostics on capture. Preserve history freshness and ordering.
- MqttBridge.java: 21–32, 92–94, 341–420: 3 s fixed-delay worker even when no configured transport; 60 s keepalive, exponential retry bounded at 60 s, 60 s state heartbeat, network callback; preserve remote locator, HA discovery, local route support and journal ACK handling. Keepalive does not imply every worker cycle sends traffic.
- MonitoringService.java: 67–110: opt-in foreground service watchdog at 15 s plus screen-on/user-present receiver. No explicit wake lock. Freshness and stale recovery are coupled to capture policy.
- TivimateReader.java: 101–139: 5 s foreground poll re-posts even when disabled. Preserve immediate activation, cancellation and existing EPG/VOD evidence semantics.
- PlexReader.java: 71–102: 2 s poll while enabled; event handling currently records event hints. Preserve overlays and fallback evidence.
- OfflineSync.java: 52–98, 129–176: periodic queue stats, enrollment and upload retry; existing bounds and encrypted persistence. Never discard records or change consent.
- MainActivity.java: 1987–2001: 1/3 s visible-page refresh and pause cancellation. HistoryDashboardActivity.java: 132–160 destroys WebView and shuts down executors on pause; verify memory release with repeated navigation.
- MetadataEnricher/YoutubeMetadata: weighted caches and single-thread executors; investigate lazy ownership, cancellation and memory pressure. ChannelLogos static executor lifetime warrants review.
- UpdateAlerts/UpdateCheckJob/GitHubUpdates: opt-in OS JobScheduler, six-hour checks and retry policy. Preserve notification and signing security.
- AndroidManifest.xml: five declared services; no WAKE_LOCK permission in the app manifest. Check merged manifest/dependency behavior and actual device wake locks.

## Candidate sequence (after physical baseline)

1. Cancel disabled-reader callbacks and re-arm on consent change; test both directions, no stale results.
2. Register per-session callbacks with bounded fallback cadence; remove duplicates on session removal or disconnect. Preserve legacy and accessibility-only playback detection.
3. Replace unconditional MQTT cycle with serialized event/deadline scheduler (capture, network, reconnect, heartbeat, journal, HA request). Preserve all freshness, ordering, remote locator and security guarantees.
4. Lazy resource ownership and cancellation; bounded artwork/metadata and history caches; memory-pressure handling.
5. Visible-page change-only updates, lazy history rendering and on-demand diagnostics with bounded counters, no monitoring service.
6. Full functional regression and repeat physical benchmark. Use candidate review without publication until both devices pass.

Proposed acceptance goals: idle CPU time and network activity materially reduced in matched trials; no enabled-feature regression, zero missed/duplicate transitions in the test fixture, no unexplained growth after repeated navigation, no new permanent services/dependencies. No fixed percentage improvement claimed before measurement. Keep signed candidate installation and public release separate. Block release for missing required evidence, failures or mismatched source/APK hashes.

Official references: https://developer.android.com/tools/dumpsys ; https://developer.android.com/reference/android/media/session/MediaController ; https://developer.android.com/topic/performance/power/setup-battery-historian
