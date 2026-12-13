# Set up your favourite media apps 🥑

Start with the [five-step setup guide](quick-start.md). Enable each app's monitoring switch in AvoCARDo, grant Android media access and play something. Connect MQTT if you want the information in Home Assistant. No provider API keys are needed for basic media-session monitoring.

## Plex — films and TV series

1. Expand **Plex** and enable monitoring.
2. Play a film or episode. AvoCARDo reads the title, timing and artwork that Plex exposes through its Android media session.
3. For extra details, expand **TMDB and TVmaze** under Plex and enable **Enable external metadata lookup**. Enable **Allow free TVmaze TV lookup (no key)** for series/episode matching.
4. For TMDB enrichment, create your own API credentials in your [TMDB account settings](https://www.themoviedb.org/settings/api). Enter the read access token or v3 API key in **TMDB API Read Access Token (optional)**. Tap **Save TMDB settings**, then **Test TMDB connection**. **Test TVmaze connection** checks that the other provider is reachable.
5. Optional: if you have authorised access to a Plex server, expand **Plex server settings**, enter the HTTPS server origin and token, select **Save Plex settings**, test the connection and enable **Enable Plex server metadata**. Use an origin only, not a library URL or a URL containing a token.

You do not need to run your own Plex server. Shared libraries can work using the media session alone. Extra metadata depends on a reliable match; some sessions are intermittently missing. If no media is detected, check Android notification access and try starting playback again. Do not assume that the connection test guarantees a particular title match.

### Plex opens on Android TV but an episode is missing

If films work but an episode disappears after you hear a series theme, try this on the TV. On a Shield running Plex 2026.24.0, the original AvoCARDo v0.3.7 detected playback again after these steps.

1. In Plex, open **Settings → Experience → General Experience → Theme Music** and choose **Off**.
2. In Android TV settings, open **Apps → Plex → Force stop**. Leave app data intact.
3. Reopen Plex and play an episode from the series page. Look for the episode title and advancing position in AvoCARDo. Pause, check that the position holds, then resume.

Leave **Next Player** and audio settings unchanged during this comparison. If the result is the same both ways, restore your preferred theme volume. This procedure needs no server token, Plex Pass purchase, extra Android permission or phone configuration change.

A series theme can start a player without a media session. Some player versions can reuse that player for video. Android can then have movie audio while AvoCARDo has no controller to read. Device audio alone cannot identify an episode or distinguish pause from stop. An unconfirmed audio hint leaves the playback state and history alone.

With the optional local reader enabled and Plex in the foreground, diagnostics may show counts of media, music and movie audio. Music is a content type reported by Android. It does not identify a Plex theme. The notification check shows why a fallback scan did or did not recover a controller. No token is included. The server metadata setting needs an existing item identifier and cannot discover a missing local session.

## SmartTube — YouTube videos on Android TV

1. In AvoCARDo, enable **SmartTube**.
2. In SmartTube, open **Settings → Player → Dev. options** and make sure **Disable notifications** is unticked. This allows the media session to be visible to AvoCARDo.
3. Play a video without immediately returning to AvoCARDo, and check the Home Assistant state.
4. Artwork is taken from the Android media session when available. External thumbnail and API enrichment are paused in v0.2.57.

The Player's automatic artwork aspect ratio uses landscape for video thumbnails. Enable artwork in the card editor and select a visible artwork position.

## YouTube — Android phone or TV

Enable the **YouTube** monitoring switch; it is optional and still experimental. Play a video and check the local session; shared privacy settings apply to both apps.

### YouTube privacy and external lookups

v0.2.57 is local-media-session-only for SmartTube and YouTube. Optional Data API matching, connection tests and direct thumbnail downloads are paused, including when old preferences are enabled or restored. Existing keys remain saved unless you remove them via **Shared SmartTube / YouTube settings**. See [YouTube terms](https://www.youtube.com/t/terms), [Google privacy policy](https://policies.google.com/privacy), [API policies](https://developers.google.com/youtube/terms/developer-policies) and [privacy guidance](help-and-privacy.md). Missing artwork or extended metadata is possible.

## Spotify — music

Enable **Spotify** and start a track. AvoCARDo uses Android media sessions for the song title, artist, album, available cover art and playback timing. No Spotify credentials or API key are needed. In the Player, select square artwork, show artist and album, and configure the optional media-player controls if your Home Assistant device supports them.

## TiviMate — live TV and on-demand media

TiviMate can supply ordinary media sessions, plus an optional experimental reader for the information displayed on the TV. The reader, EPG and public channel logos are separate choices; enable only the features you want.

**[Follow the full TiviMate setup guide](tivimate-setup.md)** for live programme identification, XMLTV imports, automatic refresh, channel matching, logos and VOD details.

## Make each source look different

In AvoCARDo Player's visual editor, use **Visibility by app** to choose global defaults or override individual fields for Plex, SmartTube, TiviMate, Spotify and YouTube. Choose a poster or thumbnail position, font sizes, colours and borders. Optional remote controls require working Home Assistant media player, remote or script entities, and their supported actions vary by device.

[Player installation and customisation](../home-assistant-card/README.md) · [Privacy and troubleshooting](help-and-privacy.md)

## Provider attribution

TMDB credits and non-endorsement notice are available in Android **About and updates**, and Player shows credits for identified TMDB metadata/artwork. [TMDB API terms and attribution](https://developer.themoviedb.org/docs/faq) apply; commercial usage requires separate permission. TVmaze-sourced data links back to the relevant record where available and uses [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). See [TVmaze API licensing](https://www.tvmaze.com/api) for attribution and ShareAlike. Artwork can have separate rights. Apache-2.0 does not cover third-party data or artwork.

The planned Player preview uses a separate, short-lived browser-only path rather than restoring API enrichment to retained MQTT. It remains disabled until branding and live browser checks pass. It requires an exact locally identified official YouTube video ID and deliberate consent. No automatic title search or SmartTube API support is promised.
