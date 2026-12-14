> [!WARNING]
> **WORK IN PROGRESS — UNSTABLE / EXPERIMENTAL**
>
> AvoCARDo is under active development and is not ready for general use. Features may be incomplete, unreliable or change without notice. This documentation describes both current functionality and the intended release; planned features are not yet available. **Do not install on a production system.** Use an isolated test environment and back up your data.

# AvoCARDo User Guide

**See what's playing. Remember what you've watched.**

A guide to AvoCARDo Buddy, Now Playing and History, written for users with no coding experience.

> **Pre-release documentation draft — not installation authorisation.** The instructions below are based on the existing AvoCARDo source and the agreed target release. Marketplace installation, the new Studio controls and the proposed music/podcast/audiobook providers must be checked against the final signed release before public distribution. Where the interface or provider implementation is not yet confirmed, this guide explicitly marks it as pending. Do not install experimental public repository builds.

## Contents

1. [Choose your setup](#1-choose-your-setup)
2. [Install and configure Buddy](#2-install-and-configure-buddy) — [Recommended phone-to-TV QR setup](#recommended-setup-for-android-tv-and-nvidia-shield)
3. [Monitoring and permissions](#3-monitoring-and-permissions)
4. [Standalone history](#4-standalone-history)
5. [MQTT and Home Assistant](#5-mqtt-and-home-assistant)
6. [Media sources](#6-media-sources)
7. [TiviMate: experimental support](#7-tivimate-experimental-support)
8. [Music and podcast enrichment](#8-music-and-podcast-enrichment)
9. [Offline recording and household history](#9-offline-recording-and-household-history)
10. [Backup, restore and QR pairing](#10-backup-restore-and-qr-pairing)
11. [Other Buddy menus](#11-other-buddy-menus)
12. [Install Now Playing](#12-install-now-playing)
13. [Customise Now Playing](#13-customise-now-playing)
14. [Install History](#14-install-history)
15. [Customise History](#15-customise-history)
16. [Troubleshooting](#16-troubleshooting)
17. [Privacy, credits and release checks](#17-privacy-credits-and-release-checks)

## 1. Choose your setup

AvoCARDo was originally created for the NVIDIA Shield, but also targets compatible Android phones, tablets and Android TV devices. You can choose any of the following setups.

| What you want | Install | Requirements |
|---|---|---|
| Personal history on your phone or TV | Buddy | Compatible Android device; no HA or MQTT required |
| Live media information in HA | Buddy and Now Playing | Home Assistant and MQTT for Buddy-backed devices |
| Household playback statistics | Buddy and History | Home Assistant and MQTT |
| All features | All three | Home Assistant, MQTT and compatible devices |

Now Playing is not a streaming player. It displays playback information and can control compatible existing players. History records activity; it cannot retrieve viewing that happened before recording was enabled.

## 2. Install and configure Buddy

The existing documentation targets Android 8 or newer; the final signed release must confirm its actual minimum Android version and tested device list.

1. On the final release page, select the signed Buddy APK intended for your device. Verify the published checksum and use only the trusted project release.
2. Open the APK with Android's package installer. If prompted, allow installation from that trusted source, then turn that installation permission off afterwards. On Android TV, transfer the APK over a trusted local network or USB and use a compatible file manager.
3. Open Buddy. The first-run **Setup guide** offers Welcome, media access, app choices, MQTT connection and Finish.
4. Grant media access as explained in section 3.
5. Enable only the media apps you actually use. Optional provider lookups can be added later.
6. If you want local history only, skip MQTT. Otherwise configure it as in section 5.
7. Finish setup and play a track or video. Return to Buddy and verify that it reports the available title and playback information.

### Recommended setup for Android TV and NVIDIA Shield

If you are installing Buddy on both your phone and TV, configure the phone first. There is no need to enter long MQTT credentials or API keys twice.

![Three steps: configure on your phone, scan the TV's pairing QR code, approve transfer on the TV. Encrypted local transfer; no cloud account required.](assets/phone-to-tv-qr.svg)

1. Install a compatible version of Buddy on both devices and connect them to the same trusted home network.
2. Complete setup on your phone, save the MQTT and optional media-provider settings you want to transfer, and test the connection if using MQTT.
3. Open Buddy on the TV. You can skip the initial setup guide. Navigate to **Backup and restore → Transfer over home network → Receive settings** to display a temporary pairing QR code.
4. On your phone, navigate to **Backup and restore → Transfer over home network → Scan pairing QR**. Allow camera access if prompted and scan the code displayed on the TV.
5. Select the settings you want to copy and tap **Send selected**. Review and choose **Restore selected** on the TV.
6. Keep the TV's own device name and identity, grant Android media/accessibility permissions separately, review and test the copied settings, and enable MQTT when ready.

The QR code pairs the devices; it does not contain your saved passwords. Selected settings travel directly over the local network using encryption. This is a one-time copy, not continuous settings synchronisation. See [section 10](#10-backup-restore-and-qr-pairing) or the [dedicated phone-to-TV guide](phone-to-tv.md) for supported categories, manual pairing and troubleshooting.

**Welcome menu:** View current media/connection information and reopen **Setup guide** at any time. The guide does not require an AvoCARDo account. Save any draft settings before leaving a screen.

**Updates on the Welcome page:** When Buddy detects an applicable newer release, an **Update available** panel appears on Welcome, showing version information and a **Download & install** button. You can also check manually under **About and licences → Software updates → Check for updates**. Review the release and Android's installation confirmation; the absence of a banner does not guarantee that a check succeeded.

## 3. Monitoring and permissions

Open **Navigation → Monitoring**.

1. Tap **Grant media / notification access**.
2. In Android's notification access settings, allow AvoCARDo. This permission exposes media sessions. Buddy is designed to read media playback information, not ordinary message contents.
3. Return and select **Refresh permission checks**.
4. Turn on **Background monitoring**.
5. For ongoing operation, tap **Start persistent background monitoring** and allow its service notification if prompted.
6. Play supported content; check that the title, state and available progress update.

| Option | What it does |
|---|---|
| Refresh permission checks | Rechecks Android media access and monitoring status |
| Grant media / notification access | Opens Android's permission screen |
| Background monitoring | Allows media capture; turn off to stop capture |
| Start persistent background monitoring | Authorises the visible Android-managed service on this device |
| Stop persistent monitoring service | Stops that service; does not necessarily disable media capture or MQTT |
| Open Android app / battery settings | Opens device settings to review battery restrictions and permissions |

If sideloaded apps are restricted, Android may offer **Allow restricted settings** in the app's system information page. Only grant this for a trusted APK. Android TV paths vary. Battery optimisation and deep sleep can interrupt monitoring; do not assume continuous recording after force stop. Optional Plex and TiviMate accessibility permissions are separate and must be granted on each device.

### Android TV and NVIDIA Shield — opening permissions manually

On some Android TV devices, including NVIDIA Shield, buttons such as **Grant media / notification access**, **Open Plex accessibility settings**, **Open accessibility settings** and **Open Android app / battery settings** may not open the expected Android system screen. This depends on the device and firmware; it does not necessarily indicate an AvoCARDo fault.

1. Press Home on the TV remote and open the normal Android TV **Settings** (gear icon).
2. For accessibility, look under **Device Preferences → Accessibility** or **System → Accessibility**, then find the relevant AvoCARDo Plex or TiviMate reader and enable it. On some devices services appear under a separate Installed/Downloaded services menu.
3. For notification access, look under **Apps → Special app access → Notification access**, or search Settings for Notification access if search is available. Allow AvoCARDo if the device exposes this permission.
4. For battery settings, open **Apps → See all apps → AvoCARDo** and review any available battery or background settings.
5. Return to Buddy, open **Monitoring → Refresh permission checks**, then test playback in the relevant media app.

Exact menu names vary by Android version and manufacturer. Some TV firmware may not expose every permission or setting; do not assume that an unavailable permission has been granted.

## 4. Standalone history

Home Assistant is optional.

1. Open **Navigation → History**.
2. Choose the device/local History view.
3. Enable **Keep encrypted history on this device**.
4. Play supported media for a short period. Pause and resume to check behaviour.
5. Return to History, choose a date range and refresh.
6. Apply available provider, device, content type and genre filters, then refresh again.
7. To stop collecting new local data, disable local history recording. To delete its stored records, use **Clear device history** after reviewing the consequences.

Existing implementation uses authenticated Android Keystore-backed encryption for local history. The documented development limits are 30 days and approximately 50,000 intervals; confirm release limits before publishing. Confirmed advancing playback is credited, not paused, stale or uncertain overlay activity. Local history and the household upload journal are separate stores: local-only records are not automatically added to household totals, and clearing local history does not clear the upload queue or Home Assistant history.

## 5. MQTT and Home Assistant

MQTT carries messages directly between Buddy and your chosen broker. Skip this entire section if using Buddy alone.

### Prepare the broker

1. In Home Assistant, follow the official [MQTT integration guide](https://www.home-assistant.io/integrations/mqtt/). Install a suitable broker if you do not already have one (the installation method depends on your HA deployment).
2. Create a dedicated MQTT account with only the permissions required for your devices and discovery. Do not use a public anonymous broker for private playback history.
3. Make sure HA connects to that broker and MQTT discovery is enabled.
4. Obtain the broker address, port, username and password. Prefer TLS with a trusted certificate. Never expose an unencrypted broker port to the public internet.

### Connect Buddy

1. Open **Navigation → MQTT connection → Connection settings**.
2. Leave **Enable MQTT** off while entering settings.
3. Enter the following values using your own credentials:

| Field | Explanation |
|---|---|
| Device name | Friendly, unique label, e.g. Living Room TV |
| Broker URI | `ssl://broker.example:8883` for TLS, or `tcp://broker.example:1883` on a trusted private network only; replace the example host and port |
| MQTT username | Dedicated broker account |
| MQTT password | Password for that account |

4. Tap **Test MQTT connection**. The test does not save settings or publish playback.
5. Tap **Save MQTT settings** and turn on **Enable MQTT**.
6. In HA, open **Settings → Devices & services → MQTT** and find the discovered playback state and artwork entities for the named device.
7. Start playback and confirm fresh state updates. Repeat separately for each device.

**Advanced device identity:** Leave the generated MQTT ID unchanged. **Restore existing MQTT device ID** is only for recovering the same physical device from a verified backup. Never duplicate it on another device. A different identity can split history into a new device.

## 6. Media sources

Open **Navigation → Media sources**. Enable each app you actually want to monitor. Basic Android session detection does not need a metadata API key. The exact media-source switches depend on the release. **I want everything**, where available, enables multiple options after a consent notice; selective configuration is preferable if you do not need all external services.

### Plex

1. Expand **Plex**, enable monitoring and start a film or episode.
2. Check Buddy for title, timing and artwork. You do not need your own Plex server or a Plex token for basic media-session monitoring.
3. To enrich metadata, use TMDB and TVmaze below.
4. If sessions are missing, open **Local Plex playback fallback**. Enable **Enable local Plex reader** only if needed and grant the separate accessibility permission using **Open Plex accessibility settings**. On compatible TV builds, **Experimental local Companion fallback** is another optional fallback; test it independently.
5. If a Shield starts a series theme but the episode title disappears, try turning off Plex **Settings → Experience → General Experience → Theme Music**. Force stop Plex from Android app settings, reopen it and test an episode. Restore your original theme setting if it does not help. Do not clear Plex app data.

#### Optional Plex server metadata

1. Expand **Plex server settings**.
2. Obtain authorised server access and a token using [Plex's official documentation](https://support.plex.tv/articles/204059436-finding-an-authentication-token-x-plex-token/).
3. Enter the **Plex HTTPS server URL** (origin only, without a library path or token in the URL) and **Plex access token**.
4. Enable **Enable Plex server metadata**, acknowledge the provider notice, save with **Save Plex settings** and use **Test Plex connection**.
5. Play a matching item. Server lookup is optional and depends on reliable identification. Never post your token in a support issue.

### TMDB — The Movie Database

1. Visit [TMDB](https://www.themoviedb.org/) and create/sign in to your own account if you want TMDB enrichment.
2. Open your [API settings](https://www.themoviedb.org/settings/api) and follow the current developer application instructions. Read and accept the applicable usage terms; do not use credentials belonging to someone else.
3. Copy your issued read access token or v3 API key.
4. In Buddy open **Media sources → Plex → TMDB and TVmaze**.
5. Enable **Enable TMDB metadata lookup** and acknowledge the provider notice.
6. Paste the credential into **TMDB API Read Access Token (optional)**.
7. Tap **Save TMDB settings** and **Test TMDB connection**.
8. Start a film or episode with identifiable information. Check for a reliable match and TMDB attribution.

A successful connection test does not guarantee a title match. TMDB requests can disclose the media being matched. This product uses the TMDB API but is not endorsed or certified by TMDB. See [TMDB API documentation and attribution guidance](https://developer.themoviedb.org/docs/faq).

### TVmaze

1. In the same **TMDB and TVmaze** submenu, enable **Allow free TVmaze TV lookup (no key)** and acknowledge its provider notice if shown.
2. Tap **Test TVmaze connection**.
3. Play an identifiable TV episode and check for its details. No TVmaze API key is needed for public TV lookup.
4. Follow the linked record attribution. TVmaze API data is available under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), with separate artwork rights. See [TVmaze API](https://www.tvmaze.com/api).

### SmartTube

1. Enable **SmartTube** monitoring in Buddy.
2. On the TV, open SmartTube **Settings → Player → Dev. options**.
3. Ensure **Disable notifications** is unticked.
4. Play a video; allow the session to update before returning to Buddy.
5. Check video title, channel, progress and available local artwork. In Now Playing use landscape/automatic aspect ratio.

The release is intended to retain locally available video thumbnails for history. External YouTube API enrichment and direct thumbnail downloads remain disabled; artwork depends on what the local session provides. Retained artwork feature needs final acceptance testing.

### YouTube

1. Enable **YouTube** monitoring and play content in the official app.
2. Confirm title and available locally reported artwork.
3. Use **Shared SmartTube / YouTube settings** to review provider privacy information. If an old YouTube API credential exists, **Remove saved YouTube API key and disable external lookups** removes the local saved key and disables lookup preferences. Revoke the key separately with Google if needed.

Local detection does not require a YouTube API key. Video podcast classification depends on the available metadata; a video is not automatically a podcast just because it has a long duration.

### Spotify

1. Enable **Spotify** in Buddy.
2. Where shown, enable **Record Spotify listening history** after reading the consent notice.
3. Play a song and check title, artist, album, timing and local cover artwork.
4. Test a podcast episode and audiobook as well in the final release. Their classification and history support are target-release requirements, not confirmed in this older source guide.
5. For Now Playing, use automatic or square artwork and enable artist/album details. Remote controls require a compatible HA entity.

Basic session monitoring does not require Spotify API credentials. Spotify access and any third-party enrichment must comply with applicable provider terms.

### Other apps — universal detection

**Target release; UI pending.** The proposed universal source uses available Android media sessions when no dedicated source handler exists. The guide will be updated with the actual switch or selection screen after implementation. Test each additional app by playing content and verifying its real app name, title, state and progress. Do not guarantee metadata that the app does not expose. No accessibility access to an unrelated app is implied by generic detection.

## 7. TiviMate: experimental support

AvoCARDo supplies no IPTV streams, playlists, subscriptions or EPG subscriptions. Use only services and guide data you are authorised to access. TiviMate overlay observations can be uncertain; estimates are not proof of confirmed playback and may not qualify for History accounting.

### Channel detection and permissions

1. Open **Media sources → TiviMate** and enable monitoring.
2. Expand **Channel detection and permissions**.
3. Enable **Enable experimental TiviMate channel reader**.
4. Tap **Open accessibility settings** and grant its reader permission. If the button does not open Android settings on your TV or Shield, follow the manual accessibility steps in section 3.
5. Tune a channel and display the TiviMate information bar. Check the observed channel and programme in Buddy.
6. Reopen the information bar when changing channel. **Clear last observed channel** removes a stale observation when troubleshooting.

The optional reader inspects supported visible labels; it is not a screen recorder and does not retrieve stream credentials.

### Live TV progress

**Continue estimated progress when information bar is hidden** can extend the estimate after a verified observation. Start with it off. Open the information bar for fresh evidence; hidden channel changes or pauses may not be detected. Estimated progress is labelled as such and expires. Do not treat an estimate as an exact record of viewing.

### Local TV guides — import a file

1. Obtain an authorised XMLTV `.xml` or `.xml.gz` file (not an M3U playlist).
2. Open **Local TV guides** and enable **Use imported local XMLTV guide**.
3. Choose **Guide slot (1–4)**. Replacing an occupied slot overwrites that guide.
4. Set **Guide country (optional)** to a two-letter country code such as GB, or leave it blank for an international guide.
5. Select **Import or replace selected guide**, choose the file, and review the result.
6. Use **Show imported guides** to confirm programme/channel counts and guide freshness.
7. Reopen the TiviMate information bar and verify matching programme details.

Use **Remove selected guide** to delete a slot. Existing guides expire after 48 hours in the documented development implementation; verify this for the final release. **Display programme times in UK time (Europe/London)** changes the display of verified times; otherwise device time is used.

### Automatic EPG refresh

1. Enable **Use imported local XMLTV guide** first.
2. Expand **Automatic EPG refresh** and enter the full authorised HTTPS XMLTV feed URL, not a stream or playlist address. Keep any embedded credentials private.
3. Choose **Refresh interval (hours, 1–24)** (12 is a reasonable starting example), guide slot and optional country.
4. Enable **Automatic refresh (save to apply)**, then **Save EPG source and refresh interval**.
5. Tap **Refresh EPG now**; verify success and check the guide list.
6. Keep monitoring enabled and authorise persistent monitoring if using scheduled refresh. Android can still delay background work.

Leaving the URL blank when editing an existing interval retains the saved source, where the interface supports this. **Forget saved EPG source** stops refresh and removes the saved source; imported guides remain until removed. **Change saved URL to HTTPS** assists conversion of an older source, after which refresh needs review. Public builds require HTTPS; private HTTP exceptions are not a public feature. Use file import if your guide has no suitable HTTPS endpoint.

### Channel matching and approved guide logo host

1. Check that the desired channel exists in a fresh guide. Note the exact observed channel name.
2. Open **Channel matching and approved guide logo host**.
3. Enter **Optional observed channel name**.
4. Search saved XMLTV data using **Search local EPG**, select the matching channel and choose **Fill mapping**; verify its channel ID and slot.
5. Tap **Save guide matching settings** and reopen the TV information bar.

The documented implementation supports one manual mapping; replacing it changes the previous mapping. Do not force an ambiguous channel match. For guide logo sharing, supply an approved public image hostname only (not a stream/login host or credential-bearing URL), enable **Share public channel logo links** and save. Only approved plain HTTPS links are suitable. The existing Now Playing renderer further restricts the accepted hosts.

### Public channel logos

1. Open **Public channel logos**.
2. Enable **Use public channel logo catalogue** and consent to its use.
3. Tap **Download / update worldwide logo catalogue** and check completion.
4. Tune a channel and display the information bar.
5. In Now Playing's visual editor, expand **Artwork and poster**, enable artwork and **Allow external TV channel logos**, then save.

Buddy downloads the [IPTV-org public catalogue](https://github.com/iptv-org/api), including `channels.json` and `logos.json`, and matches channel names locally. The verified source allows automatic public logo links from `i.imgur.com` and `upload.wikimedia.org`. Approved guide logos take precedence when usable. No individual channel queries are sent to IPTV-org. Loading an image can disclose the requested URL and IP address to its host. Not every logo is available; logo rights remain with their respective owners.

### VOD detection and timing

1. Keep the optional TiviMate reader enabled with accessibility permission.
2. Open **VOD detection and timing**.
3. Enable **Read VOD film and episode playback controls**.
4. Play a film or episode and open playback controls so title and timing information are visible.
5. Optionally enable **Estimate VOD progress with controls hidden** and set **Change VOD estimate limit** (existing choices: 5, 15, 30, 60 minutes or estimated end). An estimate can be wrong; choose a short limit if needed.
6. Enable **Match VOD films and episodes** only if you want external enrichment. Configure TMDB/TVmaze as in section 6.
7. Test pause/resume, navigation between content and leaving the app. If information becomes stale, reopen controls. Do not assume all inferred activity is recorded by History.

## 8. Music and podcast enrichment

These named providers are agreed target-release requirements. They are **not verified implemented** in the reviewed Android source. Final menu paths, credential fields, consent screens, rate limits, caching and attribution must be documented and tested before the public guide describes them as operational. The following is the proposed setup structure, not a claim that these switches already exist.

| Provider | Proposed use | Official starting point |
|---|---|---|
| MusicBrainz | Artist, recording, release and genre metadata | [API documentation](https://musicbrainz.org/doc/MusicBrainz_API) |
| Last.fm | Supplementary artist and genre/tag information | [API documentation](https://www.last.fm/api) |
| Podcast Index | Podcast and episode identification and categories | [Podcast Index](https://podcastindex.org/) |
| Apple Podcasts | Supplementary podcast identification and artwork, if permitted | [Apple Podcasts](https://podcasts.apple.com/) |
| Audiobooks | Book, author, chapter and cover metadata | Provider selection pending |

For each service the intended setup sequence is: (1) review the service and its privacy notice, (2) obtain your own credentials only where required by the final implementation, (3) enable the provider in the release menu, (4) save and test the connection where offered, (5) play a known item, (6) verify the match and attribution, (7) disable the service if not wanted. Basic Spotify monitoring remains separate. No developer-operated credential proxy or cloud is intended. Do not enable services or enter API keys using invented menus.

## 9. Offline recording and household history

Buddy has two separate local encrypted recording functions. Standalone device history works without HA (section 4). The optional offline journal is for delivering confirmed playback intervals to your own HA History when your connection becomes available.

1. Install and configure compatible HA History (section 14), including the device's playback state sensor.
2. In its **Configure → Offline devices** options, review and approve the exact device ID and selected sensor that you control. Confirm the accounting implications first.
3. In Buddy open **Navigation → Offline recording** and enable the offline journal/record offline history switch. Read the enrollment notice and confirm if appropriate.
4. Verify that enrollment and upload status are healthy while connected.
5. Disconnect from the broker in a controlled test. Play supported content with advancing timing; verify queued records increase.
6. Reconnect to your own broker. Keep MQTT enabled and verify pending records receive acknowledgement and household totals increase once, not twice.
7. In Buddy **History**, select **Household via Home Assistant** and refresh to retrieve the authorised household data over the existing MQTT connection. No second account is needed. Offline snapshots may be stale.

**Important:** After enrollment, the device uses journal accounting even when online. Pausing the journal stops new journal history; it does not automatically restore live accounting. Turning MQTT off pauses uploads, but pending records remain. Do not uninstall or clear app storage while records are pending. Documented queue limits: 30 days, 100,000 records or 64 MiB encrypted payload; blocked or expired records need explicit recovery. Confirm limits and recovery procedure in final release. MQTT ACLs determine who can query household data; protect history query/result topics and use only approved devices. Local standalone history is separate and not a substitute for this upload journal.

## 10. Backup, restore and QR pairing

Open **Navigation → Backup and restore**.

### Encrypted settings file

1. Select **Export settings to file** for a same-device backup, or **Transfer to another device (encrypted file)** to copy settings without the sender's identity.
2. Select the desired settings categories, including optional credential categories only if needed.
3. Choose and confirm a strong backup password. Save the encrypted file in a trusted location. Store the password separately.
4. Use **Verify existing backup file**, select the file and supply the password to check it before relying on it.
5. To restore, use **Import settings from file** and enter the correct password. Review the categories and confirm only those you want. Use same-device identity recovery only when restoring that exact device. Recheck permissions and connections before enabling MQTT.

Portable settings backups do not contain local viewing history, downloaded guide/cache files or HA dashboard designs. The optional EPG source credential is a distinct selection and is paused after restore until reviewed and saved. Android permissions, persistent monitoring approval and local screenshot preferences are not copied. Keep recovery backups private.

### QR pairing: phone to Shield or Android TV

1. Install compatible Buddy versions on both devices. Connect to the same trusted local network; wired TV and Wi-Fi phone can work if they can reach one another.
2. Configure and save your chosen settings on the phone.
3. On the TV, go to **Backup and restore → Transfer over home network → Receive settings**. Select a local address if prompted; keep the QR screen open.
4. On the phone choose **Scan pairing QR**, grant camera access if requested and scan the TV code. Alternatively use **Send settings manually** with the temporary details shown under **Manual pairing details**.
5. Select the settings to copy and tap **Send selected**. On the TV, review and choose **Restore selected**. Keep the TV's own unique identity.
6. On the TV review, save and test MQTT, grant media/accessibility permissions separately, and enable broadcasting only when ready.
7. Play content and verify a distinct device appears in HA.

The transfer is direct and encrypted on your local network. The temporary QR includes pairing information, not the saved passwords themselves. The documented code expires after two minutes and is single use. Treat it as a secret. The transfer does not continuously synchronise settings.

## 11. Other Buddy menus

### Diagnostics

| Control | Purpose |
|---|---|
| Advanced diagnostic readings | Inspect media-session, permission and service evidence |
| Clear recent diagnostic history | Clear recent diagnostic events, not current live state or playback history |
| Show / hide captured session data | Inspect the actual captured media fields locally |
| Share diagnostic report | Open the sharing workflow after a privacy warning |
| Copy diagnostic report | Copy the report after reviewing the warning |

Review reports locally and remove private titles, addresses, credentials, IDs and pairing codes before sharing. The developer receives nothing automatically; sharing is your choice. A diagnostic hint is not always proof of actual playback.

### About and licences

- **Software updates → Check for updates:** check GitHub for the applicable release. When an applicable update is found, the Welcome page displays the **Update available** panel. An update check contacts GitHub; it is not a playback history upload.
- **Pause update checks for this session:** suspend update checks for the current process/session.
- **Check a downloaded APK:** choose a trusted local APK and review package/signing/version/checksum information. A preliminary review does not guarantee trust; verify the published SHA-256 and let Android perform final signature/install validation. If signing information is unavailable, do not treat it as a match.
- **Download & install:** where offered in the final update workflow, review the trusted source and version, verify integrity and follow Android's install confirmation. Exact automatic update behaviour requires release validation.
- **Licences and third-party credits (offline):** read bundled licence and attribution details. Provider links open their official websites.
- **Open project on GitHub:** view the project, docs and issues. An optional GitHub Sponsors link, if retained, is voluntary and does not unlock functionality.

### Appearance & accessibility

1. Open the page and choose **Theme**: Night, Day, or Follow Android system.
2. Choose **Text size**: System default, Larger (+15%), Large (+30%) or Extra large (+50%), as supported by the reviewed app.
3. Enable high contrast if useful.
4. Save any other draft settings first, then tap **Apply appearance**; the app refreshes.

These are Buddy's appearance settings, separate from the six HA History themes. On Android TV, use directional buttons and OK to move through controls.

### Privacy

- **Allow screenshots throughout app** enables Android screenshot/screen recording access, including sensitive setup and pairing windows; leave off unless needed. Buddy does not itself capture or upload the screen. Android system restrictions may still apply.
- Read the displayed security information covering capture, storage, backup, transport and retention.
- To stop collection, disable monitoring or revoke Android media/accessibility permissions. To stop sharing to HA, disable MQTT. Disable optional lookups separately.
- Deletion of local history, pending journals, retained broker messages, HA History, Recorder data and backups are separate operations. Do not assume disabling monitoring erases them.

## 12. Install Now Playing

Now Playing is the proposed public name for the existing Player card. Home Assistant Marketplace distribution is an intended release feature, not yet confirmed accepted. On the release version, use the verified Marketplace listing or official installation guide. Do not install draft assets.

### Intended Marketplace installation

1. Open **Settings → Marketplace** (or HACS on applicable older HA versions).
2. Search for **AvoCARDo Now Playing** in dashboard/card listings. Install only the verified official project entry. If not available, consult the release documentation for the supported custom repository/manual option.
3. Follow the displayed installation and reload instructions; refresh your browser.
4. Edit the desired HA dashboard, select **Add card**, and choose the AvoCARDo Now Playing card.
5. Under **Device and source**, select the actual playback state sensor and artwork image entity discovered by Buddy. A supported generic HA source is a target-release option; use only final documented entity support.
6. Save and play something. Add a card for each desired device.

### Manual installation

Use the packaged JS module from the verified final release. The existing developer package uses the compatibility filename `viewmetry-card.js`, registered as a JavaScript module under `/local/viewmetry/viewmetry-card.js` after copying into the HA `www/viewmetry/` directory. The existing card type is `custom:media-bridge-card`. The final distribution filename/path and title may differ; do not load two versions or replace compatible IDs casually. Back up your dashboard first. In HA, Resources is under Settings → Dashboards (Advanced Mode may be needed). Register the release's documented module, refresh and add the card. Never use private Studio resources for a public installation.

## 13. Customise Now Playing

Open the card's visual editor, make one change at a time, use the preview and save. The preview does not send playback commands. The following categories are supported by the existing documented editor; final labels and options require a release walkthrough.

| Editor section | How to use it |
|---|---|
| Device and source | Select the correct playback state/artwork entities and available device label. |
| Media information | Choose visible fields such as title, artist, album, episode, year, rating, genre, director and synopsis; use only fields available for that source. |
| Visibility by app | Set global defaults; select Plex, SmartTube, TiviMate, Spotify, YouTube or other supported source for specific overrides. Inherit global settings where offered. |
| Artwork and poster | Choose visible position, size and aspect ratio; use poster for films, landscape for video, square for music or automatic. Enable external TV channel logos only if wanted. |
| Progress and timings | Show/hide progress, elapsed and remaining time. Verify pause/resume behaviour. |
| Remote controls | Choose compatible HA media_player/remote/script entities. Enable controls individually; Find remote needs a configured script. Test real actions safely. |
| Colours and background | Adjust text/element colours, font sizing, alignment, padding, borders, backgrounds and spacing where offered. |
| History shortcut | Enable the button and set the actual History dashboard path. Default existing path: `/avocardo-history/history`. |
| Settings access | Optional administrator-only cog/hold shortcut. Supply the storage dashboard URL slug and unique card ID; keep normal HA editing available. |

Provider-required credits are not an optional visibility setting. The app itself does not stream or decode media. Card controls use the HA entities you configure and depend on their supported actions. Final guide must include screenshots and an inventory of individual editor controls from the release JS, including advanced per-element settings.

## 14. Install History

### Intended Marketplace installation

1. Back up HA first. Open **Settings → Marketplace** (or HACS on applicable older versions).
2. Select the official **AvoCARDo History** integration listing once published and verified. Install independently of Now Playing.
3. Restart HA if required, then open **Settings → Devices & services → Add integration**.
4. Search **AvoCARDo History** and select your actual playback state sensors.
5. Choose retention (existing options 30, 90, 365 or 730 days) and decide whether to store media titles. Titles are off by default; opt in only if appropriate for your household.
6. Finish setup. Enable **Install AvoCARDo History dashboard** and optionally **Show dashboard in sidebar** during setup or via Configure.
7. Open the dashboard at the configured path (existing default `/avocardo-history/history`). Play media, allow confirmed updates to accumulate and verify totals.

For manual installation, the existing package uses `custom_components/avocardo_history/`; copy the verified release integration to this directory, restart and add the integration. Use the release-specific module resource if building a manual dashboard. The existing query card type is `custom:avocardo-history-query-card`. Do not register duplicate resources. The final guide must provide the actual resource URL.

### Configure and maintain History

- **Playback sensors:** select additional devices in Configure. Deselecting stops future recording; existing retained records may remain.
- **Retention:** select enough coverage for the reports you want. An annual chart cannot recover data already pruned.
- **Store media titles:** optional; disabling title retention does not erase independent copies such as backups and Recorder.
- **Combine device history:** use only to link old and new sensor identities for the same physical device; documented mapping is one `sensor.new_device_state=sensor.original_device_state` per line. This groups display/totals, not deduplication of simultaneous separate recordings.
- **Offline devices:** approve only known devices; see section 9.
- **Dashboard installation/sidebar:** optional, and separate from recording. Disable only after reviewing effects on edited dashboards.

Never remove/re-add an existing integration merely to upgrade it: removal can delete its database. Preserve the config entry, device IDs and a consistent database backup. Do not run both legacy and branded integrations against the same playback sources without a separately validated migration.

## 15. Customise History

The dashboard defaults to the current calendar month across devices. Select daily, weekly, monthly, yearly, all-time or custom date ranges as provided in the release. Use filters for devices, applications, content types, genres and date ranges. Compare actual recorded device playback, not human attention; simultaneous devices add separate device-hours. Genre labels may overlap. Distinct titles are not completed watches. Retained time is a conservative estimate.

### Build your own layout

The following features are present in private Studio development or agreed for the release; persistence, responsiveness and final control labels need rigorous testing.

1. Open the dashboard cog to enter layout editing.
2. Choose **Add card**, browse the card library, preview the available statistics and select the cards to add.
3. Pick a preferred size: Extra small (quarter width on wide screens), Small (third), Medium (half), or Full width. Narrow screens reflow automatically. Mixed rows may shrink preferred Small cards to fit.
4. Drag using the move handle. Hover between rows and drop at **New row** to create a row. **Join row** removes a forced break. Existing layouts may have different behaviour until the persistence fix is included in the release.
5. Use the card controls to move/remove cards. Individual title, chart, colour and filter settings are target-release features where not yet implemented.
6. Choose **Save layout** to keep edits or **Discard** to leave the previous arrangement intact. **Restore defaults** resets the draft. Layout presets offer a starting point; **Apply preset** changes the draft, not the playback database.
7. **Export layout** saves JSON; **Import layout** reads a compatible file for review before saving. **Export CSV** exports playback statistics for the selected data. Exports can contain private information; store them securely.

### Themes

1. Open **Cog → Theme**.
2. Choose Avocado, Ocean, Amethyst, Ember, Graphite or Arctic Light.
3. Preview the dashboard before selecting **Save theme**. Close without saving to restore the previous theme.
4. Select **Custom** to change individual colours using pickers or HEX codes: accent/buttons, dashboard background, card background, borders/grid lines, main text, secondary text, total-card gradient start/end and chart gradient.
5. Use **Reset custom** to restore the custom palette to the starting values.

Theme preferences in the reviewed Studio build are browser-local; cross-device theme sync is outstanding. Cross-device layout save including new row breaks also requires verification. No claim that every setting already persists on all devices until tested.

### Statistics cards

The reviewed Studio card library includes total playback, viewing over time, viewing habits, apps, devices, content types, all genres, film genres, TV genres, recent activity, viewing heatmap, most watched, period comparison, viewing insights and music statistics. Podcast and audiobook statistics are agreed additions. A small information control can expose explanatory notes or coverage limitations. Choose cards relevant to the data you collect rather than expecting every graph to be populated immediately.

## 16. Troubleshooting

| Symptom | Check first |
|---|---|
| No detected media | Grant notification access, refresh checks, enable monitoring and the source, start playback |
| Plex episode missing after theme | Try the documented Theme Music comparison; check the optional local fallback |
| SmartTube missing | Ensure Disable notifications is unticked in its player developer options |
| Spotify title missing | Check Spotify monitoring, active media session and permission status |
| TiviMate stale or blank | Reopen information bar/playback controls; verify reader permission and recognise experimental limitations |
| EPG not matching | Check fresh XMLTV guide, country, exact observed channel name and slot; verify any manual mapping |
| EPG download fails | Check authorised HTTPS URL, credentials and refresh result without posting the URL publicly |
| Channel logo missing | Download catalogue; check unambiguous match and Now Playing external logo setting |
| HA no data | Test MQTT, save settings, enable MQTT and verify broker discovery/ACLs |
| History not increasing | Check selected sensor, title opt-in if applicable, fresh confirmed advancing playback, and journal enrollment state |
| Offline queue not empty | Verify broker connection and acknowledgements; do not delete pending data or duplicate device identity |
| Layout/theme not saved | Refresh only after exporting draft; confirm backend compatibility and handle conflicts rather than overwriting another device's edits |
| Background stops | Review Android permissions and battery restrictions, start persistent monitoring again as needed |
| QR pairing fails | Same trusted network, receiver open, fresh code; try manual pairing or encrypted file transfer |
| APK update rejected | Verify release, package and signing identity; do not uninstall to bypass a signature mismatch if you need retained history |

When requesting help, include the version, device, Android version and HA version where applicable. Redact private values from all diagnostic reports and screenshots.

## 17. Privacy, credits and release checks

AvoCARDo is intended to operate without a developer cloud or telemetry. Your configured broker and HA instance can retain playback information. Buddy's encrypted device history and journal are distinct from the HA History SQLite store (documented as local and unencrypted); protect HA access and backups. Optional metadata lookups go directly to their providers and can disclose titles, identifiers or network details. Public catalogue matching is local, but fetching logos contacts their image hosts. Use your own authorised server/feed credentials; consider your household's consent. GitHub release checks are network requests separate from playback collection.

### Source references

- [AvoCARDo existing quick start](https://github.com/BazzForge/avocardo/blob/main/docs/quick-start.md)
- [Existing media sources guide](https://github.com/BazzForge/avocardo/blob/main/docs/media-sources.md)
- [TiviMate guide](https://github.com/BazzForge/avocardo/blob/main/docs/tivimate-setup.md)
- [Phone-to-TV guide](https://github.com/BazzForge/avocardo/blob/main/docs/phone-to-tv.md)
- [Android menu source](https://github.com/BazzForge/avocardo/blob/main/app/src/main/java/uk/co/avocardo/MainActivity.java)
- [Channel logo implementation](https://github.com/BazzForge/avocardo/blob/main/app/src/main/java/uk/co/avocardo/ChannelLogos.java)
- [Device and household history](https://github.com/BazzForge/avocardo/blob/main/docs/history-v0273.md)
- [Existing card documentation](https://github.com/BazzForge/avocardo/blob/main/home-assistant-card/README.md)
- [Existing History integration documentation](https://github.com/BazzForge/avocardo/blob/main/home-assistant-history/README.md)
- [Existing Marketplace plan](https://github.com/BazzForge/avocardo/blob/main/docs/marketplace.md)
- [Third-party notices](https://github.com/BazzForge/avocardo/blob/main/THIRD_PARTY_NOTICES.md)
