# Install AvoCARDo in Home Assistant

Experimental public test distribution. Use a disposable test installation first. Back up existing Home Assistant configuration and history before making changes. No official Marketplace/HACS catalogue installation is claimed.

## 1. Download the matching release

Open [GitHub Releases](https://github.com/BazzForge/avocardo/releases/latest) and download the named `AvoCARDo-vX.Y.Z-source.zip`. It is separate from the signed APK. Use SHA256SUMS from the same release to check the file if possible. Extract it on your computer.

You will find the following relevant files inside the extracted source tree:

| Source | Destination relative to your Home Assistant configuration directory |
| --- | --- |
| `home-assistant-card/viewmetry-card.js` | `www/viewmetry/viewmetry-card.js` |
| `custom_components/avocardo_history/` (entire folder) | `custom_components/avocardo_history/` |

The old Player filename is intentionally retained for compatibility. Do not copy the legacy `viewmetry_history` integration on a fresh install. Do not copy the entire source tree into Home Assistant. Android source and APK files are not needed on the HA server.

## 2. Connect Buddy and verify discovery

Install the signed APK on the Android device. Complete the [quick-start guide](quick-start.md), configure the MQTT integration and a dedicated broker account, grant media access, then enable monitoring and MQTT. Play something and find the device under Settings → Devices & services → MQTT. Confirm its playback state changes.

No Home Assistant account credentials are needed in Buddy; it uses the broker settings you provide. Prefer TLS or a trusted encrypted tunnel.

## 3. Install Now Playing

Copy the single JavaScript file to the destination above using your usual trusted file-transfer method. Open Settings → Dashboards → Resources (enable Advanced Mode in your profile if needed). Add `/local/viewmetry/viewmetry-card.js` as a JavaScript module and refresh the browser or app.

Edit your dashboard, select Add card, then choose **AvoCARDo Player** (the current editor label for Now Playing). If necessary, use a Manual card:

```yaml
type: custom:media-bridge-card
```

Use the visual editor to select the discovered playback state sensor and artwork entity for your device. Remote controls are optional and require a compatible Home Assistant entity. See the [card guide](../home-assistant-card/README.md).

## 4. Install History (optional)

Copy the complete branded integration folder into `custom_components`, so its manifest is directly at `custom_components/avocardo_history/manifest.json`. Restart Home Assistant. Go to Settings → Devices & services → Add integration → AvoCARDo History.

Select the actual discovered playback sensors. Choose a retention period. Recent title recording is off by default; enable it only if wanted. Leave offline journal enrollment, title recovery, external thumbnails and device aliases blank/off until you understand their effects.

Select Install AvoCARDo History dashboard if wanted, then finish setup. It creates an administrator-only dashboard at `/avocardo-history/history` when the installed Home Assistant runtime supports the automatic installer. You may optionally show it in the sidebar. History begins recording from setup; it does not backfill earlier viewing.

If dashboard installation fails, check the integration logs and follow the [manual dashboard instructions](../home-assistant-history/README.md). History recording may still work independently of dashboard installation. Do not repeatedly remove the integration to retry.

## 5. Upgrade safely

Back up the configuration, database and customised dashboards. Replace only the matching existing files from the new named source ZIP. Restart Home Assistant for integration changes. Update the existing resource in place if necessary; do not register duplicates. Refresh the browser or app and check the footer/version. Keep the existing History config entry and database. An Android APK update alone does not update Home Assistant files.

Legacy `viewmetry_history` installations require the [migration guide](avocardo-migration.md). Never run both History integrations against the same sources or remove the old integration before verifying a safe migration.

## Troubleshooting

| Problem | Check |
| --- | --- |
| Device not found | Broker connection, MQTT discovery and fresh playback |
| Custom element doesn't exist | Correct file path, module resource and browser refresh |
| Integration missing | Folder nesting, manifest, HA restart and logs |
| No History data | Selected state sensors, confirmed advancing playback, and title settings |
| Dashboard route conflict | Existing dashboard is preserved; use the manual guide rather than deleting an unrelated dashboard |

See [privacy and troubleshooting](help-and-privacy.md) and [Marketplace preparation](marketplace.md).
