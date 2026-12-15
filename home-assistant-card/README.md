# AvoCARDo Now Playing (Player) ▶️

See what is playing and make the card look the way you want, right inside Home Assistant.

## 1. Add the card files to Home Assistant

This is the supported manual test-install method. Download and extract the `AvoCARDo-vX.Y.Z-source.zip` asset from [official releases](https://github.com/BazzForge/avocardo/releases/latest). Use the files from the same release, not a mixture of development branches. See the [Home Assistant installation guide](../docs/home-assistant-install.md) for prerequisites and update steps. Marketplace catalogue installation is not yet verified.

1. Copy [viewmetry-card.js](viewmetry-card.js) from the extracted `home-assistant-card` folder into your Home Assistant configuration folder under `www/viewmetry/`. Create that folder if necessary. The branded History integration serves its own card; do not add the old standalone History module for a fresh installation.
2. In Home Assistant, open **Settings → Dashboards → Resources** (the Resources menu may require Advanced Mode in your user profile).
3. Add `/local/viewmetry/viewmetry-card.js` as a **JavaScript module**. Use only one resource URL for the Player.
4. Refresh your browser or reopen the Home Assistant app.

The old filenames are intentional: they keep existing installations compatible. Don't install two versions of the same card resource together.

## 2. Put the Player on your dashboard

1. Open the dashboard you want to edit, enter edit mode and choose **Add card**.
2. Look for **AvoCARDo Player**. If it does not appear, add a **Manual** card and paste:

```yaml
type: custom:media-bridge-card
```

3. Open the card's visual editor. In **Device and source**, select your device's AvoCARDo playback state sensor and artwork image entity. These are created by MQTT discovery. Your actual entity names may differ.
4. Save the card and play something on your device.

**You're done!** The card should show whatever playback information your app provides.

## 3. Make the card yours

| Settings section | Try this |
| --- | --- |
| Media information | Choose whether to show the year, genre, rating, director and other details. |
| Visibility by app | Choose Global for all apps, or select Plex, SmartTube, TiviMate, Spotify or YouTube to override individual fields. Use Global to inherit defaults. |
| Artwork and poster | Change artwork position, size and aspect ratio. |
| Progress and timings | Show or hide the progress bar and elapsed or remaining time. |
| Remote controls | Select a compatible Home Assistant media player or remote entity. Controls depend on the selected device's supported actions. |
| Colours and background | Change the card's appearance. |
| History shortcut | Turn on the optional history button and enter the path of your History dashboard. |

Use the preview to see changes before saving. The preview never sends playback commands. Remote actions are optional. **Find remote** can use an experimental MQTT button exposed by a compatible NVIDIA Shield running Buddy v0.9.19 or later with the feature enabled. The card matches the media sensor's device, or you can select the button explicitly. A configured script override takes priority. Background activation is subject to device testing.

For quick access to settings outside dashboard edit mode, use the optional **Settings access** section. Enter the storage dashboard's URL slug and a unique card ID, then choose the cog or hold gesture. This is administrator-only; standard Home Assistant editing remains available. Skip this advanced option if you prefer editing in the normal dashboard editor.

### Visual editor and live preview

<p align="center"><a href="../docs/showcase/card-editor/appearance.webp"><img src="../docs/showcase/card-editor/appearance.webp" width="760" alt="Appearance settings and sample media preview in the Player editor"></a></p>

[View the Setup, Layout, Appearance and Media editor screenshots](../docs/showcase.md#home-assistant-card-editor).

## 4. Add the History dashboard (optional)

First [install AvoCARDo History](../home-assistant-history/README.md) and select its optional dashboard installation setting. The default path is `/avocardo-history/history`. For a manual dashboard, register the packaged `/avocardo-history-assets/history-0110.js` resource as a JavaScript module, create an administrator-only panel view and add:

```yaml
type: custom:avocardo-history-query-card
```

The branded query card reads the integration's dashboard endpoint. The older standalone card and legacy sensor configuration are not needed for the new dashboard.

Return to the Player editor, turn on **History shortcut**, and enter the path of the new dashboard, for example `/avocardo-history/history`.

The cards are available in experimental public releases. Official catalogue installation and wider compatibility testing remain outstanding. If something looks wrong, see [common questions and fixes](../docs/help-and-privacy.md).

## Licence

Original AvoCARDo software: [Apache-2.0](../LICENSE). See [NOTICE](../NOTICE) and [preliminary third-party notices](../THIRD_PARTY_NOTICES.md). Public test distribution is available; wider compatibility and licensing review remain outstanding.

Provider attribution is not a configurable field: identified TMDB metadata/artwork displays the original local TMDB logo and non-endorsement text; TVmaze data links to the record and [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Artwork-only credits are separate. No request to a provider is needed to render the bundled TMDB logo.

### YouTube details prototype — disabled for review

Player 0.1.11-dev includes groundwork for an on-demand, browser-memory-only preview of public video details from the official YouTube app. It is not yet enabled; Android local playback and current artwork work as before. The attribution link now opens the exact official video when a reliable locally reported ID is available. No API request occurs for that link until the viewer chooses to navigate to YouTube. See [privacy guidance](../docs/help-and-privacy.md).

The disabled preview includes a current unmodified YouTube wordmark downloaded from Google's own [static asset URL](https://www.gstatic.com/youtube/img/icons/web/youtube_fill/yt-logo-updated/v3/24px.svg). The mark remains the property of Google/YouTube and is subject to [YouTube branding guidelines](https://developers.google.com/youtube/terms/branding-guidelines), not the project's Apache-2.0 licence. See the licensing review for exact provenance and remaining approval gates.
