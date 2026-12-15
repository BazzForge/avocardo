# Home Assistant distribution and Marketplace preparation

AvoCARDo's source of truth is the [public BazzForge/avocardo repository](https://github.com/BazzForge/avocardo). The named source ZIP alongside each signed Android APK contains the manual Now Playing card and branded History integration. Start with the [manual install guide](home-assistant-install.md).

## Current distribution

| Component | Current install route |
| --- | --- |
| AvoCARDo Buddy | Signed APK from GitHub Releases |
| AvoCARDo Now Playing | Manual JavaScript module installation |
| AvoCARDo History | Manual branded custom integration installation |

The repository also includes a legacy compatibility integration. Do not install both History domains for the same playback sources.

## Experimental component packages

The repository now includes `tools/package_ha.py`, which builds two separate ZIPs from a committed source tree: the branded History integration and Now Playing dashboard module. Run `python3 tools/package_ha.py --output /tmp/avocardo-ha-packages` from the source repository. The validation workflow produces these as CI artifacts, with SHA256SUMS and source-commit provenance. These are not yet additional assets on the signed APK release.

The History tree contains exactly one integration and its branding, translations and runtime assets. The Now Playing tree uses `dist/avocardo-now-playing.js` for a prospective repository named `avocardo-now-playing`, without changing the custom card type. Both retain the licence and notice files. The package builder fails if an unreviewed integration file is introduced.

Home Assistant 2026.11 and later includes the native Marketplace, which replaces HACS while retaining the same catalog and repository metadata. Follow the current [Marketplace repository structure](https://contributors.home-assistant.io/marketplace/reference/repository-structure/) and [manifest reference](https://contributors.home-assistant.io/marketplace/reference/hacs-json/). For older installations, see [HACS integration](https://hacs.dev/docs/publish/integration/) and [dashboard plugin](https://hacs.dev/docs/publish/plugin/) rules. The combined source repository remains the single development source. No separate repository or Marketplace listing has been created.

The generated History repository manifest sets `homeassistant` to `2026.12.2` as a conservative compatibility floor matching the automated runtime test; older versions are not offered once a distribution release uses this metadata. Now Playing declares its exact module filename. The local packaging preflight rejects mixed integration/dashboard trees, incorrect manifest fields, missing notices, and unexpected root content. This is not the official Marketplace validator, and the ZIPs are repository snapshots, not `zip_release` assets.

## Proposed catalogue distribution

Separate installable Dashboard/plugin and Integration repositories are required for the proposed standard HACS routes; the generated trees prepare for that step. Do not assume that the combined development repository or its existing hacs.json is an approved catalogue listing. Separate repositories, if needed, should be generated from this public source rather than maintained as independent forks. No new repository or listing has been created by this documentation change.

Before claiming Marketplace/HACS availability, verify the current official packaging rules, build narrowly scoped component packages, run the official validators, test installation and upgrades on a disposable Home Assistant instance, and verify the actual public listing or supported custom-repository route. Do not advertise one-click installation until that route is tested.

## Acceptance and migration

The dedicated `ha-runtime` CI job installs the generated History ZIP into a disposable Home Assistant 2026.12.2 container. It exercises the actual integration config flow, dashboard and resource creation, synthetic playback accounting and reload preservation. No live Home Assistant, real MQTT broker or provider API is used; the container runs without external networking. The same job also installs an immutable v0.7.4 baseline, records synthetic data, replaces the integration and restarts a second isolated container to check settings, database, dashboard and resource preservation. This is a targeted runtime smoke test, not a full upgrade-from-legacy or browser/device acceptance test.

Earlier isolated Home Assistant 2026.11.3 tests and browser/MQTT acceptance were recorded for previous candidates. They do not establish support for all current versions or official catalogue installation. Repeat clean-install and upgrade tests for the current source. Preserve the existing integration entry, dashboard configuration and database; follow the [migration guide](avocardo-migration.md) for legacy deployments.

The [public readiness checklist](public-readiness.md) retains the remaining security, licensing, compatibility and catalogue gates.
