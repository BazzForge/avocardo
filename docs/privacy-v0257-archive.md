# A little help along the way 🥑

## Frequently asked questions

**Do I need my own Plex server?**  
No. AvoCARDo can use the media session reported by the Plex app, including shared libraries. Optional server metadata lookup needs authorised access to a compatible server.

**Do I need API keys?**  
Not for basic playback or MQTT. TVmaze television lookup can work without an API key. TMDB enrichment requires your own credentials. YouTube external lookups are paused in v0.2.57.

**Is AvoCARDo a streaming app?**  
No. It displays information from supported apps and offers optional Home Assistant remote controls. It does not supply media or streaming subscriptions.

**Why are some fields missing?**  
Different apps report different information. AvoCARDo only shows what is available or reliably matched by optional lookups. Some Plex sessions can disappear intermittently. There is no guaranteed artwork or episode match.

**Can I use more than one device?**  
Yes. Install the app separately on each, give each a unique name and let it generate its own MQTT identity. You can add a Player card for each device and select multiple sensors for History.

**Can I set up my Shield without typing passwords on the TV remote?**  
Yes. Configure AvoCARDo on your phone first, then use the [QR pairing guide](phone-to-tv.md) to transfer selected saved settings over your home network. The TV keeps its own identity, and you approve the settings on the TV before enabling MQTT.

## If something isn't working

| Problem | First thing to try |
| --- | --- |
| No playback in AvoCARDo | Check Monitoring and permissions, refresh the checks, confirm media access and the app's monitoring switch. Start playback again. |
| SmartTube isn't detected | Make sure Disable notifications is unticked in SmartTube's Settings → Player → Dev. options. |
| Home Assistant isn't receiving data | Test the MQTT connection, save the details, enable MQTT and check discovery. |
| Artwork is missing | Check the artwork entity and the card's artwork visibility. Other supported providers may offer optional metadata enrichment. YouTube/SmartTube use session artwork only while external requests are paused. |
| Card doesn't appear | Check the JavaScript module resource paths and refresh the browser. |
| History isn't increasing | Make sure the integration includes the right state sensor and has received fresh confirmed playing updates with advancing position. Paused or unconfirmed playback is not counted. |

## Your data, your choices

- **Android:** Reads available media sessions using notification-listener permission. Optional TiviMate accessibility reading is limited to the app's visible information-bar labels. No screen recording. You can turn monitoring off or revoke permissions.
- **Home Assistant:** MQTT state and artwork are retained by the broker; HA Recorder may also save playback information. Disabling the app does not guarantee deletion of previously retained or backed-up data.
- **Internet lookups:** Optional providers receive the information needed for matching or artwork. TMDB and TVmaze have their own terms; YouTube API enrichment is disabled in the current Android and Player candidate. Plex tokens go only to the configured Plex server. External channel logos may also expose a request to the image host.
- **Credentials:** From v0.2.59, MQTT connection settings and provider credentials are encrypted using Android Keystore-backed AES-GCM. Upgrades migrate existing values without changing device identity. If secure storage cannot be opened, credential-dependent requests are blocked; restart the app and, only if necessary, explicitly reset the affected credentials and re-enter them or restore an encrypted backup. A hardware-backed key is not guaranteed on every device. Earlier copies in backups, filesystem history or previous app versions are not automatically erased. Portable settings backups are password-encrypted. Never share your backup password, credentials, tokens or private URLs.
- **History:** Local unencrypted SQLite data, with configurable retention and titles off by default. History removal deletes its own database, but independent backups and Recorder data need separate management.
- **Diagnostics:** Can include private media titles or other app-provided text. Review and redact before sharing.

AvoCARDo is an independent project, not endorsed by the streaming apps or metadata providers. Public distribution and provider-term checks are still in progress.

## YouTube data and deletion (v0.2.57)

This independent app reads local Android media-session fields for YouTube and SmartTube; it does not request YouTube Data API metadata or directly fetch thumbnails in this candidate. The app may send locally reported title, channel, video identifier, timing and artwork to the MQTT broker you configure. Home Assistant, its Recorder, and backups can retain these values. Disable monitoring or MQTT to stop future collection or transmission respectively.

To remove a legacy key and disable saved lookup options, use **Shared SmartTube / YouTube settings → Remove saved YouTube API key and disable external lookups**. This does not revoke the Google Cloud credential; revoke it in your own Google Cloud project if necessary. Existing encrypted exports can still contain it. **Diagnostics → Clear recent diagnostic history** clears the in-memory recent changes, not the current session or previously shared reports.

