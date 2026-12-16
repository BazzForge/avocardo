# TiviMate: live TV, EPG and channel logos 📺

AvoCARDo can show your channel, programme title, available schedule and logo in Home Assistant. It can also read visible film or episode information in TiviMate's on-demand player. You can start with channel detection, then add richer information one step at a time.

AvoCARDo does not supply IPTV subscriptions, streams, playlists or EPG subscriptions. Use a TiviMate installation and programme-guide source you are authorised to access.

## 1. Get live TV detection working

1. Open AvoCARDo and enable **TiviMate** monitoring.
2. Expand **Channel detection and permissions**.
3. Turn on **Enable experimental TiviMate channel reader**.
4. Tap **Open accessibility settings** and grant the AvoCARDo TiviMate reader permission on this Android device. Menu names vary by Android version.
5. Return to TiviMate, tune a channel and display its information bar using the remote.
6. Check AvoCARDo or the Home Assistant state sensor for the observed channel and programme information. Open the information bar again when changing channel or checking a new programme.

The reader inspects visible TiviMate labels only; it does not record the screen, extract stream URLs or read IPTV login details. It is optional and you can disable it or revoke its permission at any time. Last-observed channel and estimated timing are not proof of current playback.

**Live TV progress:** In v0.2.62, a recent verified channel observation can remain a hidden-player candidate for up to 60 seconds by default, with fresh same-package foreground evidence and an empty bounded scan. The existing **Continue estimated progress when information bar is hidden** option extends candidate retention within the existing 30-minute observation limit. Timing estimates also expire at the estimated programme end; active estimation stops on a recognised non-player layout or foreground exit. An empty layout, cached channel and schedule are not proof of playing. Reopen the information bar to confirm the channel; hidden channel changes and pauses may be missed. History excludes unconfirmed overlay-derived playback.

## 2. Add an EPG (electronic programme guide)

An EPG is a TV schedule. XMLTV is a common format for storing it. With a matching, fresh XMLTV guide, AvoCARDo can check programme timings and enrich the information it has observed with available descriptions and next-programme details.

AvoCARDo does not automatically copy the EPG from TiviMate. Obtain an authorised XMLTV file (.xml or .xml.gz) or XMLTV feed URL from your own provider. An M3U playlist is not an XMLTV guide.

### Option A — import an XMLTV file

Use this option if you already have the schedule saved on your phone or TV.

1. Expand **TiviMate → Local TV guides**.
2. Enable **Use imported local XMLTV guide**.
3. Choose **Guide slot (1–4)**. Start with slot 1. Importing into an occupied slot replaces that guide.
4. Optionally enter a two-letter country code in **Guide country (optional)**, for example GB, US or DE. Leave blank for an international guide.
5. Tap **Import or replace selected guide** and select the .xml or .xml.gz file.
6. Tap **Show imported guides** to check the channel and programme counts. Open the TiviMate information bar again and look for a verified match.

You can store up to four guides locally. Each expires 48 hours after import, so replace it regularly. **Remove selected guide** deletes that slot. Guide data is private to the Android device and is not included in QR transfers or portable settings backups.

### Option B — let AvoCARDo refresh an XMLTV feed automatically

Recommended if your authorised provider supplies a working HTTPS XMLTV URL.

1. In **Local TV guides**, enable **Use imported local XMLTV guide**.
2. Expand **Automatic EPG refresh**.
3. Enter your provider's full XMLTV URL in the source field. Do not paste a playlist or stream URL. If the feed URL includes credentials, keep it private.
4. Choose **Refresh interval (hours, 1–24)** — 12 hours is a reasonable starting example, not a required value.
5. Choose **Automatic refresh guide slot (1–4)**. A successful refresh updates that slot, so avoid selecting a slot containing a different guide you want to keep.
6. Optionally choose the guide's country, or leave it blank for an international feed.
7. Turn on **Automatic refresh (save to apply)** and tap **Save EPG source and refresh interval**.
8. Tap **Refresh EPG now** to download the first schedule. Check the progress and result, then use **Show imported guides** to confirm the guide is populated.
9. Ensure TiviMate monitoring and the local-guide switch remain enabled. Start persistent monitoring from **Monitoring and permissions** so scheduled refresh can run while that service is active.

