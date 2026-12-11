<p align="center"><img src="branding/viewmetry-banner.svg" alt="AvoCARDo — Your media, ripe and ready." width="900"></p>

# Meet AvoCARDo 🥑

**Bring what's playing on your Android phone or TV straight into Home Assistant.**

Watching a film on Plex? Enjoying a video on SmartTube? Listening to Spotify? AvoCARDo brings your available playback information together in one place, with a media card you can make your own.

Want to know how many hours you've spent watching films this month, or which genres you enjoy most? Add AvoCARDo History for a little more insight into your viewing habits.

> **Development preview:** AvoCARDo is currently being tested privately. Private isolated installation, upgrade, browser regression and real Home Assistant frontend/MQTT/restart acceptance have passed on the tested runtime. Physical-device acceptance, official Marketplace catalogue validation and public release approval remain outstanding; there are no public downloads.

## Next private release candidate

Android 0.3.2 / History 0.1.21 adds optional private GitHub update discovery, a conditional Welcome update button displaying installed and available versions, and a longer MQTT keepalive to tolerate observed physical background timeout churn. Pre-promotion runtime tests passed 207 checks per API 28/35 including native Welcome layout, encrypted credential isolation and actual loopback MQTT recovery. The update checker requires a user-provided fine-grained Actions read-only token; actual authenticated GitHub discovery and physical phone/TV use still require acceptance. No automatic downloads, no public publication, and no claim of measured battery improvement.

Android 0.3.1 / History 0.1.21 consolidate faster MQTT recovery, reduced network work when no network is available, fewer encrypted journal metadata and diagnostics queries, and a small frontend version footer with automatic dashboard cache invalidation. Offline recording and acknowledgement validation remain intact. The isolated Android 9 and 15 runtime suites (176 checks each) included actual MQTT socket loss and recovery before version promotion. Physical battery savings and unattended recovery on individual devices are not yet established. Private review only; no public download or deployment.

## Pick your ingredients

### AvoCARDo

<img src="branding/avocardo-app.svg" alt="AvoCARDo avocado icon" width="96" height="96">

The Android and NVIDIA Shield app. Reads available now-playing information.

### AvoCARDo Player

<img src="branding/avocardo-player.svg" alt="AvoCARDo Player avocado icon" width="96" height="96">

A Home Assistant card with artwork, titles, progress, optional controls and your choice of information for each app.

### AvoCARDo History

<img src="branding/avocardo-history.svg" alt="AvoCARDo History avocado icon" width="96" height="96">

Optional viewing statistics, with today, month and year views, film and TV genres, and optional recent titles.

### AvoCARDo Bridge

<img src="branding/avocardo-bridge.svg" alt="AvoCARDo Bridge avocado icon" width="96" height="96">

The built-in connection that sends playback updates to Home Assistant through MQTT. Nothing extra to install on Android.

Start with the app and Player. Add History whenever you're ready.

## Getting started: five simple steps

Start on your Android phone if you also have a Shield or Android TV. The built-in setup guide takes you through the essentials, and the QR transfer below saves you from entering everything again on your TV.

### Before you start

