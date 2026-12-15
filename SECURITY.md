# Security reporting and release policy

AvoCARDo is an independent open-source personal project maintained by BazzForge. The public distribution repository is [BazzForge/avocardo](https://github.com/BazzForge/avocardo). Published APKs remain experimental; there is no stable production support commitment.

## Report a vulnerability

Use GitHub's [private vulnerability reporting page](https://github.com/BazzForge/avocardo/security/advisories/new) **if the repository has private reporting enabled**. Availability has not yet been verified. If private reporting is unavailable, do not post vulnerability details publicly; request a private reporting method in a general issue without including sensitive details.

Provide the affected version, Android or Home Assistant version, affected component, impact and a minimal redacted reproduction. Only test systems you own or have permission to test. Never post credentials, API keys, private addresses, viewing histories, pairing keys, signing keys or unredacted diagnostic reports.

## Supported versions

Use the [latest official signed public test release](https://github.com/BazzForge/avocardo/releases/latest) when reproducing a problem. Older releases may not receive fixes. No stable support window has been announced.

## Security and update controls

- Download only from the official repository. Verify SHA256SUMS independently where practical. The in-app updater checks package, version, signing identity and downloaded APK digest; Android performs installation approval.
- Use a TLS MQTT broker with a trusted certificate and matching hostname, a dedicated restricted account and trusted local networks for pairing.
- Secure settings, local history payloads, offline journal records and downloaded household snapshots use device-local encryption mechanisms. Hardware protection and complete deletion of independent copies are not guaranteed.
- Android background monitoring requires device-local consent; update alerts are optional and use an OS-scheduled network job. Neither mechanism bypasses force stop or Android permissions.
- The public app's EPG policy requires HTTPS. The experimental Plex Companion loopback reader is a narrow local cleartext exception; it uses a fixed read-only endpoint and no remote host discovery.
- Review [privacy and data controls](docs/help-and-privacy.md), [licensing review](docs/licensing-review.md) and [public readiness checklist](docs/public-readiness.md).

## Release gates

Automated CI, independent build verification, signing, archive checks and the maintainer's Shield installation are useful safeguards, but are not an independent security audit. Clean installs on additional physical devices, permission and lifecycle checks, provider/notice review, verified private reporting, and independent Home Assistant compatibility remain prerequisites to declaring a stable public release. Never publish private keys, private source history, household settings or diagnostic data.
