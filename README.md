> [!WARNING]
> **WORK IN PROGRESS — EXTREMELY EXPERIMENTAL — DO NOT INSTALL ON PRODUCTION SYSTEMS**
>
> AvoCARDo is under active development and is not ready for general use. Features may be incomplete, unreliable or change without notice. This documentation describes both current functionality and the intended release; planned features are not yet available. **Do not install on a production system.** Use an isolated test environment and back up your data.
>
> **Experimental public releases.** Compilation, testing and APK verification must pass before a new version is distributed. Device acceptance may still be pending. See [GitHub releases](https://github.com/BazzForge/avocardo/releases) for the available versions and verification information.

<p align="center"><img src="branding/avocardo-app.svg" width="150" alt="AvoCARDo logo"></p>

# AvoCARDo


## See what's playing. Remember what you've watched.

![Home Assistant](https://img.shields.io/badge/Home%20Assistant-compatible-41BDF5) ![Android](https://img.shields.io/badge/Android-compatible-3DDC84) ![Android TV](https://img.shields.io/badge/Android%20TV-compatible-3DDC84) ![MQTT](https://img.shields.io/badge/MQTT-supported-660066) ![Apache 2.0](https://img.shields.io/badge/License-Apache%202.0-green) ![Open Source](https://img.shields.io/badge/Open%20Source-yes-green) ![Personal Project](https://img.shields.io/badge/Personal%20Project-AvoCARDo-698b36) ![AI-Assisted Development](https://img.shields.io/badge/Development-AI%20assisted-698b36)

<a name="what-is-avocardo"></a>

## <img src="docs/assets/avocado/overview.png" width="38" alt=""> What is AvoCARDo?

**AvoCARDo helps you see what’s playing and understand what you’ve watched or listened to, on Android, Android TV and in Home Assistant.** Track films, TV series, online videos, music, podcasts and audiobooks across compatible apps, display live playback information on your dashboard, and explore your viewing and listening history.

Use AvoCARDo Buddy on its own for local history, or connect it to Home Assistant through MQTT for live media cards and combined household statistics. AvoCARDo consists of three independently installable components. It works alongside your existing media apps; it is not a media player or streaming service.

[Getting started](#getting-started) · [Release channels](#release-channels) · [Supported media sources](#supported-media-sources) · [Screenshots](#a-first-look) · [User guide](docs/quick-start.md) · [QR setup](#easy-setup-and-device-recovery) · [FAQ](#frequently-asked-questions)

<a name="avocardo-now-playing"></a>

### <img src="docs/assets/avocado/now-playing.png" width="42" alt=""> AvoCARDo Now Playing

A customisable Home Assistant media card that displays what's playing, including available titles, posters, artwork, descriptions, playback progress and remote controls. Adjust the layout, colours and information to suit your dashboard.

<a name="avocardo-history"></a>

### <img src="docs/assets/avocado/history.png" width="42" alt=""> AvoCARDo History

An interactive Home Assistant dashboard that brings together your viewing and listening statistics. Explore what you watch, when you watch it, your favourite genres, the apps and devices you use, and recent activity. Create your own dashboard using a library of statistics cards, flexible layouts and themes.

<a name="avocardo-buddy"></a>

### <img src="docs/assets/avocado/buddy.png" width="42" alt=""> AvoCARDo Buddy

An Android and Android TV app that helps bridge the gap between media applications and Home Assistant. Some media apps provide limited playback information: Home Assistant may know something is playing without knowing exactly what. Buddy reads available media sessions and, for supported apps, uses additional local detection methods. Optional metadata enrichment can add more information and artwork. It communicates directly with your MQTT broker and can keep local playback history independently of Home Assistant or MQTT.

<a name="contents"></a>

## <img src="docs/assets/avocado/book.png" width="38" alt=""> Contents

- [What is AvoCARDo?](#what-is-avocardo)
- [Key features](#key-features)
- [A first look — screenshots](#a-first-look)
- [Recent improvements and testing](#recent-improvements-and-testing)
- [Supported media sources](#supported-media-sources)
- [Your data, your home](#your-data-your-home)
- [How it works](#how-it-works)
- [Getting started](#getting-started)
- [Release channels and updates](#release-channels)
- [Set up once — QR pairing and device recovery](#easy-setup-and-device-recovery)
  - [Phone-to-TV QR setup](#set-up-on-your-phone-scan-your-tv-and-youre-ready)
  - [Saved devices and identity recovery](#saved-devices-and-identity-recovery)
- [Make it your own](#make-it-your-own)
- [Media information and artwork](#media-information-and-artwork)
- [Frequently asked questions](#frequently-asked-questions)
- [Feedback and contributions](#feedback-and-contributions)
- [Licence and disclaimer](#licence-and-disclaimer)

<a name="key-features"></a>

## <img src="docs/assets/avocado/features.png" width="38" alt=""> Key features

Experimental functionality is subject to device compatibility and testing. Monitoring of explicitly selected compatible media-session apps, podcasts and audiobooks is available; additional music and podcast metadata providers remain planned.

### Now Playing

- Live playback information across multiple devices.
- Film and TV posters, album artwork, descriptions, progress and timings.
- Experimental Plex TV artwork choice (requires compatible Buddy and a matched Plex server lookup): main show poster by default, season poster or episode artwork, with automatic fallback. Existing movie and other media artwork is unchanged.
- Playback and remote controls where supported.
- Multiple media sources with source-specific appearance options.
- Customisable layouts, colours, text sizes and visibility using a visual editor.

### History

- Automatic playback history with daily, weekly, monthly, yearly and custom periods.
- Film, TV, online video, music, podcast and audiobook statistics.
- Hourly viewing patterns, viewing statistics, genres and recent activity.
- Device and application filters, period comparisons and exports.
- A library of statistics cards, drag-and-drop layouts, built-in and custom themes.
- Export selected cards as CSV, PDF or JPG with independent date ranges and Day, Week, Month and Year shortcuts. Visual exports retain the dashboard chart colours; they are summary reports, not complete event logs.
- Matching Android and Home Assistant export controls, including offline export of downloaded Android reports.

### Buddy

- Android phone, tablet and Android TV support. TV remote navigation uses directional focus for native menus and History, with visible focus outlines; mobile touch controls remain unchanged.
- Background monitoring and additional detection for supported applications.
- MQTT connectivity, individual device identities and automatic reconnection.
- Optional external metadata enrichment.
- Set up once on your phone and securely copy selected settings to your Shield or Android TV by scanning its QR code.
- Encrypted settings backups and manual transfer alternatives.
- Local saved-device directory, recipient selection for encrypted transfers and on-demand import of registered MQTT device names and IDs.
- Standalone local history and optional encrypted offline recording for household synchronisation.
- Welcome status, a dedicated navigation menu, History refresh and export icons, and optional standalone update notifications.

<a name="a-first-look"></a>

## <img src="docs/assets/avocado/overview.png" width="38" alt=""> A first look

Actual interface screenshots from Home Assistant and AvoCARDo Buddy, using fictional demonstration content or privacy-redacted examples.

<a name="now-playing--your-media-your-layout"></a>

### <img src="docs/assets/avocado/now-playing.png" width="32" alt=""> Now Playing — your media, your layout

<p align="center"><a href="docs/showcase/now-playing/layouts/minimal-compact-modern.webp"><img src="docs/showcase/now-playing/layouts/minimal-compact-modern.webp" width="920" alt="Minimal, Compact and Modern Now Playing cards displaying fictional media"></a></p>

<p align="center"><a href="docs/showcase/examples/plex-expanded-synopsis.webp"><img src="docs/showcase/examples/plex-expanded-synopsis.webp" width="440" alt="Plex — left artwork, episode details and expanded synopsis"></a> <a href="docs/showcase/examples/smarttube-right-artwork.webp"><img src="docs/showcase/examples/smarttube-right-artwork.webp" width="440" alt="SmartTube — right artwork, expanded synopsis and red app accent"></a></p>

*Examples of left- and right-positioned artwork, expanded descriptions and app-specific colours, using fictional media.*

<a name="configure-your-card-visually"></a>

### <img src="docs/assets/avocado/customisation.png" width="32" alt=""> Configure your card visually

The Home Assistant editor lets you adjust the layout, colours and visible media information with an instant live preview. Sample media can be used without sending commands to your devices.

<p align="center"><a href="docs/showcase/card-editor/layout.webp"><img src="docs/showcase/card-editor/layout.webp" width="440" alt="Now Playing visual editor with layout controls and TiviMate sample preview"></a> <a href="docs/showcase/card-editor/appearance.webp"><img src="docs/showcase/card-editor/appearance.webp" width="440" alt="Now Playing appearance editor with colours and Spotify sample preview"></a></p>

**[See all four card editor screenshots](docs/showcase.md#home-assistant-card-editor)**

<a name="history--understand-your-viewing"></a>

### <img src="docs/assets/avocado/history.png" width="32" alt=""> History — understand your viewing

<p align="center"><a href="docs/showcase/history/demo-gallery/overview-trends.webp"><img src="docs/showcase/history/demo-gallery/overview-trends.webp" width="920" alt="Home Assistant History totals, viewing trends and ranked fictional titles"></a></p>

<a name="buddy--android-and-android-tv-companion"></a>

### <img src="docs/assets/avocado/buddy.png" width="32" alt=""> Buddy — Android and Android TV companion

<p align="center"><a href="docs/showcase/buddy/media-sources.webp"><img src="docs/showcase/buddy/media-sources.webp" width="245" alt="Buddy media source selection"></a> <a href="docs/showcase/buddy/history-export.webp"><img src="docs/showcase/buddy/history-export.webp" width="245" alt="Buddy date ranges and export selection"></a> <a href="docs/showcase/buddy/backup-restore.webp"><img src="docs/showcase/buddy/backup-restore.webp" width="245" alt="Buddy encrypted backup and pairing setup"></a></p>

**[Explore the complete screenshot gallery](docs/showcase.md)** · **[Example exported report](docs/showcase/history/features/history-report-redacted.webp)** · [Latest release](https://github.com/BazzForge/avocardo/releases/latest)

<a name="recent-improvements-and-testing"></a>

## <img src="docs/assets/avocado/features.png" width="38" alt=""> Recent improvements and testing

- **Stable channel v0.9.30:** selectable Plex show and season posters with episode-artwork fallback. Use a compatible Now Playing card and configured Plex server; device acceptance is still required.
- **Beta v0.9.36:** optional MQTT network restrictions under MQTT connection. Choose home Wi-Fi and/or allow the app’s default VPN route. Away from approved networks, MQTT pauses while local monitoring and enabled offline recording continue. Existing settings remain unrestricted until opted in. Wi-Fi recognition requires optional Android location permissions, not GPS scanning. Samsung device testing remains pending.
- **Beta v0.9.35:** improved MQTT standby reconnect pacing, dead-client cleanup and fewer redundant automatic History downloads. Foreground media and existing safety limits are preserved; physical handset testing remains required.
- **Beta v0.9.34:** on-demand detailed media diagnostics, short-lived in-memory MQTT credential reuse and bounded recovery from explicitly retryable Keystore failures. Existing functionality is retained by design; physical-device acceptance and measured battery savings remain pending.
- **Beta v0.9.33:** strict update-channel separation, bounded artwork cleanup and queued-request guards, improved TV focus and recovery of incomplete MQTT discovery. Physical-device acceptance remains pending.
- **Beta v0.9.32:** experimental background-efficiency changes, a 120-second MQTT keepalive, reduced scheduled discovery refreshes and a compact Software updates panel. Physical-device endurance testing remains in progress; no battery-life improvement is guaranteed.

- **History (v0.6.9–v0.7.2):** CSV, PDF and JPG exports, selected cards, date ranges and matching chart colours.
- **Installation and updates (v0.7.3–v0.7.6):** separate experimental HA packages, clean install and restart-upgrade checks, improved retry behaviour and Marketplace packaging preparation.
- **Security and release checks (v0.7.7–v0.9.1):** stricter MQTT request parsing, privacy regression checks, APK asset integrity and exact dependency inventory review.
- **Interface and History (v0.9.2–v0.9.6):** persistent scrollbars, balanced Android History margins, calendar-aware comparisons, friendlier missing-history states, covered offline household comparisons and a simplified navigation menu. See the release notes for details.

- **Unified corners (v0.9.17 candidate):** the original Send settings 18dp curve is the shared shape for Buddy buttons, settings panels, navigation, TV dialogs and Android History controls. Visual acceptance pending. Both the light and dark themes share this dimension; the original QR tile shape is unchanged.
- **Navigation (v0.9.16):** software updates and troubleshooting share Diagnostics & updates; About and licences retains project information and attribution.
- **History display repair (v0.9.15):** live household reports include recovered SmartTube display titles; offline snapshots exclude external display metadata. Matched public TMDB/TVmaze posters are loaded natively with provider consent and bounded visible-list memory caching. Device validation pending.
- **Interface refinements (v0.9.14):** consistent native action spacing, grouped navigation, simpler settings panels, reduced idle UI refresh work and background Now Playing artwork decoding. Device performance and visual acceptance pending.
- **Avocado Soft (v0.9.13):** warm cream and olive-green light theme, matching dark palette, rounded flat native controls and QR action tiles. API-27+ navigation-bar styling is isolated from the Android 8.0 base theme. Phone and TV visual acceptance pending.
- **Device identity (v0.9.11–v0.9.12):** encrypted saved-device lists, targeted settings transfers, retained MQTT discovery import and improved recipient selection visibility. Physical-device validation of the discovery workflow remains outstanding.

**Maintainer testing — v0.9.1:** All seven reported checks passed, covering Welcome/Now Playing, History and thumbnails, exports, settings, retained history after updating, Shield remote navigation and Samsung update checking. These results do not certify clean installations, other devices or official Marketplace availability.

See [release notes](https://github.com/BazzForge/avocardo/releases), [device acceptance and readiness](docs/public-readiness.md) and [beta test guide](docs/beta-testing.md). The project remains experimental.

<a name="supported-media-sources"></a>

## <img src="docs/assets/avocado/sources.png" width="38" alt=""> Supported media sources

| Media application | Content |
|---|---|
| Plex | Films and TV series |
| TiviMate — **Experimental** | Live TV, films and TV series |
| SmartTube | Online videos and video podcasts |
| YouTube | Online videos and video podcasts |
| Spotify | Music and available listening-session information |
| AntennaPod and Smart AudioBook Player | Optional podcast and audiobook monitoring |
| Other compatible apps | Explicitly selected Android media-session apps; detection varies |

Depending on the application and device, available information can include titles, artwork, descriptions, genres, episode details, artists, albums and playback progress.

TiviMate uses optional experimental detection methods. Results can vary depending on your device, application version and configuration. Unsupported or unavailable information is not guaranteed.

<a name="your-data-your-home"></a>

## <img src="docs/assets/avocado/privacy.png" width="38" alt=""> Your data, your home

**Your media habits are your business, not mine.**

AvoCARDo is designed not to send your playback history to the developer. The project does not operate a cloud service or require a developer account or subscription; no advertising or usage telemetry is intended. Final privacy and network verification is pending. Your history stays within your own environment.

Optional external metadata services can receive the information needed for matching films, TV shows, programme guides, music, podcasts, audiobooks and artwork. Requests go directly to the relevant service and are subject to its own privacy policy and terms. MQTT communication goes directly to your configured broker. Saved device names and IDs are stored locally in encrypted settings and shared only through approved encrypted transfers. The optional device search reads retained discovery configuration from that broker; it does not subscribe to viewing activity.

**Your devices. Your history. Your data.**

<a name="how-it-works"></a>

## <img src="docs/assets/avocado/how-it-works.png" width="38" alt=""> How it works

AvoCARDo was originally created for the NVIDIA Shield, because I wanted more detailed playback information in Home Assistant. It has since grown to support compatible Android and Android TV devices.

1. **Detect:** Buddy reads available playback information from your media applications.
2. **Identify:** Buddy uses available metadata and optional enrichment to identify the content.
3. **Communicate:** If configured, it sends playback information directly to your MQTT broker.
4. **Display:** Now Playing displays the available information in Home Assistant.
5. **Remember:** History records confirmed playback, while Buddy can also keep its own standalone local history.

**Media apps → Buddy → optional MQTT broker → Home Assistant Now Playing / History.**

### Away from home? No problem.

With optional offline recording configured and approved in Home Assistant History, Buddy can store confirmed playback records locally using encryption when your MQTT connection is unavailable. When the connection becomes available again, it can synchronise the pending records automatically. No additional account, cloud service or manual transfer is required.

Standalone device history is independent of household history and does not require MQTT. It is not automatically added to household totals.

**Enjoy your media wherever you are. Buddy will remember it.**

<a name="getting-started"></a>

## <img src="docs/assets/avocado/getting-started.png" width="38" alt=""> Getting started

Choose the components that suit your setup. You don't need to install everything.

| What you want | Install |
|---|---|
| Personal history without Home Assistant | Buddy |
| Live information on your Home Assistant dashboard | Now Playing, plus Buddy for Buddy-backed devices |
| Combined viewing and listening statistics | History, plus Buddy for Buddy-backed devices |
| The full experience | Buddy, Now Playing and History |

**[Download the signed Android APK from the stable release channel](https://github.com/BazzForge/avocardo/releases/latest).** Stable is a distribution channel, not a guarantee of production readiness. All builds remain experimental. Home Assistant users can follow the [step-by-step Home Assistant installation guide](docs/home-assistant-install.md) using the named source ZIP from the same release. Marketplace catalogue availability has not been verified.

Start with the **[quick-start guide](docs/quick-start.md)**. See [media sources](docs/media-sources.md), [TiviMate setup](docs/tivimate-setup.md), [privacy and troubleshooting](docs/help-and-privacy.md) and [phone-to-TV pairing](docs/phone-to-tv.md) for additional help.

**Setting up a Shield or Android TV?** Configure Buddy on your phone first, then use [phone-to-TV QR pairing](docs/phone-to-tv.md) to avoid entering the same credentials with your remote.

**Experimental Shield Find remote:** On a compatible NVIDIA Shield, open **Diagnostics & updates → Shield remote locator**, test locally, then enable Find remote in Home Assistant. Buddy registers a button via MQTT while monitoring and MQTT are enabled. The updated Now Playing card can use this button automatically on the same device; existing script overrides are retained. Background activity launches may be blocked by Android, so a launch request does not confirm that the remote beeped. No ADB or additional integration is intended.

<a name="release-channels"></a>

### Release channels and updates

Both channels are experimental. Start on an isolated test device and keep backups.

| Channel | Where to download | Intended use |
|---|---|---|
| Stable | [Latest stable-channel release](https://github.com/BazzForge/avocardo/releases/latest) — `AvoCARDo-vX.Y.Z.apk` | More conservative updates; includes the matching source archive for Home Assistant |
| Beta | [All releases](https://github.com/BazzForge/avocardo/releases) — choose a signed `-beta.apk` prerelease | Volunteer testing of newer changes; no automatic TV deployment |

To try a beta, install the verified APK in place without uninstalling. The installed version label identifies a Beta build independently of your update preference. In compatible Buddy versions, enable **Receive beta updates** under **Diagnostics & updates → Software updates**; in v0.9.32 Beta, expand **Update settings** first.

**Release channel behaviour:** starting with v0.9.33, stable and Beta selections offer only their respective release channels. v0.9.32 and earlier beta-enabled updaters can still offer a newer stable-channel build; check the displayed release channel before accepting. Turning beta updates off checks stable releases only; it does not downgrade the installed app.

When an update is available, Welcome and Software updates offer release notes and **Download & install**. The updater verifies package identity, version, signing identity and downloaded APK integrity before opening Android's installer. Installation is always manual on Buddy.

Enable **Notify me when an update is available** for optional Android background alerts. Checks run approximately every six hours when Android permits, without Home Assistant or MQTT. For v0.9.32 Beta, this preference is under **Update settings**. See the [beta testing guide](docs/beta-testing.md) for acceptance checks.

**Android TV and NVIDIA Shield:** Some buttons that open Android permissions or accessibility settings may not launch the expected system menu. If this happens, grant the relevant permissions manually through your device's normal Android settings. The [user guide](docs/quick-start.md) explains the steps.

AvoCARDo is free and open source, with no subscription or developer account required.

<a name="easy-setup-and-device-recovery"></a>

## Set up once. Take your settings with you.

**One of Buddy's most useful features is getting another device ready without starting from scratch.** Configure AvoCARDo on your phone, then use encrypted QR pairing or a password-protected settings file to copy what you choose to your TV or another Android device. The saved-device list helps you set up additional devices and recover previous MQTT identities when reinstalling.

<a name="set-up-on-your-phone-scan-your-tv-and-youre-ready"></a>

### <img src="docs/assets/avocado/getting-started.png" width="32" alt=""> Set up on your phone, scan your TV and you're ready

**Set up once. Scan, send and approve. No more typing long passwords, MQTT addresses or API keys using your TV remote.**

Configure AvoCARDo Buddy on your Android phone first, then securely copy your chosen settings to your NVIDIA Shield, Android TV or another compatible device.

**Configure phone → scan the TV's QR code → approve selected settings on the TV.**

![Three steps: configure on your phone, scan the TV's pairing QR code, approve transfer on the TV. Encrypted local transfer; no cloud account required.](docs/assets/phone-to-tv-qr.svg)

1. **Configure:** Save your MQTT connection, media sources and optional provider credentials on your phone.
2. **Scan:** On your TV, open **Backup and restore → Transfer over home network → Receive settings**. On your phone, choose **Scan pairing QR** in the same menu and scan the code displayed on the TV.
3. **Transfer:** In **Send to**, keep the receiving device's ID for a new installation or choose its previous saved identity for a reinstall. Choose your settings, tap **Send selected**, then review and select **Restore selected** on the TV.

Your chosen settings (including a configured EPG connection by default) are transferred directly over your trusted home network using encryption and restored together in one confirmation. No cloud account is required. By default your TV keeps its own unique device identity; restoring a previous identity requires explicit confirmation on the destination. Grant its Android permissions separately, review the settings and enable MQTT when ready.

**[Follow the full phone-to-TV QR setup guide](docs/phone-to-tv.md)**

<a name="saved-devices-and-identity-recovery"></a>

### <img src="docs/assets/avocado/buddy.png" width="32" alt=""> Saved devices and identity recovery

**New TV? Reinstalled Buddy? Keep your existing device identity.** AvoCARDo remembers device names and their exact MQTT IDs in an encrypted local address book. With v0.9.12, you can populate it using existing MQTT discovery records instead of typing IDs by hand.

| Setting up a brand-new device | Reinstalling or replacing an existing device |
|---|---|
| Select **New device / keep recipient ID**. Your new TV or phone keeps its own identity, separate from your other devices. | Select the saved identity of the retired installation. After confirmation, your replacement can reconnect to the same existing Home Assistant entities, Now Playing cards and associated household History. |
| Copy selected connection details, app preferences and optional provider settings. | Copy the same settings, plus the intended previous device name and MQTT ID. |

**One address book, multiple devices.** Share it through encrypted QR or file transfers so another Buddy installation can help you recover your settings later.

1. Open **MQTT connection → Saved devices → Find registered devices** (also available under **Backup and restore** and the transfer recipient selector).
2. Review the detected devices and choose **Save selected**. Existing and legacy MQTT identities are supported. You can also add or edit entries manually.
3. When exporting an encrypted settings file or scanning a pairing QR, choose **Send to** and select the intended device. Choose **New device / keep recipient ID** for an additional installation.
4. On a reinstalled or replacement device, select and explicitly confirm the previous device identity when restoring. Review your broker settings before re-enabling MQTT.

The saved list is included in encrypted settings transfers and merged when the recipient approves the Saved devices category. It remains available locally after the broker is disconnected; it is not automatically synchronised in the background. Keep another installation or an encrypted backup so you can recover the list after uninstalling.

Discovery reads retained AvoCARDo MQTT configuration records, not playback data. It uses the existing broker credentials and requires read permission for the discovery topics. No additional Home Assistant integration, administrator recovery code or cloud login is required. Devices whose retained configuration was removed may need manual entry.

**Important:** Retire the previous installation before reusing its ID. MQTT and offline recording must be off and outstanding offline journal records/enrollment resolved before changing identities. Recovery does not merge duplicate history or recover deleted local recordings. Both ends need the updated Buddy version for the new transfer format. The [v0.9.12 experimental release](https://github.com/BazzForge/avocardo/releases/tag/v0.9.12) includes device discovery; physical-device acceptance of this workflow is still pending.

<a name="make-it-your-own"></a>

## <img src="docs/assets/avocado/customisation.png" width="38" alt=""> Make it your own

Everyone's Home Assistant dashboard is different, so AvoCARDo has been designed with customisation in mind.

### Now Playing

Create a media card that fits naturally into your existing dashboard.

- Adjust colours, text sizes and alignment.
- Choose which media information is displayed.
- Customise artwork size and positioning.
- Show or hide playback controls and progress bars.
- Configure borders, spacing and backgrounds.
- Tailor the appearance to different media sources.

### History

Build your own media statistics dashboard without needing to write YAML or code.

- Choose from a library of statistics cards.
- Drag and drop cards into your preferred arrangement.
- Create new rows and rearrange existing ones.
- Choose from four responsive card sizes.
- Filter statistics by device, application, content type and date.
- Save, import and export dashboard layouts.

### Themes

Choose from six built-in themes:

- Avocado — the original
- Ocean
- Amethyst
- Ember
- Graphite
- Arctic Light

Or create your own theme using the built-in colour editor, with individual colour pickers, HEX colour values and live previews.

Whether you prefer a minimalist media card or a comprehensive statistics dashboard, you can make AvoCARDo your own.

**[Explore the visual showcase](docs/showcase.md)** — examples include demonstration content and privacy-redacted interface captures, not compatibility certification.

<a name="media-information-and-artwork"></a>

## <img src="docs/assets/avocado/metadata.png" width="38" alt=""> Media information and artwork

AvoCARDo combines information provided directly by your media applications with additional metadata from supported external services.

### Metadata providers

The four proposed music and podcast services below are planned, not currently available. An audiobook provider is still to be selected.

| Provider | Information supplied |
|---|---|
| [TMDB](https://www.themoviedb.org/) | Films, TV shows, posters, backdrops, descriptions and genres |
| [TVmaze](https://www.tvmaze.com/) | Television series, episodes and artwork |
| [YouTube Data API v3](https://developers.google.com/youtube/v3) — **optional, experimental** | Video metadata, including titles, when available |
| YouTube public thumbnail images | Video artwork using a detected video ID; no API key required |
| [IPTV-org](https://github.com/iptv-org/api) | Worldwide television channel and logo catalogue |
| [Wikimedia Commons](https://commons.wikimedia.org/) | Television channel logo images |
| [Imgur](https://imgur.com/) | Television channel logo images |
| [MusicBrainz](https://musicbrainz.org/) — **planned** | Music, artists, albums and genres |
| [Last.fm](https://www.last.fm/) — **planned** | Additional music information and genres |
| [Podcast Index](https://podcastindex.org/) — **planned** | Podcasts, episodes and categories |
| [Apple Podcasts](https://podcasts.apple.com/) — **planned** | Supplementary podcast information |
| Your configured Plex server | Additional media information |
| Your configured XMLTV provider | Electronic Programme Guide information and available channel logos |

### Plex: choose the artwork you want

With v0.9.30 or a compatible later Buddy build and Now Playing card, a matched Plex server episode can provide separate show and season artwork. In the card editor, open **Artwork and poster → Plex TV artwork** and choose:

- **TV show poster (default):** the series' main poster.
- **Season poster:** the artwork for the current season.
- **Episode thumbnail:** the existing artwork for that episode.

Show and season preferences fall back to the other available poster, then existing media artwork. Films and other apps retain their existing artwork behaviour. The poster choice requires an enabled, matched Plex server lookup; a media session by itself may not expose show or season art. Update both components, refresh the dashboard and verify MQTT image discovery if the poster choices do not appear.

### YouTube and SmartTube: thumbnails and video titles

AvoCARDo's experimental online-video detection uses locally available playback information to identify videos. When a valid YouTube video ID is available, public YouTube thumbnail images can be loaded directly without a YouTube API key. Thumbnails may appear after a short delay; availability depends on the detected ID, network connection and YouTube.

**Device-tested — NVIDIA Shield (14 December 2026):** Correct video titles and thumbnails are now working in the tested Shield setup. This is a confirmed improvement over the earlier behaviour where channel names could appear instead of video titles. Compatibility with other devices, app versions and configurations is not yet guaranteed.

An optional YouTube Data API v3 key configured in a compatible Home Assistant History integration supports title lookup. Android's separate YouTube Data API lookup remains disabled in the public build. It is not required for basic monitoring or public thumbnail retrieval. A valid video ID and network access are needed for direct thumbnail retrieval; unavailable metadata may still result in fallback information.

To obtain your own API key for a compatible Home Assistant History installation that exposes YouTube metadata settings:

1. Open the [Google Cloud console](https://console.cloud.google.com/) and select or create a project.
2. Enable [YouTube Data API v3](https://console.cloud.google.com/apis/library/youtube.googleapis.com).
3. Under **APIs & Services → Credentials**, create an API key and restrict it to YouTube Data API v3. Apply compatible application restrictions where possible.
4. Enter the key in the compatible Home Assistant History integration's YouTube metadata settings, if available. Do not share the key in screenshots, logs or public repositories.

Google applies [API quotas](https://developers.google.com/youtube/v3/getting-started#quota) and [YouTube API terms](https://developers.google.com/youtube/terms/api-services-terms-of-service). Optional metadata requests and public thumbnail requests go to Google/YouTube and can reveal the requested video ID and connection information. No Google account sign-in is required in Buddy for public thumbnails. See [Google's privacy policy](https://policies.google.com/privacy).

### Television channel logos and programme guides

AvoCARDo Buddy uses the publicly available IPTV-org channel catalogue to identify television channels and their associated logos.

Channel matching is performed locally on your device using the downloaded catalogue.

You can also configure your own compatible XMLTV programme guide to obtain current and upcoming programme information, descriptions, broadcast times and available channel logos.

AvoCARDo does not supply television streams, IPTV subscriptions or access to paid television services.

### Your privacy

External metadata enrichment is optional. Wherever possible, AvoCARDo uses information already available on your device.

Metadata requests are made directly to the relevant providers. No playback information is sent to the AvoCARDo developer or a developer-operated cloud service.

### Acknowledgements

This product uses the TMDB API but is not endorsed or certified by TMDB.

TVmaze API data is provided under the CC BY-SA 4.0 licence.

AvoCARDo is an independent project and is not affiliated with or endorsed by the media applications, television broadcasters or metadata providers it supports.

All third-party artwork, channel logos, trademarks and metadata remain subject to their respective licences and terms of use.

<a name="frequently-asked-questions"></a>

## <img src="docs/assets/avocado/faq.png" width="38" alt=""> Frequently asked questions

**Is AvoCARDo free?**

Yes. AvoCARDo is a free, open-source personal project. There are no subscriptions, advertisements or paid features.

**Is AvoCARDo a media player?**

No. AvoCARDo displays information from your existing media applications, provides playback controls where supported and records your media history. It does not provide or stream media itself.

**Do I need Home Assistant?**

No. AvoCARDo Buddy can be used independently to record and explore your media history directly on your Android device.

**Do I need an MQTT broker?**

Only if you want to connect Buddy to Home Assistant.

**Can I connect multiple devices?**

Yes. Each device has its own identity, allowing you to view individual or combined playback statistics.

**Can I recover my previous MQTT ID after reinstalling?**

Yes. Use the saved-device directory, import registered devices from your broker, or transfer an encrypted settings file from another Buddy installation. Select the old identity only on its intended replacement. See [saved devices and identity recovery](#saved-devices-and-identity-recovery).

**Will Buddy work away from home?**

Yes. Buddy can record playback history in encrypted local storage and, when household offline recording is configured, automatically synchronise it when your MQTT connection becomes available again.

**Do I need API keys?**

Basic media monitoring does not require external API keys. YouTube and SmartTube public thumbnails can be retrieved without a key when a valid video ID is detected. Optional YouTube title/metadata enrichment and other metadata services may require your own API credentials. See [YouTube and SmartTube setup](#youtube-and-smarttube-thumbnails-and-video-titles).

**Why is some media information missing?**

Different applications share different amounts of playback information. AvoCARDo can only display information it can obtain or reliably identify.

**Does AvoCARDo provide IPTV channels or subscriptions?**

No. AvoCARDo displays information about media you already have access to.

**Does the developer receive my viewing history?**

No. Your playback history remains within your own environment. Optional external metadata requests are sent directly to the relevant providers.

**Can I customise AvoCARDo without writing code?**

Absolutely. Both Now Playing and History have built-in visual customisation controls.

**Can I contribute to the project?**

Of course! Feedback, bug reports, suggestions and code contributions are always welcome.

<a name="feedback-and-contributions"></a>

## <img src="docs/assets/avocado/feedback.png" width="38" alt=""> Feedback and contributions

Testing on a spare device? See the [beta testing guide and compatibility evidence](docs/beta-testing.md) for reproducible tests and safe reporting. The project remains experimental.

You may think this whole project looks like it's been created by AI. That's because it has! I have no coding skills, but this is far from a one-prompt AI project. I've invested a considerable amount of my own time directing the development, designing the interface, testing, troubleshooting and repeatedly refining AvoCARDo to suit my own needs. It's a personal project that I've decided to share with the community. **— B**

If you enjoy AvoCARDo and would like to buy me a coffee, you can support the project through GitHub Sponsors. It's entirely optional — AvoCARDo will remain free and open source.

[![Buy me a coffee — GitHub Sponsors](https://img.shields.io/badge/Buy%20me%20a%20coffee-GitHub%20Sponsors-ea4aaa?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/BazzForge)

AvoCARDo started as a personal project, but sharing it with the community opens up opportunities to make it even better.

I'd love to hear how you're using AvoCARDo, what works well and what could be improved.

You're welcome to contribute by:

- Reporting bugs or unexpected behaviour.
- Suggesting new features.
- Requesting support for additional media applications.
- Sharing your Now Playing card designs and History dashboard layouts.
- Testing on different Android and Android TV devices.
- Improving the documentation.
- Contributing code through GitHub pull requests.

### Reporting an issue

When reporting a problem, please include your AvoCARDo version, device model, Android version and Home Assistant version, where applicable.

Please remove any personal information, credentials, API keys or private server addresses from screenshots and diagnostic logs before sharing them.

### A little patience

As mentioned earlier, this is a personal project rather than a commercial product. I work on AvoCARDo in my spare time, so I cannot guarantee immediate fixes or support for every device and application.

Constructive feedback is always appreciated.

**— B**

<a name="licence-and-disclaimer"></a>

## <img src="docs/assets/avocado/licence.png" width="38" alt=""> Licence and disclaimer

AvoCARDo is free and open-source software, released under the Apache License 2.0.

You are welcome to use, modify and redistribute the original AvoCARDo software in accordance with the licence.

### A few things to be aware of

- AvoCARDo is an independent, community-focused personal project.
- The software is provided as-is, without warranty.
- Compatibility may vary between devices, applications and software versions.
- Updates to third-party applications may affect media detection.
- Some functionality, particularly TiviMate support, remains experimental.

AvoCARDo does not provide media content, television streams, IPTV subscriptions or access to paid streaming services.

### Third-party rights

The AvoCARDo software licence does not extend to third-party artwork, channel logos, trademarks, metadata or external services.

Please refer to the relevant provider's terms of use and licensing requirements.

### Further information

- [Apache 2.0 Licence](LICENSE)
- [Third-party notices](THIRD_PARTY_NOTICES.md)
- [Security policy](SECURITY.md)

Thank you for giving AvoCARDo a try. I hope it becomes a useful little addition to your setup.

**— B**

---

<p align="center"><img src="branding/avocardo-app.svg" width="64" alt="AvoCARDo"><br><strong>AvoCARDo</strong><br>See what's playing. Remember what you've watched.</p>
