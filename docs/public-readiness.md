# Public readiness checklist

Status: experimental test releases. This is a living acceptance record, not a certification.

## Evidence already available

- [x] Public source and signed APK release distribution.
- [x] Automated CI and independent Android build validation; local signing and exact Shield installation verification in the maintainer's release pipeline.
- [x] Maintainer confirmed v0.6.0 installation.
- [x] Optional standalone update notifications implemented in v0.6.0.
- [x] Public setup and privacy documentation updated to distinguish local use from optional Home Assistant.
- [x] Regression check for missing local links and images in the main public documentation.
- [ ] Component package CI validation: reproducible experimental archives, correct single-domain layout and checksum verification. Generator and tests added; verify actual workflow artifact before marking complete.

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
