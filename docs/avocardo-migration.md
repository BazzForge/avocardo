# AvoCARDo migration history

**Current private candidates: Android 0.2.83 and HA History 0.1.17.** The historical notes below describe earlier versions, not the current application ID or integration domain. Current package: `uk.co.avocardo`; current History domain: `avocardo_history`. Upgrading an already branded installation preserves its signed package, config entry and database. Migration from a legacy package or integration is a separate operation. Use the [current History installation guide](../home-assistant-history/README.md) and [setup guide](quick-start.md). Do not uninstall or delete the current History entry just to update.

Display branding replaces Viewmetry. Android v0.2.49, Player 0.1.6-dev, History integration 0.1.4 and History card 0.1.1.

Compatibility: preserve uk.co.mediabridge application ID, signing certificate, preferences, backward-readable backup and pairing formats (v4 for new TiviMate categories, v3 for legacy-only selection), media_bridge MQTT topics/unique IDs, custom:media-bridge-card, custom:viewmetry-history-card, viewmetry_history integration domain, existing sensor names and IDs, dashboard path, SQLite filenames and entry IDs. The historical sensor friendly names remain deliberately unchanged for both existing and new installations to preserve default dashboard IDs. The MQTT device display name may update; registry identifiers do not change.

The generic release card remains separate from the currently installed owner-specific card. No live dashboard changes, integration restart, data migration or publication performed. A signed build and live upgrade must be verified. Public naming and brand clearance remain open.

## v0.2.62 private candidate

Version code 64, version name 0.2.62. Package, persistent signing identity, MQTT discovery IDs, backup formats and Home Assistant components remain unchanged. Only the reviewed TiviMate playback evidence, channel/film matching and EPG status overlay is promoted. Both compile profiles and the combined pre-build regression suite passed before owner-approved private build; final artifact validation and physical upgrade testing are separate gates. No public distribution approved.

## v0.2.63 private candidate

Version code 65, version name 0.2.63. Package and permanent signing identity, MQTT IDs, backup formats, credential storage and HA components remain unchanged. Only reviewed fixed-footer backup UI, optional protected screenshot preview, explicit VOD transport-action recognition and diagnostics are promoted. Both compile profiles and 439 counted regression cases/source checks passed. Final signed build, lint and physical verification remain separate gates; no public distribution approved.

## v0.2.64 private candidate

Version name 0.2.64, code 66. Package, permanent signing identity, MQTT device IDs, backup formats and HA components remain unchanged. A device-local opt-in under Privacy and screenshots permits screen capture throughout AvoCARDo; off by default, not backed up or transferred. It replaces the per-dialog preview. Both compile profiles, 463 counted regression/source checks and the repaired legacy TV-dialog harness passed. Signed artifact verification and physical acceptance are separate gates. No public distribution approved.

## v0.2.65 private candidate

Version name 0.2.65, code 67. Existing package, permanent signing identity, MQTT IDs, encrypted backup formats, screenshot preference and HA components remain unchanged. The reviewed TiviMate VOD inference adds qualified paused state after sustained stationary observations and resets on contradictory evidence. Both compile profiles, 551 counted regression/source checks (including 13 isolated broker/TLS checks) and the corrected TV harness passed. Signed artifact verification and physical acceptance remain separate gates. No public distribution approved.

## v0.2.66 private candidate

Version name 0.2.66, code 68. Existing package, signing identity, MQTT IDs, backup formats, screenshot preference and Home Assistant components are unchanged. The reviewed continuity improvements expose stationary counters, armed status, sample interval and reset reasons; real movement still gates inferred pause. Both compile profiles, 603 counted regression/source checks (including 13 isolated broker/TLS checks) and the corrected TV harness passed. Signed artifact verification and physical acceptance remain separate gates. No public distribution approved.

## v0.2.67 private candidate

Version name 0.2.67, code 69. Explicit device-local persistent service consent, Android-managed sticky recovery, screen-wake refresh, stale-listener watchdog, network-change handling, monotonic capture freshness and 60-second idle heartbeat. Existing package, signing identity, MQTT IDs, encrypted backup formats, screenshot preference and HA components remain compatible. Only ACCESS_NETWORK_STATE added; no boot auto-start or wake lock. Start persistent monitoring manually once after updating. Both compile profiles, 641 counted regression/source checks (including 13 isolated broker/TLS checks) passed. Physical background reliability and stop/recovery acceptance remain outstanding. No public distribution approved.