Upgrade each device that previously used external lookup. A successful fresh MQTT publish replaces its retained state/artwork; disconnected devices or other brokers can retain old payloads. Review legacy YouTube/SmartTube state and associated entities in Home Assistant Recorder; use the documented [Recorder purge tools](https://www.home-assistant.io/integrations/recorder/) for targeted entity cleanup after deciding which history to preserve. Review History retention, old database snapshots, exported reports and backups separately. No automatic destructive purge of existing HA data or backups occurs. New History code rejects marked legacy external observations. These measures do not establish deletion of every old copy.

[YouTube Terms of Service](https://www.youtube.com/t/terms) · [Google Privacy Policy](https://policies.google.com/privacy) · [YouTube developer policies](https://developers.google.com/youtube/terms/developer-policies).

### Proposed browser-only YouTube preview (not yet enabled)

The Player development branch contains a disabled preview prototype. If enabled after branding, provider and browser checks, a viewer would explicitly agree to the privacy notice and YouTube terms, enter a restricted API key for one request, and ask for the exact locally identified current video from the official YouTube app. The video ID and key would be sent directly to Google and an API-returned thumbnail may be requested from YouTube's image host. No OAuth or Google account login. The app would not write the returned metadata or thumbnail to MQTT, Recorder, History, HA state, card configuration, browser app storage or backups. A dialog would clear on close, current media change, visibility change, disconnect or five minutes, whichever comes first. Browser/network infrastructure may have its own logs or caching outside the app's control. Clearing the preview would not affect YouTube's own data. The user must obtain an appropriate API key and review [YouTube terms](https://www.youtube.com/t/terms), [Google privacy](https://policies.google.com/privacy) and [developer policies](https://developers.google.com/youtube/terms/developer-policies). The prototype does not currently send external requests. Existing local viewing information and old backups are handled separately.

## Privacy and deployment checklist for administrators

Use AvoCARDo on devices and media accounts you are authorised to monitor, and tell household members or other device users that playback information may be collected. Do not expose the MQTT broker or Home Assistant instance to untrusted networks. Give the broker account only the required topic permissions. Do not publish retained topics, Recorder exports, artwork, screenshots of real household viewing, encrypted backup passwords or diagnostic logs without review.

Start with local media-session monitoring and no optional metadata lookup, EPG or external logo requests. Enabling an optional service may disclose the media being matched, programme details or network identifiers to that service and may create copies in MQTT, Recorder or backups. Use only your own authorised credentials, feeds and server access, and review provider permissions before enabling them. TMDB developer access is for non-commercial use subject to its terms; TVmaze API data has separate attribution and ShareAlike conditions. The app licence does not grant a licence to third-party data or artwork.

For deletion, first stop future collection or transmission, then review the app's local settings and diagnostics, retained broker messages, Recorder, optional History data and independent backups. Do not remove the History integration as an upgrade step. If you want to remove title history, use its title opt-out setting; retention and backup copies are separate. Revoke a compromised provider token with the provider; removing it locally alone is not revocation. The maintainer cannot remotely delete information from your self-hosted instance. Before reporting a security issue, redact identifying information and use the private channel described in [SECURITY.md](../SECURITY.md) once available. This is technical privacy guidance, not a claim that every deployment satisfies applicable privacy law.

### Screenshots and screen recording

Privacy and screenshots → Allow screenshots throughout app is an optional device-local setting, off by default. Once enabled it remains on across restarts until switched off; it includes setup, backup and QR pairing windows. Passwords are still masked by default, but screenshots can contain revealed credentials, QR codes, private addresses or personal media metadata. Redact before sharing. AvoCARDo does not capture or upload screenshots itself. Android system or enterprise restrictions may still apply. This setting is not transferred or backed up.

### Persistent monitoring recovery (v0.2.67)

Start persistent background monitoring explicitly on each device after updating. This device-local consent is not backed up or transferred, and is revoked by Stop persistent monitoring, disabling monitoring or restoring settings. The visible service uses Android-managed sticky restart only; no boot receiver, hidden service launch, wake lock, alarm or automatic battery exemption. Network-change callbacks observe connectivity state (not network names or addresses), remain bounded by MQTT retry backoff, and are removed on shutdown. Fresh captures remain mandatory; idle heartbeat is 60 seconds. Service, listener, battery restriction, capture failure and reconnection diagnostics are available without credentials. Android Doze and vendor restrictions can still suspend CPU/network; review the Android app battery settings if needed. Android force stop is not bypassed. Stopping the persistent service revokes permission for Android-managed service restart; it does not itself turn off the media listener or MQTT. Turn off Background monitoring to stop future capture, and disable MQTT to stop future publication. Revoking Android notification/accessibility permissions is also available. Existing retained broker messages and Recorder/History data are separate. The new monitoring health attributes are sent with the configured MQTT state and may be retained by the broker or HA Recorder; they describe service consent/state, listener readiness, capture failures, network event counts, connection counts and battery restriction flags, not network addresses or credentials.
