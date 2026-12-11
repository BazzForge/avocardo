# AvoCARDo in Home Assistant Marketplace

Home Assistant 2026.11 introduced the built-in Marketplace, replacing the old HACS integration. Both use hacs.json and the same catalog.

## Proposed release structure (not yet published)

Keep the private Android/development repository as the source of truth. Export two independent, clean public repositories only after explicit approval and the privacy/licence review:

| Planned name | Category | Installs |
| --- | --- | --- |
| avocardo-player | Dashboard / plugin | One JavaScript module registering Player, its visual editor and the optional History dashboard card |
| avocardo-history | Integration | Optional local history recording under the branded avocardo_history domain |

The names are proposed, not verified reservations. This intentionally avoids trying to install two repository categories from a single listing. AvoCARDo Bridge stays built into the Android APK.

The private package workflow creates two review ZIPs from allowlisted source files. Both include the approved Apache-2.0 licence, project NOTICE and preliminary third-party notices; archive checks verify that the files match the source. It runs the history unit tests, checks the combined module syntax, compiles Python sources, checks manifests and archive integrity, and renders the approved History icon into a PNG. It does not publish repositories or release assets. Official HACS action and hassfest templates are included for the future public repositories. No minimum HA version is asserted until compatibility tests establish it.

## User installation once published

1. In newer Home Assistant, open Settings > Marketplace; on older versions, use HACS.
2. Add the Player repository as Dashboard, install, reload and select the AvoCARDo Player card.
3. Optionally install History as Integration, restart if requested, select MQTT playback state sensors, and add the History card.

Before catalog approval, users can add public custom repositories via links. Existing HACS links work on both generations. Do not add public install buttons until the destinations actually exist. Catalog submission requires a passing HACS action without ignored checks, hassfest for History, repository metadata and a full GitHub release; see the official [catalog guide](https://contributors.home-assistant.io/marketplace/guides/catalog/).

## Migration and testing

Back up HA and dashboard configurations. Do not load both old standalone JS resources and the new bundle at the same time. Replace the old resource registrations, not existing card configurations. Keep existing compatible Player element IDs, branded integration config entry and history DB. Migrate an older integration domain separately rather than running both against the same devices. Never remove the existing integration entry as an upgrade step. Test a new installation and a migration on a disposable HA instance before using the live system. Marketplace checks and real installation are not proved by a successful private ZIP build.

## Remaining release gates

Owner approval of repository names, clean source export, dependency licensing and provider terms, brand/trademark clearance, supported HA versions, official Marketplace catalogue install/upgrade, Shield testing, privacy audit, public repository settings, official validators and release/catalog submission. The promotional image included in the Player package is labelled as illustrative, not a real screenshot.

References: [Marketplace dashboard packaging](https://contributors.home-assistant.io/marketplace/guides/dashboard/), [integration packaging](https://contributors.home-assistant.io/marketplace/guides/integrations/), [validation](https://contributors.home-assistant.io/marketplace/reference/validation/).

### Package integrity and privacy

Private Marketplace archives now receive the same limited secret-pattern and PNG metadata checks as the source exporter, plus a separate per-file SHA-256 review manifest and local documentation link validation. C2PA provenance is retained unmodified and flagged for manual review. Standalone licence, privacy and security documentation is included. The private YouTube fixture is excluded and the external preview gate remains disabled. These checks do not certify rights, validate a real HA installation or publish anything.

### Verified private acceptance scope

Core 2026.11.3 isolated runtime tests passed clean install, legacy data upgrade, entity registration and identity, title opt-out and unload/reload. The actual combined Player package passed 11 headless Chromium test groups with mock Home Assistant entities and intercepted commands, including editor persistence, save verification, conflict handling, mobile layout and zero external network requests. Separate full HA 2026.11.3 acceptance passed real frontend, MQTT discovery, packaged History installation, service invocation, persisted editor configuration and full restart. These tests are not official catalogue installation or validation, multi-version support or a physical-device test. Do not infer a minimum supported Home Assistant version from a single pinned test runtime. The proposed public names and official validation remain subject to explicit approval.
