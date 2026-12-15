# Public readiness checklist

Status: experimental test releases. This is a living acceptance record, not a certification.

## Evidence already available

- [x] Public source and signed APK release distribution.
- [x] Automated CI and independent Android build validation; local signing and exact Shield installation verification in the maintainer's release pipeline.
- [x] Maintainer confirmed v0.6.0 installation.
- [x] Optional standalone update notifications implemented in v0.6.0.
- [x] Public setup and privacy documentation updated to distinguish local use from optional Home Assistant.
- [x] Regression check for missing local links and images in the main public documentation.
- [x] Component package CI validation: v0.7.3 run 49526643528 completed successfully; package artifact 16871770935 generated, with reproducibility and checksum checks.
- [x] Real HA 2026.12.2 clean package smoke test and full restart upgrade from v0.7.4: validated in v0.7.6 run 49550637730. Synthetic history, settings, dashboard identity and resource preservation verified in isolated CI. Physical device and legacy migration acceptance are separate.

- [x] v0.7.7 public release and post-merge validation, with maintainer-confirmed Shield delivery.
- [x] Documented beta acceptance scenarios and compatibility evidence: [beta testing guide](beta-testing.md). This is a test plan, not completed device acceptance.

- [x] v0.8.0 post-merge validation passed (run 49553322653); maintainer confirmed Shield delivery.
- [x] v0.9.0 expanded frontend and built APK integrity checks passed in post-merge run 49556384201; maintainer confirmed Shield delivery. These checks do not establish legal clearance or device compatibility.

- [x] v0.9.1 dependency inventory generated (post-merge run 49558262326, artifact 16888495032). 38 entries, 36 distinct coordinate/artifact pairs, all coordinates present in THIRD_PARTY_NOTICES.md. No embedded notice files detected. Upstream notice completeness remains outstanding.
- [x] Dependency identity drift gate passed in post-merge run 49560538116. Changes require explicit baseline and notice review; matching identities do not establish byte-level equality or legal clearance.

## Maintainer device acceptance — 15 December 2026

Version: v0.9.1 (published signed APK). Maintainer-reported results from existing Android phone and NVIDIA Shield installations. Seven of seven submitted checks passed; no failures were reported in this checklist.

| Check | Result |
| --- | --- |
| Welcome and Now Playing | Pass |
| History statistics and thumbnails | Pass |
| CSV, PDF and JPG exports | Pass |
| Dashboard appearance and settings | Pass |
| Previous history retained after updating | Pass |
| Shield remote navigation | Pass |
| Samsung update checking | Pass |

The first five results are reported collectively, not independently attributed to each device or platform. Exact OS versions, a clean standalone install, a specific upgrade from v0.6.0, disconnected-MQTT background notification delivery, permission lifecycle and independent user acceptance were not established by this checklist. This is maintainer-reported physical device evidence, not an independent audit or a fresh-install certification.

## Before recommending general installation

- [ ] Fresh Android installation with no Home Assistant or MQTT: setup, permissions, local recording, history and clear controls.
- [ ] Update from v0.6.0: verify settings/history retained and native update alert received with MQTT disconnected; verify no duplicate alert, permission-denied behavior and opt-out.
- [ ] Android TV fresh installation and remote-only navigation; validate notification behavior separately.
- [ ] Offline household download/reconnect, sync reconciliation, time boundary and storage-limit tests.
- [ ] Verify private vulnerability reporting is enabled and accessible.
- [ ] Audit release network destinations, secret exposure and data retention, including optional providers and external artwork.
- [ ] Complete exact resolved dependency and third-party notice review; confirm provider terms, attribution and showcase rights.
- [ ] Clean Home Assistant install and upgrade against supported versions; confirm manual guides, migration and official Marketplace validation before claiming catalogue availability.
- [ ] Confirm public issue-reporting workflow and compatibility matrix; collect actual device/version acceptance evidence.

Keep the experimental warning until the relevant gates pass. Do not represent a CI pass as a device test, provider approval or legal clearance. APK signing material and private build infrastructure must stay private.
