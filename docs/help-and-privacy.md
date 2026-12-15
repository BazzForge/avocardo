# Privacy, data controls and troubleshooting

AvoCARDo is an independent experimental project for Android and Home Assistant. This document describes the current public test distribution, not a claim of an independent security audit or legal clearance.

## Your choices

- **Media access:** Android notification-listener access allows the app to inspect available media sessions. AvoCARDo uses playback metadata rather than everyday notification-message text. Optional Plex and TiviMate accessibility readers inspect supported app UI information. Enable only the readers you need.
- **This device's history:** Local recording is optional. Local history uses an Android Keystore-backed key to protect playback record payloads and has a bounded retention window of roughly 30 days. Database bookkeeping can still reveal timing and storage information. Device history does not automatically join household history.
- **Household history:** MQTT is optional. If configured, state and artwork may be retained in your broker and Home Assistant Recorder. Optional offline recording holds encrypted playback records pending approved household synchronisation. Downloaded household reports are encrypted on-device. Household retention and backups are separate.
- **Connections and settings:** MQTT and provider credentials use encrypted secure settings. Hardware-backed keys are not guaranteed. Explicit portable backups are password-encrypted; keep the password private. QR transfer uses authenticated encrypted local pairing, not a cloud account.
- **Updates:** The app checks the public GitHub release feed over HTTPS when opened. Optional background update alerts, off by default, perform metadata checks approximately every six hours when Android permits. GitHub receives ordinary connection information such as IP address and request headers; no playback history or MQTT credentials are required for the check. Turn alerts off in About and licences → Software updates. In-app checks can be paused for the current session. No automatic download or installation.
- **Diagnostics:** The standard safe report uses a fixed list of technical health fields and excludes raw media text, viewing history, addresses, identifiers and credentials. Review the preview before copying or sharing. Advanced full diagnostics may contain private titles, URLs and app-provided data; never post those publicly. The project does not operate a developer-hosted playback-history service.

## Optional external services

Start with local media sessions. Enable additional services only for content and accounts you are authorised to use. External requests may disclose identifiers, matching text and network information to the provider. From v0.9.8, Android provider lookups and connection probes explicitly disable HTTP response caching and request no-store handling. This does not prevent provider-side logging or replace the app's own documented data-retention controls.

| Service | When it may be contacted |
| --- | --- |
| TMDB / TVmaze | Optional media matching and artwork |
| Configured Plex / XMLTV endpoint | Optional authorised server or guide lookup |
| IPTV-org / image hosts | Optional channel catalogue and logo retrieval |
| YouTube | Optional SmartTube thumbnails from an exact video ID or session-provided URL; compatible Home Assistant History title lookup can use a user-configured key |

Android's separate YouTube Data API lookup remains disabled in the public build. Optional public thumbnail retrieval is distinct from that lookup; the history thumbnail database is not intended to persist externally fetched YouTube images. The Home Assistant integration's optional display metadata uses a bounded process-memory cache (five-minute successful lookup TTL, one-minute unsuccessful lookup TTL). Expired entries are removed when accessed or during the integration's normal maintenance cycle. Independent broker/Recorder/browser copies have different lifecycles. No blanket provider-policy compliance or complete deletion guarantee is claimed.