Automatic refresh is not a guarantee of Android background execution. Check the last successful refresh periodically. When changing the interval, leave the URL field blank to retain the saved source. **Forget saved EPG source** stops automatic refresh; previously downloaded guides remain until you remove their slots separately.

**Security:** Public AvoCARDo requires HTTPS for downloads; redirects are blocked. The URL is encrypted with Android Keystore and excluded from diagnostics. Configured EPG connections are selected by default for encrypted backup and QR transfer; deselect them if not wanted. Restore them with other categories in one confirmation. Supported HTTPS sources retain refresh preferences. HTTP URLs may be transferred as saved settings, but the public build cannot download them; HTTP permission is never copied.

### Programme time zone

In **Local TV guides**, optionally enable **Display programme times in UK time (Europe/London)**. Otherwise verified times use the device's time zone. Conversion is shown only when the guide or observed clock is validated; UK daylight saving is handled automatically. The original TiviMate times are retained.

## 3. Fix a channel that doesn't match its guide

Some IPTV providers use channel names different from the names in XMLTV. First verify the guide is fresh and contains the channel. AvoCARDo prefers country-appropriate matches and can use a uniquely verified worldwide programme match. It will not simply guess when multiple candidates remain.

1. Tune the channel in TiviMate, open its information bar and note the exact channel name reported by AvoCARDo.
2. Expand **Channel matching and approved guide logo host**.
3. Enter that exact name under **Optional observed channel name**.
4. In **SEARCH SAVED EPG**, enter a channel search term and tap **Search local EPG**.
5. Choose the correct channel from the results, then **Fill mapping**. Confirm the XMLTV channel ID and guide slot. Alternatively enter the exact channel ID and slot manually.
6. Tap **Save guide matching settings**.
7. Reopen the information bar and check the new programme match.

There is one manual mapping in this build; saving another replaces the previous one. The observed name and channel ID must both be supplied or both left blank. Programme title and timing verification still apply, even with a manual channel mapping.

## 4. Add channel logos

There are two optional ways to obtain logo URLs. They do not require access to IPTV stream credentials.

### Recommended: public channel logo catalogue

1. Expand **TiviMate → Public channel logos**.
2. Enable **Use public channel logo catalogue**.
3. Tap **Download / update worldwide logo catalogue**.
4. Wait for the download to complete. Refresh the catalogue after upgrading if the old cache does not support worldwide matching.
5. Tune a channel and reopen the information bar. AvoCARDo matches channel names and country where possible, or a unique worldwide channel identity. Ambiguous matches may be left blank.

