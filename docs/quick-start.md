# Let's get AvoCARDo connected 🥑

Allow a few minutes to set up the app. You can do this in stages — there is no need to fill in every settings section on the first day.

## Before you start

- An Android phone, tablet or Android TV device running Android 8 or later.
- Home Assistant with its MQTT integration connected to a broker. If you have not set up MQTT yet, follow the [Home Assistant MQTT guide](https://www.home-assistant.io/integrations/mqtt/) first.
- The address of your MQTT broker and the username and password of a dedicated MQTT account. Use your own values, not the examples below.
- A trusted signed AvoCARDo APK. The app is currently in private testing; there is no public download yet.

## Use the setup guide (recommended)

On a fresh installation, AvoCARDo opens a five-step guide: Welcome, media access, app choices, MQTT connection and finish. Existing configured installations can open **Setup guide** from the main screen. Skip MQTT for local testing, or leave setup at any time. The connection test does not send playback data; only **Save and enable MQTT** changes the broker settings. Permissions and explicitly saved choices are retained if you exit. Unsaved credentials are not restored after screen rotation or process restart. Check HA discovery separately after saving.

Prefer to configure things manually? Follow the same steps below.

## Step 1 — Install the app and let it see what's playing

1. Install the APK and open AvoCARDo. On a TV, use the remote's arrows and OK button.
2. Open **Monitoring and permissions**.
3. Tap **Grant media / notification access**, find AvoCARDo in Android's list and allow access. Android uses this permission to expose media sessions. AvoCARDo reads playback metadata, not the contents of your everyday notification messages.
4. Return to AvoCARDo, select **Refresh permission checks**, and turn on **Background monitoring**. Tap **Start persistent background monitoring** if you want it to keep running while you use other apps. Allow its own notification if prompted.
5. Open an app you have enabled in AvoCARDo, start a film or video, and check the now-playing panel.

If Android blocks notification access for a sideloaded app, you may need to allow restricted settings in that app's Android system information page. Only do this for an APK you trust. Menu names vary by device.

**You're ready for the next step when:** AvoCARDo shows the available media title or playback information.

## Step 2 — Connect it to Home Assistant

MQTT is simply the messenger between the two apps. AvoCARDo Bridge is already built in.

1. In AvoCARDo, open **MQTT → Connection settings**. Leave the MQTT switch off while entering your details.
2. Fill in the four fields:

| Field | What goes here? |
| --- | --- |
| Device name | A friendly name, e.g. Living Room TV. Give each device its own name. |
| Broker URI | The address of your MQTT service, e.g. `ssl://broker.example:8883` for TLS. On a trusted private network only, an ordinary local broker may use `tcp://broker.example:1883`. Replace these placeholders with your actual broker address and port. |
| MQTT username | Your dedicated MQTT account. |
| MQTT password | That account's password. |

3. Tap **Test MQTT connection**. A successful test checks the connection but does not save settings or send playback data.
4. Tap **Save MQTT settings**, then enable the MQTT switch.
5. In Home Assistant, open **Settings → Devices & services → MQTT**. Look for your AvoCARDo Bridge device and its playback state and artwork entities. Allow MQTT discovery in Home Assistant if it is disabled.

Use TLS when possible. Never expose a plain MQTT port to the internet. Each installation creates its own device identity; do not copy the advanced MQTT ID between devices.

**You're ready for the next step when:** Home Assistant receives your device's playback state.

## Setting up a Shield or Android TV as well?

Configure and save your settings on your phone first, then use [phone-to-TV QR transfer](phone-to-tv.md) to copy selected settings securely over your home network. You won't need to enter your long MQTT or API credentials using the TV remote. The receiver retains its own name and MQTT identity, and you approve the settings on the TV before enabling MQTT. Android permissions still need to be granted on each device.

## Step 3 — Make it look good

Follow the [Player card guide](../home-assistant-card/README.md) to display your media on a dashboard. Select your device's actual state and artwork entities in the editor. Most changes can be made through dropdowns and switches.

Want viewing statistics too? Follow the optional [History guide](../home-assistant-history/README.md) and enable the Player's History shortcut.

## Step 4 — Add extras when you need them (optional)

For detailed settings, follow the [media-source guide](media-sources.md) and the [dedicated TiviMate EPG and logos guide](tivimate-setup.md).

You can leave all these off at first.

- **Plex:** Basic playback does not need your own Plex server or Plex token. Under **Plex → TMDB and TVmaze**, enable external metadata lookup if you want additional matching information. TVmaze needs no key for TV lookup; TMDB needs your own API token/key. A Plex server lookup is optional, with an authorised HTTPS server and token.
- **SmartTube / YouTube:** Enable the app you want to monitor. SmartTube needs its media notifications enabled in its player developer settings. The current candidate uses only local media-session metadata and artwork; external thumbnail and API requests are paused.
- **Spotify:** Enable the Spotify monitoring switch.
- **TiviMate:** Use the normal media-session information where available. If needed, enable the experimental channel reader under **TiviMate → Channel detection and permissions**, then grant its separate accessibility permission. Channel information may be last observed, not confirmed live playback.

External lookups send limited media information to the chosen providers. See [privacy and troubleshooting](help-and-privacy.md).

That's it. You do not need to touch advanced device identity or optional provider settings to get basic playback working. QR transfer is a convenient shortcut if you're setting up a second device.

## Installation and upgrade acceptance

The private candidate passed automated isolated Home Assistant Core installation and legacy database upgrade tests, and browser tests of the packaged cards using fictional entities. Separate real frontend and MQTT acceptance also passed on the tested HA runtime. Official Marketplace installation and physical Android TV compatibility remain unverified. Use a disposable test installation first. Before upgrading a real deployment, back up its configuration and History database; keep the same integration entry, device identity and signing identity. If the upgrade fails, stop and follow the [migration guide](avocardo-migration.md) rather than deleting the existing integration or clearing unrelated history. Do not sideload an unsigned source-review build.

### Persistent monitoring recovery (v0.2.67)

Start persistent background monitoring explicitly on each device after updating. This device-local consent is not backed up or transferred, and is revoked by Stop persistent monitoring, disabling monitoring or restoring settings. The visible service uses Android-managed sticky restart only; no boot receiver, hidden service launch, wake lock, alarm or automatic battery exemption. Network-change callbacks observe connectivity state (not network names or addresses), remain bounded by MQTT retry backoff, and are removed on shutdown. Fresh captures remain mandatory; idle heartbeat is 60 seconds. Service, listener, battery restriction, capture failure and reconnection diagnostics are available without credentials. Android Doze and vendor restrictions can still suspend CPU/network; review the Android app battery settings if needed. Android force stop is not bypassed. Stopping the persistent service revokes permission for Android-managed service restart; it does not itself turn off the media listener or MQTT. Turn off Background monitoring to stop future capture, and disable MQTT to stop future publication. Revoking Android notification/accessibility permissions is also available. Existing retained broker messages and Recorder/History data are separate. The new monitoring health attributes are sent with the configured MQTT state and may be retained by the broker or HA Recorder; they describe service consent/state, listener readiness, capture failures, network event counts, connection counts and battery restriction flags, not network addresses or credentials.

### Local APK review (0.2.84 review candidate)

Open About and licences → Software updates → Check a downloaded APK. Select a trusted local APK file (regular file, at most 32 MiB). The app compares package, reported signing certificates, Android version requirement and version code with the installed app and displays a SHA-256 digest. Compare that digest independently with the trusted download source. This preliminary check does not guarantee installation or trust, and it does not download, install or request installer permissions. Android's package installer performs final validation. Some Android TV file pickers or streaming document providers may be unavailable or rejected; use a trusted locally downloaded file. The selected file is read into temporary app-private cache, then removed on completion; interrupted process termination may leave an evictable temporary cache file. No file is uploaded or persisted as a document permission.

Some older Android systems may not supply signing certificate information for a selected APK even when the APK is signed. In that case, AvoCARDo reports the signing identity as unavailable and makes no compatibility decision. Compare the SHA-256 checksum against the trusted source and rely on the platform installer for final validation; missing signing information is never treated as a successful match.