You'll need Android 8 or newer, Home Assistant with an MQTT broker, and the details of your dedicated MQTT account. MQTT is simply the messenger that passes playback information to Home Assistant. If it's new to you, see the [Home Assistant MQTT guide](https://www.home-assistant.io/integrations/mqtt/). You don't need your own Plex server or any metadata API keys for basic playback.

A trusted signed APK is required; public downloads are not available during private testing.

### Step 1 — Welcome to AvoCARDo

Install the APK and open the app. The **Setup guide** opens automatically on a new, unconfigured installation. You can also open it from the main screen at any time.

Tap **Let's get started**, or skip setup if you prefer to use the normal settings.

### Step 2 — Let us see what's playing

Tap **Allow media access** and grant AvoCARDo notification access in Android settings. Return to the guide, refresh the permission check, and select **Start background monitoring** if you'd like it to run while using other apps.

This permission allows AvoCARDo to read available media sessions, not your everyday notification messages. It does not record your screen. Android may ask for restricted-setting approval for sideloaded apps; grant this only for a trusted APK.

### Step 3 — Choose your apps

Select Plex, SmartTube, TiviMate, Spotify and/or YouTube, then tap **Save app choices and continue**. You can change these choices later. Use **Check current playback** to see whether an active media session is available; you can also test playback after setup.

### Step 4 — Connect to Home Assistant

Enter your device name, MQTT broker address, username and password.

| Field | Example / explanation |
| --- | --- |
| Device name | Living Room TV or Android phone |
| MQTT broker address | `ssl://broker.example:8883` for TLS; `tcp://broker.example:1883` only on a trusted private network or encrypted tunnel. Replace the example with your own broker address and port. |
| MQTT username | Your dedicated MQTT account |
| MQTT password | Your account's password |

Tap **Test connection**, then **Save and enable MQTT** after a successful test. The test does not send viewing information or verify Home Assistant discovery. You can skip MQTT if you only want to try media detection.

Never expose an unencrypted broker port to the internet.

### Step 5 — Finish and enjoy

Tap **Finish setup**. Start a film, video or song in one of your chosen apps. In Home Assistant, open **Settings → Devices & services → MQTT** and confirm your device's playback entities appear. A successful broker test is only the first check; confirm actual playback updates too.

Then [add AvoCARDo Player](home-assistant-card/README.md) to your dashboard. If you want viewing statistics, [install AvoCARDo History](home-assistant-history/README.md).

The setup guide is optional for existing users, and it does not enable extra internet metadata services or overwrite saved connection details unless you explicitly save changes.

For more help with each step, see the [full setup guide](docs/quick-start.md). The current card and History installation methods are manual. We're preparing [Marketplace and legacy HACS installation](docs/marketplace.md) so you can install the Player and optional History integration from Home Assistant.

## The easy way to set up your TV: scan, send, done! 📱 → 📺

Typing passwords, broker addresses and API keys with a TV remote is no fun. Set everything up on your Android phone first, then copy your chosen settings to your Shield or Android TV using a QR code.

The QR code pairs the devices; it does not contain your MQTT password or API keys. Your selected saved settings travel directly over your home network in an authenticated, encrypted transfer. No cloud account or upload is required.

### 1. Get both devices ready

- Install a compatible version of AvoCARDo on your phone and TV.
- Connect both to the same trusted home network. The phone can use Wi-Fi and the Shield can use Ethernet, provided they can reach one another over private IPv4. Guest Wi-Fi or isolated networks may prevent the connection.
- On your phone, complete the setup guide and save any extra settings you want to copy. Test your MQTT connection first.
- On the TV, skip the setup guide if it opens. You can grant its own media permissions after transferring.

### 2. Show a QR code on your TV

Using the TV remote, open AvoCARDo and go to:

**Backup and restore → Transfer over home network → Receive settings**

Choose your local network address if prompted. A pairing QR code will appear on the TV. Keep that screen open; the code is single-use and expires after two minutes.

### 3. Scan the TV with your phone

On your already configured phone, open:

**Backup and restore → Transfer over home network → Scan pairing QR**

Allow camera access if Android asks, then point the phone at the code on the TV. The destination address and pairing key are filled in automatically.

Choose which saved settings you want to send and tap **Send selected**. Keep both apps open during the transfer.

| What can I copy? | What's included? |
| --- | --- |
| MQTT connection | Broker address, username and password |
| Plex settings | Optional authorised server URL, token and lookup switch |
| TMDB and TVmaze | Metadata provider settings and TMDB credentials |
| SmartTube and YouTube | YouTube monitoring and legacy saved lookup preferences/key; external requests remain disabled in v0.2.57 |
| App preferences | Background monitoring and Plex, SmartTube and TiviMate monitoring choices |
| Spotify monitoring | Whether to monitor Spotify |
| TiviMate settings | Saved reader, live/VOD timing, guide, channel mapping, logo and display preferences |
| TiviMate EPG connection (optional) | Saved URL (may include credentials), refresh interval, guide slot, region and prior automatic refresh preference; deliberately unchecked by default |

Only saved values are copied. You can untick any category you do not need. The EPG connection is enabled for selection only if a source is saved. New categories use encrypted backup format v4; the app also reads v1–v3. Older apps can use a file only if they recognize its authenticated format label and schema. New exports use the AvoCARDo format. The current app can restore supported legacy MediaBridgeSettings backups.

### 4. Approve and finish on the TV

When the TV receives the encrypted settings, choose the categories to apply and tap **Restore selected**. Your phone's receipt confirms the TV validated the transfer, not that the settings have already been applied.

Your TV retains its own device name and unique MQTT ID. AvoCARDo never copies the sending device's identity through this transfer, so the two devices can have their own Home Assistant entities.

On the TV:

1. Review the restored connection settings and give the TV a recognisable name, such as Living Room TV. Save and test the MQTT connection.
2. Grant its own media / notification access, enable background monitoring and start persistent monitoring if desired. Optional TiviMate accessibility access must also be granted separately if you want that feature.
3. Turn on the MQTT switch. Restoring settings deliberately leaves broadcasting off until you are ready.
4. Play something and check the TV's new playback state in Home Assistant. Add a separate AvoCARDo Player card for it.

That's it — no retyping long credentials with your remote!

### A few useful things to know

- Android permissions, the receiving device's name and ID, local viewing history, Home Assistant dashboard designs, downloaded XMLTV guides and device-specific encryption keys are not transferred. Saved TiviMate preferences can be copied.
- Restore the optional EPG connection separately, confirming replacement of the existing source. The destination encrypts it with its own Android Keystore key. Both automatic and manual refresh require review and save first; HTTP permission is never transferred. MQTT and identity remain unchanged on an EPG-only restore. The public HTTPS-only profile rejects a backup containing a private HTTP source; omit the EPG category when transferring other settings across profiles.
- The backup password form uses a bounded scrolling body and fixed action footer on phone and TV. Privacy and screenshots offers a persistent, device-local opt-in to screenshots and screen recording throughout AvoCARDo, including setup, backup and QR pairing. Passwords remain masked by default; revealed credentials and pairing codes can be captured when enabled, so redact before sharing. Off by default; the choice is not included in backups or transfers.
- File export prepares and authenticates encrypted contents before opening the file picker, then verifies the actual saved bytes. Cancelling the password form creates no file. An interrupted or failed write can still leave an incomplete document; do not rely on a backup until verified.
- This is a one-time copy, not automatic synchronisation. To update settings later, repeat the transfer.
- Keep the QR and pairing key private. Anyone who obtains the live key could attempt to pair. Use a trusted network only.
- The transfer uses AES-256-GCM encrypted settings with an authenticated receipt. The QR carries only the temporary pairing address and random key. No settings are sent to a cloud service.
- If the QR expires or the transfer fails, open **Receive settings** again to create a new pairing code. If scanning is unavailable, use **Send settings manually** and enter the address and key displayed under **Manual pairing details** on the receiver.
- You can alternatively use **Transfer to another device (encrypted file)** and import the encrypted backup on the TV. Never restore your phone's identity to another device.

## Set up the media sources you use

You don't need to configure every app — just pick the ones you enjoy.

| Source | Setup at a glance |
| --- | --- |
| [Plex](docs/media-sources.md#plex--films-and-tv-series) | Enable monitoring; optionally add TMDB, TVmaze or authorised Plex server metadata. |
| [SmartTube](docs/media-sources.md#smarttube--youtube-videos-on-android-tv) | Enable media notifications in SmartTube; local media session only in v0.2.56. |
| [YouTube](docs/media-sources.md#youtube--android-phone-or-tv) | Enable experimental local monitoring; external lookups paused in v0.2.56. |
| [Spotify](docs/media-sources.md#spotify--music) | Enable monitoring and start a track — no Spotify key or login needed. |
| [TiviMate](docs/tivimate-setup.md) | Enable the optional channel reader, add an authorised XMLTV EPG and turn on public channel logos. |

### TiviMate: give live TV a little extra flavour

Start by allowing AvoCARDo's optional TiviMate accessibility reader to see the visible information bar. Then add an XMLTV file or a permitted automatic EPG feed in **Local TV guides / Automatic EPG refresh**. AvoCARDo supports up to four local guide slots, country tags, a configurable 1–24 hour automatic refresh interval and channel matching against the saved EPG.

To add logos, enable **Public channel logos**, download the worldwide logo catalogue, then enable **Allow external TV channel logos** in the Player's artwork settings. An optional approved XMLTV logo host is supported with additional restrictions. Film and episode VOD reading and optional metadata matching are covered too.

**[Full TiviMate setup: step-by-step EPG, automatic refresh, channel matching, logos and VOD →](docs/tivimate-setup.md)**

[Read the full source-by-source setup guide](docs/media-sources.md). These are optional features and depend on the information each app actually exposes. Programme and hidden-control estimates are not confirmed playback. In v0.2.63, visible advancing VOD position evidence can infer playing, and a stationary position with an unambiguous explicit Play or Resume action can infer paused, including supported accessibility action labels. An additional v0.2.65 candidate can infer paused after at least 15 seconds of continuously observed stationary timing following real advancement, with four fresh stationary samples, unchanged content, no competing session and no visible buffering or conflicting transport evidence. Inferred pauses are marked separately and may still be unlabeled buffering. The v0.2.66 candidate tolerates irregular visible-scan gaps up to 12 seconds, keeps diagnostic stationary counts even without an armed inference, and reports bounded reset reasons and scan intervals. Resume motion is evaluated against the latest scan after a stationary period. Hidden or ambiguous evidence remains unverified; live channel observation alone does not prove playback. History continues to exclude overlay-derived timing.

## See AvoCARDo Player in action

From a tiny now-playing card to a detailed media dashboard, choose a layout that suits your home.

> Illustrative promotional designs using fictional titles and device names, not live screenshots. Actual appearance, metadata and controls depend on your device, media source and card configuration.

### One card, different media sources

Films, online videos, music and live television in their own app colours.

<p align="center"><a href="docs/showcase/avocardo_player_media_card_grid.png"><img src="docs/showcase/avocardo_player_media_card_grid.png" width="650" alt="One card, different media sources — AvoCARDo Player illustrative design"></a></p>

### Make it your own

Compact layouts, artwork, detailed metadata and optional controls.

<p align="center"><a href="docs/showcase/avocardo_media_player_showcase.png"><img src="docs/showcase/avocardo_media_player_showcase.png" width="650" alt="Make it your own — AvoCARDo Player illustrative design"></a></p>


[Explore all four designs in the full showcase gallery →](docs/showcase.md)

## Make it yours

Choose which apps to monitor. Pick which information each app shows on your dashboard. Change artwork size, layout, colours, borders and playback controls using the visual editor. You can even add a shortcut to your History dashboard.

Plex, SmartTube, TiviMate, Spotify and optional YouTube monitoring use the information each app makes available. Some apps give more detail than others. TiviMate has an optional experimental channel reader. Not every app exposes a playback session all the time, so some information may be missing.

Extra artwork, episode details and genres can come from optional metadata providers. You decide whether to enable those lookups.

## Security, privacy and release checks

AvoCARDo is designed to work with your own Home Assistant installation and the MQTT broker you choose. Security is part of the release process, not an optional extra. This section explains what protections are implemented, what data is involved, and what has and has not been verified.

### Your media stays under your control

- **Local capture:** AvoCARDo reads available Android media sessions. It does not record your screen, provide streaming subscriptions or download the films themselves. You choose the apps to monitor and can turn monitoring off or revoke permissions.
- **Permissions:** Notification access is needed for media sessions. The optional TiviMate accessibility reader reads visible information-bar labels; it is not required for ordinary playback detection. Camera access is only needed for QR scanning.
- **Your own broker:** Playback metadata, artwork and availability are sent to the MQTT broker you configure. There is no mandatory AvoCARDo cloud account or relay.
- **Optional internet services:** Metadata enrichment, EPG refresh and external channel logos can contact your selected providers. These requests may disclose media search terms, identifiers or your IP address to those services. Read their terms and enable only the features you need.
- **Optional viewing history:** AvoCARDo History records statistics locally in Home Assistant. Title storage is off by default, retention is configurable, and the SQLite database is not independently encrypted. MQTT retained messages, HA Recorder and backups may preserve information separately, even after monitoring is disabled.

### Protecting connections and credentials

| Protection | How it works |
| --- | --- |
| Encrypted MQTT | Use `ssl://` with a trusted certificate and hostname matching the broker. The v0.2.51 candidate applies explicit hostname verification to both the setup connection test and ongoing MQTT monitoring. A failed TLS check must not be bypassed by switching to insecure transport. |
| Broker address validation | The v0.2.51 candidate uses the same broker URI validation for setup and ongoing monitoring. A successful setup test alone does not prove that playback delivery or discovery works. |
| Local MQTT option | `tcp://` is supported for trusted local networks or an encrypted tunnel. Plain MQTT itself does not encrypt credentials or playback data. Never expose a plain MQTT broker directly to the internet. |
| Saved credentials | MQTT connection credentials and supported provider secrets use an Android Keystore-backed AES-GCM settings facade; the EPG URL has a separate Keystore-backed store. Hardware backing depends on the device. Use a dedicated, restricted MQTT account. |
| Portable backups | Password-protected settings exports use AES-256-GCM authenticated encryption, with a randomly generated salt and nonce and PBKDF2-HMAC-SHA256 (600,000 iterations) to derive the encryption key. Use a strong, unique backup password. |
| QR settings transfer | Selected settings travel directly over the private home network using authenticated AES-256-GCM encryption. The QR code contains a temporary pairing address and random key, not your saved credentials. The pairing expires after two minutes and is single-use. Keep the live code private. |
| Restore safeguards | Select categories explicitly. Cross-device QR transfer preserves receiver identity. Ordinary restore disables MQTT until reviewed and re-enabled; EPG-only restore preserves MQTT and pauses all EPG refresh until reviewed and saved. Android permissions must be granted on each device. |
| APK signing | The project uses a persistent signing identity to support in-place upgrades. Private signing material is supplied through GitHub Actions secrets rather than committed to the repository. The v0.2.51 candidate switches distribution to a non-debuggable release build. |

Public AvoCARDo requires HTTPS for automatic EPG downloads, refuses redirects and never automatically downgrades to HTTP. Local XMLTV import remains available.

### Security checks and automated validation

The project uses GitHub Actions to build and check changes. Checks are tied to specific source revisions; a successful check is not a guarantee that every possible vulnerability has been found.

| Check | What is checked | Current status |
| --- | --- | --- |
| Source credential and privacy scan | Common API key and token patterns, embedded passwords, private-key headers, credentials in URLs, private IP addresses and identifying development references. | Initial tracked-text scan completed 8 December 2026. No matching credential or private-IP patterns; private development notes are excluded from planned public exports. |
| Signed Android build | Compiles the APK, runs Android lint, checks the signing certificate fingerprint and verifies required QR scanner classes are present. | The combined v0.2.67 candidate passed both Android Java compilation profiles and 641 counted regression tests and source checks before private signed build approval on 9 December 2026. The private v0.2.67 signed build and lint passed; the downloaded APK's v2 signature, signing certificate and content digest were independently checked. Physical-device and public-profile acceptance are separate gates. |
| Release-only APK | CI rejects an APK reporting itself as debuggable. | Release build validation passed; final physical-device acceptance pending. |
| MQTT security | Strict broker address validation and explicit hostname checks for TLS. | 13 isolated real-broker MQTT/TLS checks passed in the v0.2.67 review, including negative trust/hostname cases; actual Android device TLS acceptance remains outstanding. |
| Home Assistant History tests | Unit tests, integration structure and isolated Core config flow, clean installation, legacy database upgrade, entity identity and title opt-out. | All three intended isolated runtime tests passed. Full process restart and live broker not tested. |
| Dashboard JavaScript and browser checks | Combined module syntax, 11 headless Chromium test groups with fictional data, including controls, editor, save conflicts, title privacy and no external requests. | Passed; actual Home Assistant frontend and physical remote interaction remain unverified. |
| Marketplace packaging | Separate review packages for Dashboard and Integration, manifest and archive integrity checks. | Private preflight passed; official Marketplace/HACS acceptance and installation through the actual frontend pending. |
| Public distribution review | Clean allowlisted source export, review of images and metadata, commit identity, licences, release artifacts and documentation. | Private allowlisted source and package preflights passed; final rights, artifact and owner sign-off outstanding. No public release approved. |

### What still needs to be verified?

The initial scan is a pattern-based review, not an independent security audit or penetration test. Historical commits, old branches, logs and artifacts have not been exhaustively scanned. Image metadata, credential storage, negative tests for QR pairing and restores, TLS behaviour on real devices, permissions, diagnostics redaction, dependency licensing and public-installation testing remain release gates.

The development repository remains private. Public packages will be prepared from reviewed source snapshots, not by making the entire private repository history public. Never include personal settings, signing keys, private diagnostics or viewing history in a release.

### Android storage and transport

Android stores connection credentials and the saved EPG URL with AES-GCM using Android Keystore keys. Offline history payloads, including viewing titles and interval data, use a separate AES-GCM key. The SQLite envelope still holds app-private queue identifiers, timestamps, destination binding and enrollment metadata. Downloaded guides and preferences that are not credentials are app-private files. Home Assistant storage and MQTT retained messages have their own access and retention policies.

Android automatic backup and device transfer exclude app data. Explicit file exports are password-encrypted, and QR or manual LAN pairing uses a short-lived key and an authenticated encrypted payload. These transfers omit offline viewing records and Android Keystore keys. Screenshot consent stays local. Shared diagnostic reports can contain viewing titles and app-reported data.

Use MQTT over TLS or through a trusted encrypted tunnel. Plain MQTT exposes credentials and playback data to the network. The private EPG compatibility profile can send unencrypted HTTP to one approved host after explicit opt-in. The default profile uses HTTPS. MQTT off pauses history uploads; offline capture still requires separate opt-in, approval and active monitoring.

### Using AvoCARDo safely and reporting security issues

- Use a dedicated MQTT username and password with broker access limited to the required topics. Prefer TLS and keep the broker behind your firewall; never forward an unencrypted broker port.
- Keep Android, Home Assistant, the broker and AvoCARDo updated. Obtain APKs only from the project's trusted release location once public releases are available.
- Treat exported settings, QR codes, diagnostics, artwork and viewing history as private. Review and redact material before sharing.
- If you suspect a vulnerability, contact the maintainer privately via the repository's Security reporting facility once available. Do not post working exploits, credentials, private server addresses or unredacted logs in public issues. A private reporting channel will be confirmed before public release. See [SECURITY.md](SECURITY.md).

For more about data retention, permissions and troubleshooting, see [privacy and troubleshooting](docs/help-and-privacy.md). See the [security reporting policy](SECURITY.md) for responsible reporting and release requirements.

## Open-source licensing and credits

**AvoCARDo's original software is licensed under the [Apache License, Version 2.0](LICENSE) (SPDX: Apache-2.0).** The project owner approved this licence on 8 December 2026 for the Android app, Player and History. You may use, modify and redistribute the covered software under the licence terms, including preservation of relevant notices. See [NOTICE](NOTICE). The licence does not grant rights to third-party media, artwork, service credentials, logos or trademarks. The development repository remains private and public distribution has not been approved.

AvoCARDo uses Eclipse Paho MQTT, JourneyApps ZXing, AndroidX and other open-source libraries. Optional metadata and artwork may come from TMDB, TVmaze or the iptv-org channel/logo catalogue. External YouTube lookup remains disabled in v0.2.57 and Player 0.1.12-dev. Those libraries, data and images retain their own licence and usage requirements.

This product uses the TMDB API but is not endorsed or certified by TMDB.

TVmaze API data is provided under CC BY-SA; see [TVmaze](https://www.tvmaze.com/api). For the other providers and libraries, see [third-party credits and preliminary notices](THIRD_PARTY_NOTICES.md) and the [licensing review](docs/licensing-review.md). Android includes offline licence and credit files in **About and updates → Licences and third-party credits**. Player displays source credits for identified TMDB, TVmaze and YouTube metadata/artwork independently of optional source labels. The v0.2.67 private runtime inventory has 36 distinct exact-version dependencies and 150 detected copyright-header entries, independently matched to the corresponding notice sections. A private CI coverage guard flags missing or changed evidence. This is not a certification of notice completeness or provider permissions; actual device rendering remains unverified. Full third-party notices, approved provider branding, retention-policy compliance, contribution ownership and asset rights remain public-release gates.

## Need a hand?

Start with the [friendly setup guide](docs/quick-start.md), then see [common questions and fixes](docs/help-and-privacy.md). Include the app version and device model when reporting a problem, but never share passwords, tokens, private server URLs or unreviewed viewing reports.

## For developers

Android 0.2.72 (version code 74, package `uk.co.avocardo`) is the private Android acceptance candidate. The Android app publishes under `avocardo/` and retains configured `ac_` and legacy `mb_` device IDs. The separate Player and History components retain their existing Home Assistant release identities.

Build with JDK 17, Android SDK 35 and Gradle 8.9. Existing CI uses persistent signing secrets; never commit a keystore or its credentials. See [migration notes](docs/avocardo-migration.md). Licence, trademark, public-installation and full privacy reviews remain outstanding.

### Persistent monitoring recovery (v0.2.67)

Start persistent background monitoring explicitly on each device after updating. This device-local consent is not backed up or transferred, and is revoked by Stop persistent monitoring, disabling monitoring or restoring settings. The visible service uses Android-managed sticky restart only; no boot receiver, hidden service launch, wake lock, alarm or automatic battery exemption. Network-change callbacks observe connectivity state (not network names or addresses), remain bounded by MQTT retry backoff, and are removed on shutdown. Fresh captures remain mandatory; idle heartbeat is 60 seconds. Service, listener, battery restriction, capture failure and reconnection diagnostics are available without credentials. Android Doze and vendor restrictions can still suspend CPU/network; review the Android app battery settings if needed. Android force stop is not bypassed. Stopping the persistent service revokes permission for Android-managed service restart; it does not itself turn off the media listener or MQTT. Turn off Background monitoring to stop future capture, and disable MQTT to stop future publication. Revoking Android notification/accessibility permissions is also available. Existing retained broker messages and Recorder/History data are separate. The new monitoring health attributes are sent with the configured MQTT state and may be retained by the broker or HA Recorder; they describe service consent/state, listener readiness, capture failures, network event counts, connection counts and battery restriction flags, not network addresses or credentials.

### History v0.2.73 development

The private v0.2.73 branch adds an opt-in encrypted device history, an explicitly authorised read-only household view, and an optional configurable Home Assistant overview card. See [History setup, privacy and recovery](docs/history-v0273.md).