The catalogue uses public channel and logo information from [iptv-org](https://github.com/iptv-org/api). It does not download playlists or streams. The app automatically accepts public HTTPS images from i.imgur.com and upload.wikimedia.org. An available logo is not guaranteed for every channel.

### Optional: use a logo from your XMLTV guide

If your authorised guide contains a suitable public logo link:

1. Open **Channel matching and approved guide logo host**.
2. Enter the trusted public image hostname in **Approved public logo host (optional)**, e.g. upload.wikimedia.org — just the hostname, not a full URL.
3. Enable **Share public channel logo links** and tap **Save guide matching settings**.
4. Reopen the TiviMate information bar. A matching, plain HTTPS URL from the approved host can be shared.

Never approve an IPTV login or stream server. Private hosts, signed URLs and credential-bearing links are not suitable. When a permitted XMLTV logo is present, it takes priority over the independent catalogue.

### Show the logo on your Home Assistant card

This last step is important: logo sharing in the Android app does not automatically make it visible in the Player.

1. Open the AvoCARDo Player visual editor.
2. Expand **Artwork and poster**.
3. Enable artwork, select a visible position (left or right works well for live TV), and turn on **Allow external TV channel logos**.
4. Save the card.

For safety, this version of the card only loads plain HTTPS links from i.imgur.com or upload.wikimedia.org, without login, port, query string or fragment. An XMLTV logo from another approved host can be reported by Android but will not render in this card. When the browser loads a logo, the image host may see its IP address and the requested image. Leave external logos off if you prefer not to make those requests.

## 5. Films and TV series on demand (VOD)

TiviMate is more than live television. If you use its on-demand player:

1. Keep the optional channel reader enabled and its accessibility permission granted.
2. Expand **VOD detection and timing**.
3. Enable **Read VOD film and episode playback controls**.
4. Play a film or episode and display its playback controls. AvoCARDo needs the visible title, year or episode markers, and elapsed/duration information.
5. If desired, enable **Estimate VOD progress with controls hidden** and choose **Change VOD estimate limit** (5, 15, 30, 60 minutes or until estimated end; default 30 minutes).
6. For optional enrichment, enable **Match VOD films and episodes**. Configure the shared TMDB token, TVmaze setting and **Enable external metadata lookup** under Plex → TMDB and TVmaze. See the [Plex guide](media-sources.md#plex--films-and-tv-series). Film matching uses title/year/runtime; episode matching requires exact series, season, episode and title evidence.

Visible advancing positions can infer playing; stationary progress requires an unambiguous explicit Play or Resume action before paused is inferred. v0.2.63 accepts narrowly allowlisted clickable node labels and accessibility ACTION_CLICK labels, including Resume playback and Play video; stationary motion is reported separately. No accessibility actions are executed. In the v0.2.65 candidate, when no action label is available, a pause can be inferred only after prior real advancement, at least 15 seconds of continuously visible stationary timing and at least four fresh stationary observations of the same content/duration. The v0.2.66 candidate extends the bounded scan-gap tolerance to 12 seconds (still requires 15 seconds and four distinct observations, counted at least 750ms apart), distinguishes stationary-but-unarmed counters from qualified inference, and reports last reset, current reason, armed status and interval via MQTT. Resume motion uses the latest scan interval after a stationary clock. Gaps over 12 seconds, hidden or incomplete scans, seeks, start/end positions, competing/native sessions, visible buffering/loading indicators and conflicting actions invalidate inference. A buffer without an accessible indicator can still look paused. MQTT distinguishes observed evidence, inferred pause, native session and unconfirmed playback; the Android display labels inferred pauses. Existing HA cards may display the standard paused state without the new confidence label; consult the evidence attributes. No overlay playback contributes to confirmed History accounting. Film lookup preserves the original title first, then allows a single recognised quality prefix or EN fallback without relaxing exact title/year/runtime/uniqueness checks. Hidden-control estimates require evidence of advancing visible playback and are never extended beyond the estimated end. Hidden pauses, seeks and buffering cannot be confirmed. Estimates and last observations are labelled as such, corrected by a later visible reading, and excluded from confirmed History accounting. No IPTV credentials are sent to the metadata providers.

## 6. Troubleshooting

| What you see | What to check |
| --- | --- |
| No channel detected | Media access, TiviMate switch, separate reader switch and accessibility permission; display the information bar. |
| Channel but no programme | Make sure the XMLTV guide is enabled, fresh and has the correct channel and programme. Confirm the information bar. |
| Guide download fails | Check authorised source URL, HTTPS, reachability, valid XMLTV format and progress/status. Do not share the URL or credentials. |
| Wrong programme or ambiguous channel | Check country/slot, search the saved EPG and save an exact manual mapping. Verify observed title and timing. |
| Logo missing | Enable catalogue or approved XMLTV logo sharing, refresh catalogue, verify the channel match, then enable external TV logos in the card. Check the card's host restrictions. |
| Automatic refresh not running | Check both guide and TiviMate switches, saved automatic refresh, interval and persistent monitoring service. Non-sensitive schedule-status attributes distinguish disabled, due, within interval and review-required settings; they do not guarantee Android background execution. |
| Live or VOD timing stops updating | Show the information bar or playback controls again. Hidden timing is deliberately limited and unverified. |

## 7. Moving settings from phone to TV

Use [QR pairing](phone-to-tv.md) to copy MQTT, Plex, TMDB/TVmaze, monitoring, TiviMate settings and the saved EPG connection together. Downloaded guide files, caches, Android permissions and device encryption keys are not transferred. Keep EPG credentials private.

### Experimental guide selection (v0.9.21)

On supported layouts, Buddy attempts to match the focused programme to its channel row and detail panel, then carries that information forward after a matching selection event and transition into the full-screen player. Merely browsing the guide does not count as watching. The result is a candidate, not confirmed playback. Only a current unambiguous schedule slot is accepted. Reopen the banner if the match fails. Hidden estimates remain bounded by the observation limit and programme end. Physical Shield testing is pending.
