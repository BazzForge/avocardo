# Experimental public beta preparation

AvoCARDo is an experimental test project, not a stable production release.
Use a spare device or isolated Home Assistant configuration, with backups.
A passed build is not a substitute for testing on your own hardware.

## Choose the test channel

Stable-channel releases and beta prereleases are both experimental. For beta testing, download the signed `-beta.apk` from [all releases](https://github.com/BazzForge/avocardo/releases) and update in place. In v0.9.32 Beta, the update preferences are grouped under **Diagnostics & updates → Software updates → Update settings**. Earlier compatible versions may display those preferences directly. From v0.9.33, the selected channel offers only matching releases. v0.9.32 can still offer a newer stable release when beta updates are enabled; check the offered release label. Switching channels does not downgrade an installed APK.

## Compatibility evidence

| Component | Evidence | Remaining limits |
| --- | --- | --- |
| Buddy on NVIDIA Shield | Maintainer reported v0.9.1 Shield remote navigation passed; release pipeline includes installation verification | Fresh install, remote-only setup and permission lifecycle need explicit acceptance |
| Buddy on Android phones/tablets | Android minimum API 26 (Android 8); release JVM tests and APK builds; maintainer reported Samsung update checking passed in v0.9.1 | Not a guarantee that every model or Android version works; fresh standalone install and notification lifecycle pending |
| History on Home Assistant | Isolated Core 2026.12.2 clean install and v0.7.4-to-candidate upgrade tests | Other Core versions, legacy migration and actual Marketplace installation are not certified |
| Now Playing | Automated JavaScript rendering and metadata regression checks | Browser/device acceptance for current release pending |
| Marketplace | Separate distribution layouts and local packaging checks | No official catalogue listing or approved custom repository install yet |

Evidence: [v0.7.7 post-merge validation](https://github.com/BazzForge/avocardo/actions/runs/49551979949).
The [public readiness checklist](public-readiness.md) records the seven maintainer-reported v0.9.1 device checks and tracks outstanding release gates. The test plan below is more extensive than that checklist.

## Test plan

Record the exact app version, Android/Core version, device category and pass/fail/not-tested result. Use synthetic playback titles and test credentials rather than household information.

### A. Standalone Android

1. Install the official signed APK on a spare phone/tablet. Complete the standalone setup without MQTT or provider credentials.
2. Grant media access, enable a supported source and optional local recording. Play for at least two minutes, pause, resume and stop; check Now Playing and History.
3. Close/reopen the app and verify history remains. Test revoking access and stopping background monitoring; verify the controls reflect permission changes.
4. Export a synthetic report and clear local history. Confirm that clearing the app's copy does not imply deletion of independent exports.

### B. In-place Android update

1. On a test device with a signed older version, save non-sensitive test settings and record sample history. Do not uninstall.
2. Use Check for updates and approve the native Android installer. Verify the exact new version, settings and history after reopening.
3. With MQTT disconnected, opt into update alerts and confirm notification permission, delivery, no repeated alert for the same version and opt-out. A genuinely newer release is needed to verify delivery; otherwise record not tested.
4. Check offline/failure behavior. Do not disable signature checks or install an unsigned replacement.

### B2. Background performance and artwork

1. Record the installed build/channel, persistent monitoring setting, battery optimisation setting, network type and whether the device is plugged in.
2. Capture a **Performance snapshot** under Diagnostics & updates before and after an uninterrupted screen-off trial. Record elapsed time and battery percentages separately.
3. Compare cumulative CPU time, connection-loss callbacks, stale captures, discovery runs, network byte counters and memory. Only compare counters within the same process and boot. A snapshot does not measure wakeups or app-specific battery drain. See the [performance baseline protocol](android-performance-baseline.md).
4. Switch between Plex, TiviMate and SmartTube, and between different episodes or films. Verify the artwork matches the current source and media, or is absent while unavailable. Record incorrect artwork and the sequence that reproduced it.
5. Check the compact update panel, release notes and optional settings disclosure. Test that update notifications do not install anything automatically.

### B3. v0.9.34 Beta diagnostic and credential checks

1. After an in-place update, verify Beta version 0.9.34, retained settings and History, and MQTT availability on the normal home network. Do not reinstall or clear data.
2. With the Technical diagnostics view closed, compare same-process Performance snapshots after an idle interval. Detailed diagnostic captures should not increase; normal media captures and MQTT activity should continue. Open the technical view, then request a full diagnostic report and verify a fresh detailed capture while monitoring is enabled. Close the view and verify detailed capture stops again. Full reports may contain private data; do not share them publicly.
3. Verify successful MQTT playback state updates, Home Assistant availability, artwork, pause/resume/stop, History and export. Compare credential-cache counters and protected decryptions; these counters are not a direct battery measurement.
4. Test Wi-Fi loss and reconnection on the test device, with the ordinary network/VPN settings. Verify queued history and availability recover; check that changing credential settings invalidates old cached credentials. Never deliberately corrupt or delete production Keystore entries to induce failure.
5. Keep physical-device results separate from CI results. This beta is a manual Samsung test build, not an automatic Shield or stable deployment.

### B4. v0.9.35 MQTT standby and recovery

1. Update in place on a test handset only; leave the Shield and stable release unchanged. Record the normal network, battery and existing monitoring consent. Do not exempt the app from battery optimisation or force Doze.
2. Repeat a matched, unplugged screen-off overnight trial. Compare same-process connection attempts, transport losses, stale episodes, worker cycles, standby loss holds, delayed reconnects, History refreshes deferred, client cleanup failures, UID traffic, CPU and battery. Check broker-side timeout counts locally. A standby hold can intentionally postpone reconnecting an empty idle handset for 30–120 seconds; it is not a promise that the socket will remain alive while Android suspends the CPU.
3. Start playback (including screen-off audio), wake the display, pause/resume and stop. Verify fresh playback reaches Home Assistant, availability recovers promptly (except the existing bounded connection-failure backoff), and no stale playback or mismatched artwork is advertised. Test a real Wi-Fi outage and return; no need to enable a VPN that is not normally used.
4. Verify manual History queries, automatic refresh, queued journal acknowledgements, retained history, EPG, Plex/TiviMate readers, remote locator and secure reconnect checks. Automatic standby downloads may wait for the normal five-minute refresh; manual queries do not wait for the automatic batch. Leave failed uploads queued and verify recovery.
5. The standby policy is not used on Android TV or during active media. Keep the 120-second broker keepalive, 60-second application heartbeat and 45-second capture freshness bound. Compare results before deciding whether any further adjustment is justified.

### B5. v0.9.36 optional MQTT network restrictions

1. Update in place on a test Samsung only. Verify the restriction is off by default; existing settings, MQTT, media detection, History and offline-journal consent are preserved.
2. Open **MQTT connection → Network restrictions**. On home Wi-Fi, choose **Use current Wi-Fi** or enter its exact name. For automatic background Wi-Fi recognition, grant precise location and Android **Allow all the time** explicitly. Android Location must be on. AvoCARDo does not request GPS fixes or scan nearby networks. VPN-only mode needs neither location permission nor a Wi-Fi name.
3. Enable the restriction, allow VPN if desired, and save. With the phone on home Wi-Fi, verify connected state and fresh playback. Leave home with VPN off: transport and availability should become offline, rule pause count increases once and connection attempts should stop. Allow any existing attempt to finish. The broker’s Last Will marks availability offline if a graceful disconnect is not permitted.
4. Turn on Tailscale while away and check that the app has a VPN default route and the broker is actually reachable. MQTT should recover with its normal fresh-media gate. Turn VPN off and verify it pauses again. Return to home Wi-Fi with VPN off and verify recovery, queued uploads and History. An active VPN does not guarantee that the broker is reachable.
5. Deny or revoke Wi-Fi identification permissions on a test device and check that unknown Wi-Fi cannot authorize a connection; VPN recognition still works. Test an unrelated Wi-Fi, mobile data, no-network state, and restriction off. Manual connection tests and device discovery must respect the saved rule. The Wi-Fi name is device-local (not exported). The rule is a retry-saving preference, not a security boundary; use TLS and normal network security controls.
6. Compare same-process snapshots before and after each transition, including network-rule status, pause/resume counters, actual connection attempts, client cleanup and battery. No additional continuous sampling or wake lock. Physical screen-off and broker-side validation are required.

### B6. v0.9.37 APK size validation

1. CI compares equivalent unsigned Beta APKs with and without R8 optimisation, confirms protected data and package capabilities match, and runs the same lint, policy tests, dependency review and HA smoke tests.
2. After a signed test update on a spare handset, verify startup, notifications and permission retention, MQTT TLS and plain private broker connection (as previously configured), home Wi-Fi/VPN pausing and recovery, all enabled media sources, local recording, History queries, exports, backup and QR setup. Exercise WebView and the Paho broker pathway; JVM tests are not a substitute for this on-device run.
3. Verify the signed APK uses the established signing certificate and preserves the Android application identity. Stable release optimisation remains disabled. Do not infer battery or memory savings from APK size alone.

### C. Android TV

Repeat A and B on a spare TV or Shield test profile/device. Navigate Welcome, setup, menu, History, update controls and export using only the remote. Verify which system permissions, installation dialogs and notification behavior are actually supported. Record any unavailable document picker separately.

### D. Optional Home Assistant

Use an isolated test installation and a restricted MQTT account. Install the matching source ZIP using the [manual guide](home-assistant-install.md). Check Now Playing, dashboard access, synthetic history and export. Back up the configuration and database before replacing the branded integration, restart, and confirm history, settings and dashboard edits survive. Test offline download/reconnect and queued sync without duplicating playback. Do not install both History domains for the same playback sources.

## Share a result safely

Use the [bug report or feature request templates](https://github.com/BazzForge/avocardo/issues/new/choose). Include the test section, versions and result, a short reproduction, and only redacted technical diagnostics. Do not include broker URLs, private IPs, tokens, pairing codes, real titles, device IDs, screenshots containing personal data or full logs. For vulnerabilities follow [SECURITY.md](../SECURITY.md) rather than posting publicly.

No new test results are claimed by this guide's test plan; the linked readiness record documents separately reported results. A release may remain experimental even when all automated checks pass.
