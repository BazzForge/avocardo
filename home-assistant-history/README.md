# AvoCARDo History 📊

Curious how much time you've spent watching films, which apps you use most, or how many hours of horror you've watched this month? History is the optional part of AvoCARDo that keeps track for you.

## Get it working

Make sure your AvoCARDo app is already sending playback updates to Home Assistant. Download and extract the named `AvoCARDo-vX.Y.Z-source.zip` from [official releases](https://github.com/BazzForge/avocardo/releases/latest). Follow the [Home Assistant installation guide](../docs/home-assistant-install.md). Use only the branded integration for a new installation.

1. Copy the [avocardo_history](../custom_components/avocardo_history/) folder into your Home Assistant configuration folder's `custom_components/` directory.
2. Restart Home Assistant.
3. Go to **Settings → Devices & services → Add integration** and search for **AvoCARDo History**.
4. Pick the playback state sensors you want to include. Choose how long to keep the data (30, 90, 365 or 730 days).
5. Decide whether to store recent media titles. This is **off by default**, and you can leave it off to collect statistics without title history.
6. Finish the setup. Only one History integration instance is supported; you can include several devices in it.

Select **Install AvoCARDo History dashboard** during setup or in the integration's Configure options to create an administrator-only dashboard. **Show dashboard in sidebar** is optional. Its default route is `/avocardo-history/history`. For manual installation, register the packaged module at `/avocardo-history-assets/history-0110.js?v=<SHA-256 of history-card.js>` and use `type: custom:avocardo-history-query-card`. Storage-mode automatic installation updates the existing unique resource in place when the packaged JavaScript changes. For YAML-managed resources, compute the checksum of the installed `history-card.js` and update the query parameter manually. Do not register a duplicate module. The bottom-right footer identifies the frontend version actually loaded.

The dashboard opens to the current calendar month across all devices, with no filters applied. Choose Daily, Weekly, Monthly or All time beside the heading to change the period.

### Update an existing installation

Back up the Home Assistant configuration and History database, replace the existing branded integration files, and restart Home Assistant. Preserve the config entry and database in `.storage`. Do not remove/re-add the integration to upgrade. Do not enable both old and branded History integrations for the same playback sources. Legacy migration requires a separately verified database migration.

### Add or rename devices

Open the integration's **Configure** options and select additional playback sensors, including registered but currently unavailable devices. To display old and new identities for the same physical device together, use **Combine device history**, one `sensor.new_device_state=sensor.original_device_state` mapping per line. This groups the display and totals without rewriting stored identities. It does not deduplicate simultaneous playback credited to two different sensors. Do not use aliases to combine different physical devices.

### Optional offline recording

Only approve offline devices you control, using the exact MQTT device ID and selected sensor in **Offline devices**. Once an enrollment is committed, that device's accounting is journal-only; merely turning off offline recording does not restore live accounting. Do not enable this feature casually during an upgrade. An explicit migration is needed to change ownership. Compatible Android clients can download encrypted unfiltered daily, weekly, monthly and all-time household snapshots and combine only matching pending records using the server watermark and enrollment proof. Offline snapshots can lag sync or title-consent changes. Independent local-only history is never added to household totals.

## What do the numbers mean?

- Today, month and year show the recorded playback time in those periods.
- Films and episodes count distinct titles with recorded playback, not completed watches.
- A film can belong to several genres, so its time can appear under each. The overall playback total is not multiplied.
- Two devices playing at the same time count separately.
- Recording starts when you enable History. It cannot recover what you watched before installation. The time is a conservative estimate of device playback, not proof of someone watching.

Titles are optional and stored locally. Anyone with access to the relevant Home Assistant entities may be able to view the data; restricting a dashboard alone is not an entity-level privacy guarantee.

## Technical details

The details below describe the accounting rules and limitations for anyone who wants to know exactly how it works.

## Accounting
Only new, schema-2, confirmed playing sessions with a supported app, advancing position and plausible timestamp/velocity earn credit. The integration excludes overlay-derived TiviMate live/VOD observations. Pauses, stale/missing updates, large seeks, clock discontinuities and restart gaps are not credited. The first and last unconfirmed portions of playback may be lost; small seeks may not be distinguishable. Values are conservative estimates of device playback, not human attention. Simultaneous devices are summed as device-hours, not unique household hours. Distinct media IDs with credited playback are not completed-watch counts. No backfill.
Data in private .storage SQLite; date buckets use configured HA timezone. No raw MQTT payloads or provider credentials stored in playback history. With title retention enabled, bounded matched synopsis and public allowlisted poster/metadata URLs can be retained for the latest twenty activities; private Plex artwork URLs are not retained. Offline journal enrollment tokens and receipt digests are stored separately in the local database. Titles default OFF; title history is visible to HA users if enabled. Turning titles off nulls stored titles; deletion from filesystem backups or underlying SQLite freed pages is not guaranteed. Removing integration deletes its own DB; deselecting device stops future logging but existing data expires on retention. Detailed attributes excluded from Recorder via entity attribute exclusions; verify installed HA behavior and independently configured backups/Recorder. Storage is not encrypted. Reports show retained history only. Annual reports require sufficiently long retention.
The branded integration creates AvoCARDo History sensors. Check assigned entity IDs in HA before using examples. Older migrated installations can retain legacy identifiers.

## Genre statistics (0.1.1)
Films and episodes use the genre metadata already emitted by AvoCARDo. All supported genre tags receive the full confirmed playback duration (so Horror + Thriller can overlap); the separate genres_exclusive attribute divides time equally between labels for pie charts. Unknown or unsupported genres remain unclassified, not guessed. Film and TV totals are separate. Late metadata reclassifies retained rows sharing the same opaque media key. No additional external lookup in HA and no credentials copied. The Android app uses its existing opt-in metadata providers; upgraded TMDB and Plex episode lookup supplies series genres. Historical rows without matching metadata stay unclassified. Genre cache is retained only alongside playback rows. Genres are retained even with title history off.

## Recent video grouping (0.1.2)
Adjacent YouTube or SmartTube fragments with the same existing opaque media identity, app and device are combined in the recent list if the estimated break is no longer than five minutes. This also groups retained history without rewriting the database. Different videos and devices, longer breaks and Plex sessions remain separate. This is a display heuristic, not explicit ad detection: the current Android payload does not identify ad playback reliably. A quick replay may also group, and a separately reported advert title may interrupt grouping. No playback seconds are added, removed or backfilled. Existing records have no exact start timestamp; break duration is estimated from credited seconds.

## All-app grouping (0.1.3)
The same five-minute adjacent-session grouping now applies to all supported apps, including Plex, Spotify and TiviMate (confirmed playback only). A different credited title or app on the same device breaks the group. No database changes or added viewing time. A quick replay can also be grouped, and interruption length remains estimated from existing recorded intervals.

## Licence

Original AvoCARDo software: [Apache-2.0](../LICENSE). See [NOTICE](../NOTICE) and [preliminary third-party notices](../THIRD_PARTY_NOTICES.md). Experimental public distribution is available; official catalogue installation and wider compatibility verification remain pending.

### YouTube local-only observations (v0.2.56)

History continues to count advancing locally observed media-session intervals, not YouTube API analytics. New ingestion rejects YouTube/SmartTube observations explicitly marked as external YouTube metadata or thumbnails. Existing database rows are not automatically deleted; review legacy Recorder, backups and retention separately. See [privacy and deletion guidance](../docs/help-and-privacy.md).

## Continuous offline playback grouping (0.1.17)

Contiguous intervals for the same device, media and position are credited to one display session, while each upload receipt stays independent for exactly-once processing. Gaps, discontinuities and changed content start a new session. Existing rows are unchanged. Extra metadata expires when the activity leaves the latest twenty; playback totals remain subject to normal retention.
