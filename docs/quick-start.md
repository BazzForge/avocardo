# Getting started with AvoCARDo 🥑

AvoCARDo is currently an experimental public test build. Start on a spare device or isolated test environment; do not install on production systems.

## 1. Install the signed app

1. Open the [latest stable-channel release](https://github.com/BazzForge/avocardo/releases/latest). For experimental beta testing, choose a signed prerelease from [all releases](https://github.com/BazzForge/avocardo/releases). Both channels remain experimental.
2. Download the named `AvoCARDo-vX.Y.Z.apk` asset (or `AvoCARDo-vX.Y.Z-beta.apk` for a beta), not the source ZIP. The release also provides SHA256SUMS for independent verification. Only use the official repository.
3. Transfer the APK to your Android phone, tablet or Android TV device (Android 8 or later). Open it using a trusted file manager and approve the system installer. If Android asks, allow installation from that specific source; disable that permission again when finished.
4. Open AvoCARDo. Select **Get started · Setup guide** on Welcome. Choose **Use on this device only** or **Connect to Home Assistant**. The standalone route skips the broker form and offers optional local recording; it does not change previously saved MQTT settings.

Use Welcome's update panel or **Diagnostics & updates → Software updates → Check for updates**. In v0.9.32 Beta, expand **Update settings** to find the beta preference and notification controls. Starting with v0.9.33, the updater offers only releases from the selected channel. Earlier beta-enabled updaters may offer a newer stable build; check the offered release channel before installing. Switching preferences does not downgrade your installed app. The built-in updater checks the public release manifest, downloaded APK hash, package/version and signing identity before handing installation to Android. The installer still asks you to approve the update. Optional update notifications are separate from media access and do not require Home Assistant.

## 2. Choose how to use it

| I want to… | What you need |
| --- | --- |
| Record and view playback on this device | AvoCARDo only |
| Display playback in Home Assistant | AvoCARDo, a configured MQTT broker and the Now Playing card |
| Combine history from multiple devices | Home Assistant History and compatible recording/configuration |

For basic playback, open **Monitoring → Allow media access** and grant notification-listener access in Android settings. This is a powerful system permission: AvoCARDo uses media-session information rather than everyday notification-message text. Enable the media apps you want under **Media sources**. Playback information depends on each app. Start playback and check Welcome. Enable **Background monitoring** and, if desired, explicitly select **Start background monitoring**. Android battery management may pause background activity.

If sideloaded-app permissions are blocked, use Android's app settings only for an APK you trust. Some TVs require granting permissions through their system menus rather than app shortcuts.

## 3. Record history on this device (optional)

Open **main menu → History settings** and enable local recording. Choose **This device only** as the history source. This works without MQTT, Home Assistant or an account. Playback that is paused, unconfirmed or unavailable may not count. This device's local recording is not automatically added to household totals. The device history is bounded to roughly 30 days; household retention is configured separately. Use History settings to clear local records or downloaded household copies. See [privacy and data controls](help-and-privacy.md).

## 4. Connect Home Assistant (optional)

Set up the [Home Assistant MQTT integration](https://www.home-assistant.io/integrations/mqtt/) and a dedicated restricted broker account. In **MQTT connection**, enter a friendly device name, broker address, username and password. Example TLS URI: `ssl://broker.example:8883`. Only use `tcp://broker.example:1883` on a trusted private network. Do not expose a plain MQTT port to the internet. Testing or saving a plain MQTT address requires checking the trust acknowledgement; changing the address clears that acknowledgement. Existing saved connections are not changed by an upgrade.

Leave MQTT switched off while editing. Test the connection, select **Save MQTT settings**, then enable MQTT. Check discovery in Home Assistant under Settings → Devices & services → MQTT. Give every active device a unique identity. For a reinstall, open **Saved devices → Find registered devices** (v0.9.12 or newer), save the intended previous name and ID, and explicitly recover that identity with MQTT and offline recording off and any journal conflicts resolved. Alternatively, send an encrypted transfer from another Buddy installation and select the intended recipient. The directory remains encrypted locally; no additional HA integration is needed. Retained broker discovery records and read permission are required for import. Never reuse an ID while the original installation is active.

Follow the [Home Assistant installation guide](home-assistant-install.md) for a complete manual setup from the named release source ZIP, including Now Playing and optional History. Back up existing configuration and History data before upgrades; do not delete an integration to upgrade it. Official Marketplace catalogue installation is not yet verified.

## 5. Make it yours

- [Phone-to-TV QR pairing](phone-to-tv.md) copies selected saved settings securely over your home network; grant Android permissions separately on the TV.
- [Media source setup](media-sources.md) explains provider options. Start with basic media-session capture and enable extras only when needed.
- [TiviMate setup](tivimate-setup.md) covers experimental accessibility reading, programme guides and logos.
- [Privacy and troubleshooting](help-and-privacy.md) explains optional requests, recording, deletion and redaction.
- [Showcase](showcase.md) contains illustrative designs, not proof of device compatibility.

No API keys are required for basic playback or local recording. Optional external lookup may require your own authorised credentials. Never share credentials, viewing histories or unredacted diagnostics.

Testing on a spare device? Follow the [beta testing and compatibility guide](beta-testing.md) and report only redacted results.

[Back to AvoCARDo](../README.md)