Review [YouTube terms](https://www.youtube.com/t/terms), [Google privacy](https://policies.google.com/privacy), [YouTube developer policies](https://developers.google.com/youtube/terms/developer-policies), [TMDB](https://www.themoviedb.org/privacy-policy) and [TVmaze](https://www.tvmaze.com/site/privacy). The software licence does not cover third-party artwork or services.

## Stop recording or remove information

1. Turn off Background monitoring and any optional media readers you no longer want. Revoke Android permissions if desired. Stopping only the persistent service does not necessarily stop the independent listener. Recovery requests require existing media access and enabled monitoring, are rate-limited, and do not bypass Android restrictions.
2. Turn off MQTT to stop future publication. Pause optional offline recording separately.
3. Use History settings to clear local history and downloaded household reports. Review queued offline playback separately before discarding it.
4. Review retained MQTT messages, Home Assistant Recorder, household History and independent backups on your own systems. Disabling the app or removing a key does not automatically remove copies already retained.
5. Remove unused provider credentials from app settings and revoke compromised keys with the provider. Clear recent diagnostics if necessary. Review exported backups separately.

**Household History access:** The Home Assistant dashboard query API requires an administrator. MQTT household report requests instead rely on your broker's authentication and topic permissions; a device ID in a request topic is not proof of identity. Only trusted household clients should have publish access to `avocardo/+/history/query/+` or subscribe access to `avocardo/+/history/result/+`. Restrict clients to their own permitted device topics where possible; do not give guests or untrusted IoT devices wildcard access. A shared or unrestricted broker account can expose household reports. Malformed, duplicate-field and excessively nested requests are rejected before scheduling a report, but this is not a substitute for broker ACLs.

Tell other household users about monitoring. Keep broker accounts restricted and do not expose plain MQTT to the internet. The app warns before testing or saving plain MQTT addresses because the protocol itself does not encrypt credentials or playback data. A trusted encrypted tunnel is a separate transport protection; the app cannot verify it. The maintainer cannot remotely delete records from your self-hosted systems.

## Saved devices and identity recovery

Buddy v0.9.11 replaces the earlier Home Assistant recovery-code workflow with a local encrypted address book. Open **Saved devices** in MQTT connection or Backup and restore. Add known names and MQTT IDs, edit or remove them locally, or learn the receiver's name and ID after a successful QR transfer. Each encrypted settings transfer includes the sender's saved list and its own identity as a directory entry; the receiver merges it when approving the Saved devices category. From v0.9.12, **Find registered devices** in Saved devices and the transfer recipient selector reads retained AvoCARDo state-sensor discovery configuration through the existing saved MQTT broker. A separate short-lived client subscribes only to homeassistant/sensor/+/state/config, filters AvoCARDo and legacy IDs, and never publishes or subscribes to playback data. Choose which names and IDs to save locally. Unrelated records are ignored and existing local names are preserved. The search needs broker read permission; registry-only devices whose retained MQTT records are absent may still need manual entry. No separate Home Assistant login, new integration, automatic background discovery or cloud synchronisation is required.

When exporting a transfer file or sending by QR, use Send to to choose a saved device, or keep the recipient's own identity for a new installation. The transfer includes the selected recipient's name and ID, not the sender's own identity as an active setting. The receiver must explicitly select and confirm the Device identity category to apply it. MQTT stays disabled after restoration until reviewed. Retire the previous installation first; duplicate IDs are not automatically fenced at the broker. The app blocks identity changes while MQTT or offline recording is enabled, or while a local offline journal is enrolled or has pending records.

The new encrypted directory format requires Buddy v0.9.11 at both ends for full functionality. Existing backup formats remain readable. New QR codes include a receiver name and ID; treat pairing codes as private. No Home Assistant change is required to use the new workflow. History integration 0.1.32 removes the superseded recovery-code endpoint from 0.1.31; existing History functionality is unchanged.

## Sharing Now Playing designs

From v0.9.7, the Home Assistant card's Copy design JSON excludes device titles, entity bindings, scripts, dashboard identifiers, History destinations, editor access and external artwork preferences. Importing a design or resetting its appearance preserves those local settings. Review any previously exported design before sharing; older versions could include a custom device title and channel-logo preference. Design JSON is not a credential backup, and custom appearance values should still be reviewed before publication.

## Exporting History

Use the export icon on Android or the updated Home Assistant History dashboard. Choose any History cards and CSV, PDF or JPG. Exports default to the currently loaded report and applied filters. Choose Day, Week (Monday to today), Month or Year in the export dialog, or edit the start/end dates. Local device presets are limited to 30 days of retained history. Choose different start/end dates in the export dialog to request a separate report without changing the dashboard period. The loaded downloaded Android report remains exportable offline; other household dates may require a connection. Date ranges outside retained coverage may be unavailable. CSV includes the available summary rows (up to 100 recent activities); PDF and JPG include multicoloured charts using the dashboard palette and compact card summaries, not a complete event log. Files are generated locally without external requests. Display-only artwork and recovered provider titles are excluded. Exported files may contain private recorded titles and are outside the encrypted app store. Android uses its document picker; Home Assistant uses your browser's downloads. Some TVs lack a document picker. History settings are in the Android main menu.

## Troubleshooting

| Problem | First thing to try |
| --- | --- |
| Nothing playing | Monitoring → Allow media access; check Media sources and start playback again. |
| SmartTube not detected | Check SmartTube's media notification setting. |
| No Home Assistant data | Check broker address, test connection, save MQTT settings and enable MQTT. |
| No local history | Open History settings; enable recording and select This device only. |
| Household report unavailable offline | Connect to Home Assistant and download the standard daily, weekly, monthly and all-time periods. Filtered/custom reports may need a live connection. An incomplete automatic download remains eligible for retry after the normal one-minute recovery cooldown; the previous downloads are retained. |
| No update alert | Enable the optional alert setting, allow Android notifications and check the Software updates channel. Force stop and battery policies may delay background checks. Use manual Check for updates as a fallback. |
| Card unavailable | Check the resource paths and follow the relevant Home Assistant installation guide. |

See the [quick-start guide](quick-start.md), [media sources](media-sources.md), [migration guide](avocardo-migration.md) and [security reporting policy](../SECURITY.md). For a public bug report, never attach private playback data, broker addresses, passwords, provider tokens, pairing codes or unredacted diagnostics.
