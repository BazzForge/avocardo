# Copy settings from phone to TV 🥑

## The easy way to set up your TV: scan, send, done! 📱 → 📺

Typing passwords, broker addresses and API keys with a TV remote is no fun. Set everything up on your Android phone first, then copy your chosen settings to your Shield or Android TV using a QR code.

The QR code pairs the devices; it does not contain your MQTT password or API keys. Your selected saved settings travel directly over your home network in an authenticated, encrypted transfer. No cloud account or upload is required.

![Three steps: configure on your phone, scan the TV's pairing QR code, approve transfer on the TV. Encrypted local transfer; no cloud account required.](assets/phone-to-tv-qr.svg)

### 1. Get both devices ready

- Install a compatible version of AvoCARDo on your phone and TV.
- Connect both to the same trusted home network. The phone can use Wi-Fi and the Shield can use Ethernet, provided they can reach one another over private IPv4. Guest Wi-Fi or isolated networks may prevent the connection.
- On your phone, complete the setup guide and save any extra settings you want to copy. Test your MQTT connection first.
- On the TV, skip the setup guide if it opens. You can grant its own media permissions after transferring.

### 2. Show a QR code on your TV

Using the TV remote, open AvoCARDo and go to:

**Backup and restore → Transfer over home network → Receive settings**

Choose your local network address if prompted. A pairing QR code will appear on the TV. Keep that screen open; the code is single-use and expires after two minutes.

### 3. Scan the TV with your phone

On your already configured phone, open:

**Backup and restore → Transfer over home network → Scan pairing QR**

Allow camera access if Android asks, then point the phone at the code on the TV. The destination address and pairing key are filled in automatically.

In **Send to**, choose **New device / keep recipient ID** for a new installation, or select the saved name and MQTT ID of the intended replacement. If the list is empty, use **Find registered devices** (v0.9.12 or newer) to read retained discovery records from the saved MQTT broker and save selected entries locally. This requires broker read permission. You can also add entries manually under **Saved devices**.

Choose which saved settings you want to send and tap **Send selected**. Keep both apps open during the transfer.

| What can I copy? | What's included? |
| --- | --- |
| MQTT connection | Broker address, username and password |
| Plex settings | Optional authorised server URL, token and lookup switch |
| TMDB and TVmaze | Metadata provider settings and TMDB credentials |
| SmartTube and YouTube | YouTube monitoring and legacy saved lookup preferences/key; external requests remain paused in v0.2.56 |
| App preferences | Background monitoring and Plex, SmartTube and TiviMate monitoring choices |
| Spotify monitoring | Whether to monitor Spotify |
| Saved devices | Encrypted address book of known names and MQTT IDs |
| Selected recipient identity | Optional previous device name and ID for explicit recovery |

Only saved values are copied. You can untick any category you do not need.

### 4. Approve and finish on the TV

When the TV receives the encrypted settings, choose the categories to apply and tap **Restore selected**. Your phone's receipt confirms the TV validated the transfer, not that the settings have already been applied.

Your TV retains its own name and MQTT ID by default. To recover an old identity, explicitly select the intended recipient's identity category and confirm the change. Never reuse an ID while the old installation is active. Turn off MQTT and offline recording and resolve any existing journal enrollment or pending records first. AvoCARDo does not assign the sender's identity to the recipient.

On the TV:

1. Review the restored connection settings and give the TV a recognisable name, such as Living Room TV. Save and test the MQTT connection.
2. Grant its own media / notification access, enable background monitoring and start persistent monitoring if desired. Optional TiviMate accessibility access must also be granted separately if you want that feature.
3. Turn on the MQTT switch. Restoring settings deliberately leaves broadcasting off until you are ready.
4. Play something and check the TV's new playback state in Home Assistant. Add a separate AvoCARDo Player card for it.

That's it — no retyping long credentials with your remote!

### A few useful things to know

- Android permissions, local viewing history, Home Assistant dashboard designs and downloaded TiviMate guide/cache files are not transferred. Saved TiviMate preferences can be selected separately; the optional encrypted EPG connection category must be explicitly selected and restored on its own. A restored EPG source remains paused until reviewed and saved; HTTP consent is not transferred.
- This is a one-time copy, not automatic synchronisation. Approving Saved devices merges the encrypted device directory into the recipient's local list. To update settings later, repeat the transfer.
- Keep the QR and pairing key private. Anyone who obtains the live key could attempt to pair. Use a trusted network only.
- The transfer uses AES-256-GCM encrypted settings with an authenticated receipt. Current QR codes carry a temporary pairing address and random key plus the receiving device's name and MQTT ID; MQTT passwords and API keys remain inside the encrypted transfer. No settings are sent to a cloud service.
- If the QR expires or the transfer fails, open **Receive settings** again to create a new pairing code. If scanning is unavailable, use **Send settings manually** and enter the address and key displayed under **Manual pairing details** on the receiver.
- You can alternatively use **Transfer to another device (encrypted file)** and import the encrypted backup on the TV. Choose the intended recipient in **Send to**. Never restore your phone's identity to another active device. Both installations need Buddy v0.9.11 or newer for the saved-device transfer format; use v0.9.12 or newer for discovery. Existing encrypted backups remain readable. Check Releases for availability.

### Screenshot privacy

On v0.2.64, Privacy and screenshots → Allow screenshots throughout app applies to backup and QR pairing windows as well. The preference is off by default and stays on the device until changed. If enabled, screenshots can contain live pairing codes or revealed passwords; never share those. The screenshot preference is not copied to the destination.
