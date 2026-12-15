# Home Assistant distribution and Marketplace preparation

AvoCARDo's source of truth is the [public BazzForge/avocardo repository](https://github.com/BazzForge/avocardo). The named source ZIP alongside each signed Android APK contains the manual Now Playing card and branded History integration. Start with the [manual install guide](home-assistant-install.md).

## Current distribution

| Component | Current install route |
| --- | --- |
| AvoCARDo Buddy | Signed APK from GitHub Releases |
| AvoCARDo Now Playing | Manual JavaScript module installation |
| AvoCARDo History | Manual branded custom integration installation |

The repository also includes a legacy compatibility integration. Do not install both History domains for the same playback sources.

## Proposed catalogue distribution

Separate installable Dashboard/plugin and Integration packages may be needed for catalogue validation. Do not assume that the combined development repository or its existing hacs.json is an approved catalogue listing. Separate repositories, if needed, should be generated from this public source rather than maintained as independent forks. No new repository or listing has been created by this documentation change.

Before claiming Marketplace/HACS availability, verify the current official packaging rules, build narrowly scoped component packages, run the official validators, test installation and upgrades on a disposable Home Assistant instance, and verify the actual public listing or supported custom-repository route. Do not advertise one-click installation until that route is tested.

## Acceptance and migration

Earlier isolated Home Assistant 2026.11.3 tests and browser/MQTT acceptance were recorded for previous candidates. They do not establish support for all current versions or official catalogue installation. Repeat clean-install and upgrade tests for the current source. Preserve the existing integration entry, dashboard configuration and database; follow the [migration guide](avocardo-migration.md) for legacy deployments.

The [public readiness checklist](public-readiness.md) retains the remaining security, licensing, compatibility and catalogue gates.
