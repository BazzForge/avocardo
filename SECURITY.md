# Security reporting and release policy

AvoCARDo is an independent project maintained by BazzForge. The current development repository is private. Public publication requires separate owner approval.

## Report a vulnerability

Use the public repository's private vulnerability reporting facility after it has been enabled and verified. Until then, a private reporting channel must be confirmed before publication. Do not post credentials, private broker addresses, viewing histories or exploit details in public issues. Do not attach an unredacted diagnostic report.

Include the affected AvoCARDo version, Android/Home Assistant version, component, impact and a minimal redacted reproduction. Only test systems you own or have permission to test.

## Supported versions

No public support window or stable version is currently announced. Private release candidates are for testing. The latest approved public release, once available, will be listed here with its support status.

## Security controls

The [README](README.md#security-privacy-and-release-checks) explains implemented controls, privacy choices and validation. Use TLS MQTT with a trusted certificate and matching hostname, restricted broker credentials, encrypted settings exports and trusted local networks for pairing. Keep pairing keys private. Stored viewing data, backups, retained MQTT messages and diagnostics need separate protection.

## Release gates

Signed, non-debuggable APK verification, dependency notice review, provider-policy review, device testing, clean-install testing and public snapshot review are required. Automated scans are not an independent security audit or a guarantee against vulnerabilities. No private Git history, credentials, signing keys or diagnostic data are published.

## Monitoring lifecycle and data (v0.2.67)

Persistent foreground monitoring requires explicit device-local consent. Android-managed restarts do not bypass force stop, permissions or the monitor/secure-settings gates. Stopping the persistent service revokes automatic service recovery, not the independent media listener; use Background monitoring off and MQTT off to stop capture and transmission. No wake lock, automatic battery exemption or boot receiver is added. Health diagnostics are included in MQTT state and may be retained with playback data. The private HTTP-compatibility APK is never a public distribution artifact. Only an expressly approved, clean-source HTTPS-only EPG build is eligible for public distribution.

The current private candidate passed compile-only regressions, isolated real-broker TLS checks and signed APK lint/signature validation. These do not establish long-term Android sleep recovery, hardware-backed key availability, physical-device TLS/QR tests, an independent penetration test, or final provider/notice clearance. The private vulnerability reporting channel must be enabled and verified before public release.

The experimental Plex Companion reader is opt-in on Android TV, requires the consented local accessibility reader to confirm Plex foreground, and makes bounded read-only requests to the exact loopback address `127.0.0.1` on port 32500. That address is the sole public Android cleartext network-policy exception. It is not a remote Plex server connection; no credentials, redirects, discovered hosts or playback commands are used. Player identity and advancing matching video observations reduce false positives but do not cryptographically authenticate a local service. Unverified, incomplete or conflicting responses never establish playback. The HTTPS-only EPG policy remains unchanged.
